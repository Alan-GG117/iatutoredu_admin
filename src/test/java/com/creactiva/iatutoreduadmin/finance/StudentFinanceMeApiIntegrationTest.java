package com.creactiva.iatutoreduadmin.finance;

import com.creactiva.iatutoreduadmin.finance.application.PaymentConfirmationService;
import com.creactiva.iatutoreduadmin.finance.application.WebhookOutcome;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.GatewayEvent;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.support.TestJwt;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Consultas financieras del estudiante autenticado ({@code /api/v1/finance/me/*}) y catalogo de membresias.
 * El estudiante se resuelve por el {@code sub} del JWT; ninguna ruta recibe {@code studentId}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestJwt.LookupConfiguration.class)
class StudentFinanceMeApiIntegrationTest {
    private static final String WALLET = "/api/v1/finance/me/wallet";
    private static final String PAYMENTS = "/api/v1/finance/me/payments";
    private static final String SUBSCRIPTION = "/api/v1/finance/me/subscription";
    private static final String MEMBERSHIPS = "/api/v1/finance/memberships";
    private static final List<String> ME_ENDPOINTS = List.of(WALLET, PAYMENTS, SUBSCRIPTION);
    private static final RequestPostProcessor ADMIN = TestJwt.user(1, "ADMIN");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PaymentPort payments;
    @Autowired PaymentConfirmationService confirmations;

    // --- Seguridad ---

    @Test
    void allEndpointsRequireJwt() throws Exception {
        for (String url : List.of(WALLET, PAYMENTS, SUBSCRIPTION, MEMBERSHIPS)) {
            mvc.perform(get(url)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void meEndpointsRejectTutorAndAdmin() throws Exception {
        for (String url : ME_ENDPOINTS) {
            mvc.perform(get(url).with(TestJwt.user(2, "TUTOR")))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mvc.perform(get(url).with(ADMIN))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
        }
    }

    @Test
    void unsyncedUserOrUserWithoutStudentProfileIsForbidden() throws Exception {
        RequestPostProcessor unsynced = jwt().jwt(token -> token.subject("auth0|no-sincronizado-" + UUID.randomUUID())
                        .claim(TestJwt.ROLES_CLAIM, List.of("ESTUDIANTE")))
                .authorities(new SimpleGrantedAuthority("ROLE_ESTUDIANTE"));
        // Token resuelto a un id de USUARIO sin fila en ESTUDIANTE (rol ESTUDIANTE en el JWT, sin perfil).
        RequestPostProcessor withoutProfile = TestJwt.user(987654321, "ESTUDIANTE");
        for (String url : ME_ENDPOINTS) {
            mvc.perform(get(url).with(unsynced))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mvc.perform(get(url).with(withoutProfile))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
    }

    // --- Datos reales ---

    @Test
    void newStudentHasEmptyWalletNoPaymentsAndNoSubscription() throws Exception {
        Student student = registerStudent();

        mvc.perform(get(WALLET).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.currency").value("MXN"))
                .andExpect(jsonPath("$.movements.length()").value(0));
        mvc.perform(get(PAYMENTS).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(SUBSCRIPTION).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.membershipId").isEmpty())
                .andExpect(jsonPath("$.membershipName").isEmpty())
                .andExpect(jsonPath("$.expiresAt").isEmpty());
    }

    @Test
    void studentSeesOwnWalletPaymentsAndActiveSubscription() throws Exception {
        Student student = registerStudent();
        Student other = registerStudent();
        int membershipId = createMembership("Plata Me", "200.00", 30);
        int stripePaymentId = confirmStripeTopUp(student, "250.00");
        confirmStripeTopUp(other, "99.00");

        mvc.perform(post("/api/v1/finance/subscriptions/" + student.studentId()).with(student.auth())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"membershipId\":" + membershipId + "}"))
                .andExpect(status().isCreated());

        mvc.perform(get(WALLET).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(50.0))
                .andExpect(jsonPath("$.currency").value("MXN"))
                .andExpect(jsonPath("$.movements.length()").value(2))
                .andExpect(jsonPath("$.movements[0].type").value("CARGO"))
                .andExpect(jsonPath("$.movements[0].amount").value(200.0))
                .andExpect(jsonPath("$.movements[0].paymentId").isEmpty())
                .andExpect(jsonPath("$.movements[0].date").isNotEmpty())
                .andExpect(jsonPath("$.movements[1].type").value("ABONO"))
                .andExpect(jsonPath("$.movements[1].amount").value(250.0))
                .andExpect(jsonPath("$.movements[1].paymentId").value(stripePaymentId))
                .andExpect(jsonPath("$.movements[0].id").isNumber());

        mvc.perform(get(PAYMENTS).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].method").value("MONEDERO"))
                .andExpect(jsonPath("$[0].membershipId").value(membershipId))
                .andExpect(jsonPath("$[0].status").value("COMPLETADO"))
                .andExpect(jsonPath("$[0].currency").value("MXN"))
                .andExpect(jsonPath("$[1].id").value(stripePaymentId))
                .andExpect(jsonPath("$[1].method").value("STRIPE"))
                .andExpect(jsonPath("$[1].amount").value(250.0))
                .andExpect(jsonPath("$[1].status").value("COMPLETADO"));

        mvc.perform(get(SUBSCRIPTION).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.membershipId").value(membershipId))
                .andExpect(jsonPath("$.membershipName").value("Plata Me"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());

        // El otro estudiante solo ve lo suyo con su propio token.
        mvc.perform(get(WALLET).with(other.auth()))
                .andExpect(jsonPath("$.balance").value(99.0))
                .andExpect(jsonPath("$.movements.length()").value(1));
        mvc.perform(get(PAYMENTS).with(other.auth()))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void expiredMembershipIsReportedAsInactive() throws Exception {
        Student student = registerStudent();
        int membershipId = createMembership("Bronce Vencida", "100.00", 30);
        payments.record(student.userId(), membershipId, new BigDecimal("100.00"), PaymentMethod.MONEDERO,
                LocalDateTime.now().minusDays(31));

        mvc.perform(get(SUBSCRIPTION).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.membershipId").isEmpty())
                .andExpect(jsonPath("$.membershipName").isEmpty())
                .andExpect(jsonPath("$.expiresAt").isEmpty());
        mvc.perform(get(PAYMENTS).with(student.auth()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].membershipId").value(membershipId));
    }

    @Test
    void catalogIsAvailableToAnyAuthenticatedUser() throws Exception {
        int membershipId = createMembership("Catalogo Oro", "349.90", 90);
        for (RequestPostProcessor auth : List.of(registerStudent().auth(), TestJwt.user(2, "TUTOR"), ADMIN)) {
            String body = mvc.perform(get(MEMBERSHIPS).with(auth))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            List<Map<String, Object>> found = JsonPath.read(body, "$[?(@.id == " + membershipId + ")]");
            assertThat(found).singleElement().satisfies(item -> {
                assertThat(item).containsOnlyKeys("id", "name", "price", "durationDays");
                assertThat(item.get("name")).isEqualTo("Catalogo Oro");
                assertThat(new BigDecimal(item.get("price").toString())).isEqualByComparingTo("349.90");
                assertThat(item.get("durationDays")).isEqualTo(90);
            });
        }
    }

    // --- Soporte ---

    /** Recarga real: PAGO PENDIENTE de Stripe confirmado por el mismo servicio que atiende el webhook firmado. */
    private int confirmStripeTopUp(Student student, String amount) {
        String sessionId = "cs_test_me_" + UUID.randomUUID();
        BigDecimal value = new BigDecimal(amount);
        Payment pending = payments.recordPending(student.userId(), null, value, Payment.DEFAULT_CURRENCY,
                PaymentMethod.STRIPE, LocalDateTime.now(), sessionId);
        GatewayEvent event = new GatewayEvent("evt_me_" + UUID.randomUUID(),
                PaymentConfirmationService.SESSION_COMPLETED, sessionId, "pi_test_" + UUID.randomUUID(), true,
                value.movePointRight(2).longValueExact(), "mxn", Map.of());
        assertThat(confirmations.apply(event)).isEqualTo(WebhookOutcome.PROCESADO);
        return pending.id();
    }

    private int createMembership(String name, String price, int days) throws Exception {
        String body = mvc.perform(post(MEMBERSHIPS).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"price\":%s,\"durationDays\":%d}".formatted(name, price, days)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private Student registerStudent() throws Exception {
        String email = "finanzas-me-" + UUID.randomUUID() + "@example.com";
        int userId = TestJwt.syncStudent(mvc, email);
        Integer studentId = jdbc.queryForObject("SELECT id_estudiante FROM ESTUDIANTE WHERE id_usuario = ?",
                Integer.class, userId);
        return new Student(studentId, userId);
    }

    private record Student(int studentId, int userId) {
        RequestPostProcessor auth() { return TestJwt.user(userId, "ESTUDIANTE"); }
    }
}
