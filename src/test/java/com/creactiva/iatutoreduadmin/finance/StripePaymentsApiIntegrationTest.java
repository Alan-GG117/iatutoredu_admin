package com.creactiva.iatutoreduadmin.finance;

import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.CheckoutCommand;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.CheckoutSession;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.GatewayEvent;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.InvalidWebhookSignatureException;
import com.creactiva.iatutoreduadmin.support.TestJwt;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fase 2: Checkout con Stripe y webhook. {@link PaymentGatewayPort} esta mockeado (sin llamadas a Stripe); la
 * verificacion criptografica real de la firma se prueba en {@code StripePaymentAdapterTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestJwt.LookupConfiguration.class)
class StripePaymentsApiIntegrationTest {
    private static final String WALLET_CHECKOUT = "/api/v1/payments/checkout/wallet";
    private static final String MEMBERSHIP_CHECKOUT = "/api/v1/payments/checkout/membership";
    private static final String WEBHOOK = "/api/v1/webhooks/stripe";
    private static final String SIGNATURE = "t=1700000000,v1=firma-aceptada-por-el-mock";
    private static final RequestPostProcessor ADMIN = TestJwt.user(1, "ADMIN");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean PaymentGatewayPort gateway;

    // --- Seguridad ---

    @Test
    void checkoutEndpointsRequireJwt() throws Exception {
        mvc.perform(json(post(WALLET_CHECKOUT), "{\"amount\":100}")).andExpect(status().isUnauthorized());
        mvc.perform(json(post(MEMBERSHIP_CHECKOUT), "{\"membershipId\":1}")).andExpect(status().isUnauthorized());
        verify(gateway, never()).createCheckoutSession(any());
    }

    @Test
    void onlyPostOnWebhookIsPublic() throws Exception {
        mvc.perform(get(WEBHOOK)).andExpect(status().isUnauthorized());
    }

    @Test
    void checkoutIsOnlyForStudents() throws Exception {
        mvc.perform(json(post(WALLET_CHECKOUT), "{\"amount\":100}").with(ADMIN)).andExpect(status().isForbidden());
        mvc.perform(json(post(WALLET_CHECKOUT), "{\"amount\":100}").with(TestJwt.user(2, "TUTOR")))
                .andExpect(status().isForbidden());
        verify(gateway, never()).createCheckoutSession(any());
    }

    @Test
    void webhookWithoutSignatureIsRejected() throws Exception {
        mvc.perform(post(WEBHOOK).contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"evt_sin_firma\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(WEBHOOK).header("Stripe-Signature", " ").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"evt_firma_vacia\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(WEBHOOK).header("Stripe-Signature", SIGNATURE)).andExpect(status().isBadRequest());
        verify(gateway, never()).verifyWebhook(anyString(), anyString());
    }

    @Test
    void webhookWithInvalidSignatureIsRejectedWithoutSideEffects() throws Exception {
        String payload = "{\"id\":\"evt_firma_invalida\",\"type\":\"checkout.session.completed\"}";
        when(gateway.verifyWebhook(payload, "t=1,v1=falsa"))
                .thenThrow(new InvalidWebhookSignatureException("firma no coincide", null));

        mvc.perform(webhook(payload, "t=1,v1=falsa")).andExpect(status().isBadRequest());

        assertThat(processedEvents("evt_firma_invalida")).isZero();
    }

    // --- Checkout ---

    @Test
    void walletCheckoutCreatesPendingPaymentWithoutCrediting() throws Exception {
        Student student = registerStudent();
        String sessionId = mockSession();

        mvc.perform(json(post(WALLET_CHECKOUT), "{\"amount\":250.00}").with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").value(sessionId))
                .andExpect(jsonPath("$.checkoutUrl").value("https://checkout.stripe.test/c/pay/" + sessionId));

        CheckoutCommand command = capturedCommand();
        assertThat(command.amount()).isEqualByComparingTo("250.00");
        assertThat(command.currency()).isEqualTo("MXN");
        assertThat(command.metadata()).containsEntry("userId", String.valueOf(student.userId()))
                .containsEntry("studentId", String.valueOf(student.studentId()))
                .containsEntry("tipoPago", "RECARGA_MONEDERO")
                .doesNotContainKey("membershipId");
        Map<String, Object> payment = payment(sessionId);
        assertThat(payment.get("ESTADO")).isEqualTo("PENDIENTE");
        assertThat(payment.get("METODO_PAGO")).isEqualTo("STRIPE");
        assertThat(payment.get("MONEDA")).isEqualTo("MXN");
        assertThat((BigDecimal) payment.get("MONTO")).isEqualByComparingTo("250.00");
        assertThat(balance(student)).isEqualByComparingTo("0.00");
        mvc.perform(get("/api/v1/finance/payments/" + student.studentId()).with(student.auth()))
                .andExpect(jsonPath("$[0].status").value("PENDIENTE"))
                .andExpect(jsonPath("$[0].method").value("STRIPE"));
    }

    @Test
    void walletCheckoutValidatesAmount() throws Exception {
        Student student = registerStudent();
        for (String amount : new String[] {"0", "-5", "10.001", "9.99", "100000000"}) {
            mvc.perform(json(post(WALLET_CHECKOUT), "{\"amount\":" + amount + "}").with(student.auth()))
                    .andExpect(status().isBadRequest());
        }
        verify(gateway, never()).createCheckoutSession(any());
    }

    @Test
    void membershipCheckoutChargesCatalogPriceIgnoringClientValues() throws Exception {
        Student student = registerStudent();
        int membershipId = createMembership("Stripe Plata", "499.90", 30);
        String sessionId = mockSession();

        mvc.perform(json(post(MEMBERSHIP_CHECKOUT),
                        "{\"membershipId\":" + membershipId + ",\"price\":1,\"amount\":1}").with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").value(sessionId));

        CheckoutCommand command = capturedCommand();
        assertThat(command.amount()).isEqualByComparingTo("499.90");
        assertThat(command.metadata()).containsEntry("tipoPago", "MEMBRESIA")
                .containsEntry("membershipId", String.valueOf(membershipId));
        assertThat((BigDecimal) payment(sessionId).get("MONTO")).isEqualByComparingTo("499.90");

        mvc.perform(json(post(MEMBERSHIP_CHECKOUT), "{\"membershipId\":999999}").with(student.auth()))
                .andExpect(status().isNotFound());
    }

    // --- Webhook ---

    @Test
    void completedWalletEventCreditsOnceEvenIfDeliveredTwice() throws Exception {
        Student student = registerStudent();
        String sessionId = startWalletCheckout(student, "250.00");
        String eventId = "evt_" + UUID.randomUUID();
        String payload = mockEvent(eventId, "checkout.session.completed", sessionId, 25000L);

        mvc.perform(webhook(payload, SIGNATURE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.outcome").value("PROCESADO"));
        mvc.perform(webhook(payload, SIGNATURE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("DUPLICADO"));

        assertThat(balance(student)).isEqualByComparingTo("250.00");
        Map<String, Object> payment = payment(sessionId);
        assertThat(payment.get("ESTADO")).isEqualTo("COMPLETADO");
        assertThat(payment.get("STRIPE_PAYMENT_INTENT_ID")).isEqualTo("pi_" + sessionId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM MOVIMIENTO_MONEDERO WHERE id_pago = ? "
                + "AND tipo_movimiento = 'ABONO'", Integer.class, payment.get("ID_PAGO"))).isEqualTo(1);
        assertThat(movements(student)).isEqualTo(1);
        assertThat(processedEvents(eventId)).isEqualTo(1);
        mvc.perform(get("/api/v1/finance/wallet/" + student.studentId()).with(student.auth()))
                .andExpect(jsonPath("$.balance").value(250.0))
                .andExpect(jsonPath("$.movements[0].type").value("ABONO"));
    }

    @Test
    void anotherSuccessEventForTheSameSessionDoesNotCreditAgain() throws Exception {
        Student student = registerStudent();
        String sessionId = startWalletCheckout(student, "100.00");

        mvc.perform(webhook(mockEvent("evt_" + UUID.randomUUID(), "checkout.session.completed", sessionId, 10000L),
                SIGNATURE)).andExpect(jsonPath("$.outcome").value("PROCESADO"));
        mvc.perform(webhook(mockEvent("evt_" + UUID.randomUUID(), "checkout.session.async_payment_succeeded",
                sessionId, 10000L), SIGNATURE)).andExpect(jsonPath("$.outcome").value("IGNORADO"));

        assertThat(balance(student)).isEqualByComparingTo("100.00");
        assertThat(movements(student)).isEqualTo(1);
    }

    @Test
    void amountMismatchIsNotApplied() throws Exception {
        Student student = registerStudent();
        String sessionId = startWalletCheckout(student, "300.00");
        String eventId = "evt_" + UUID.randomUUID();

        mvc.perform(webhook(mockEvent(eventId, "checkout.session.completed", sessionId, 100L), SIGNATURE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("IGNORADO"));

        assertThat(payment(sessionId).get("ESTADO")).isEqualTo("PENDIENTE");
        assertThat(balance(student)).isEqualByComparingTo("0.00");
        assertThat(processedEvents(eventId)).isEqualTo(1);
    }

    @Test
    void expiredSessionMarksPaymentFailedWithoutCredit() throws Exception {
        Student student = registerStudent();
        String sessionId = startWalletCheckout(student, "120.00");
        String expired = "evt_" + UUID.randomUUID();
        when(gateway.verifyWebhook(expired, SIGNATURE)).thenReturn(new GatewayEvent(expired,
                "checkout.session.expired", sessionId, null, false, 12000L, "mxn", Map.of()));

        mvc.perform(webhook(expired, SIGNATURE)).andExpect(jsonPath("$.outcome").value("PROCESADO"));
        // Un completed tardio de una sesion ya fallida no abona.
        mvc.perform(webhook(mockEvent("evt_" + UUID.randomUUID(), "checkout.session.completed", sessionId, 12000L),
                SIGNATURE)).andExpect(jsonPath("$.outcome").value("IGNORADO"));

        assertThat(payment(sessionId).get("ESTADO")).isEqualTo("FALLIDO");
        assertThat(balance(student)).isEqualByComparingTo("0.00");
        assertThat(movements(student)).isZero();
    }

    @Test
    void unknownSessionAndUnhandledTypesAreAcknowledgedAndIgnored() throws Exception {
        mvc.perform(webhook(mockEvent("evt_" + UUID.randomUUID(), "checkout.session.completed", "cs_desconocida",
                1000L), SIGNATURE)).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("IGNORADO"));
        String other = "evt_" + UUID.randomUUID();
        when(gateway.verifyWebhook(other, SIGNATURE)).thenReturn(
                new GatewayEvent(other, "customer.created", null, null, false, null, null, Map.of()));
        mvc.perform(webhook(other, SIGNATURE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("IGNORADO"));
    }

    @Test
    void completedMembershipEventActivatesSubscriptionWithoutTouchingWallet() throws Exception {
        Student student = registerStudent();
        int membershipId = createMembership("Stripe Oro", "800.00", 90);
        String subscriptionUrl = "/api/v1/finance/subscriptions/" + student.studentId();
        String sessionId = mockSession();
        mvc.perform(json(post(MEMBERSHIP_CHECKOUT), "{\"membershipId\":" + membershipId + "}").with(student.auth()))
                .andExpect(status().isCreated());

        mvc.perform(get(subscriptionUrl).with(student.auth())).andExpect(jsonPath("$.active").value(false));

        String payload = mockEvent("evt_" + UUID.randomUUID(), "checkout.session.completed", sessionId, 80000L);
        mvc.perform(webhook(payload, SIGNATURE)).andExpect(jsonPath("$.outcome").value("PROCESADO"));
        mvc.perform(webhook(payload, SIGNATURE)).andExpect(jsonPath("$.outcome").value("DUPLICADO"));

        mvc.perform(get(subscriptionUrl).with(student.auth()))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.membership.id").value(membershipId));
        assertThat(payment(sessionId).get("ESTADO")).isEqualTo("COMPLETADO");
        assertThat(balance(student)).isEqualByComparingTo("0.00");
        assertThat(movements(student)).isZero();
    }

    // --- Soporte ---

    private String startWalletCheckout(Student student, String amount) throws Exception {
        String sessionId = mockSession();
        mvc.perform(json(post(WALLET_CHECKOUT), "{\"amount\":" + amount + "}").with(student.auth()))
                .andExpect(status().isCreated());
        return sessionId;
    }

    /** La proxima sesion creada por el mock tendra este id. */
    private String mockSession() {
        String sessionId = "cs_test_" + UUID.randomUUID();
        when(gateway.createCheckoutSession(any()))
                .thenReturn(new CheckoutSession(sessionId, "https://checkout.stripe.test/c/pay/" + sessionId));
        return sessionId;
    }

    private CheckoutCommand capturedCommand() {
        ArgumentCaptor<CheckoutCommand> captor = ArgumentCaptor.forClass(CheckoutCommand.class);
        verify(gateway).createCheckoutSession(captor.capture());
        return captor.getValue();
    }

    /** Evento pagado "verificado" por el mock; el payload es su propio id para distinguirlo. */
    private String mockEvent(String eventId, String type, String sessionId, long amountMinor) {
        when(gateway.verifyWebhook(eq(eventId), eq(SIGNATURE))).thenReturn(new GatewayEvent(eventId, type, sessionId,
                "pi_" + sessionId, true, amountMinor, "mxn", Map.of("tipoPago", "RECARGA_MONEDERO")));
        return eventId;
    }

    private static MockHttpServletRequestBuilder webhook(String payload, String signature) {
        return post(WEBHOOK).header("Stripe-Signature", signature)
                .contentType(MediaType.APPLICATION_JSON).content(payload);
    }

    private Map<String, Object> payment(String sessionId) {
        return jdbc.queryForMap("SELECT * FROM PAGO WHERE stripe_session_id = ?", sessionId);
    }

    private BigDecimal balance(Student student) {
        return jdbc.queryForList("SELECT saldo_actual FROM MONEDERO WHERE id_estudiante = ?", BigDecimal.class,
                student.studentId()).stream().findFirst().orElse(BigDecimal.ZERO);
    }

    private int movements(Student student) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM MOVIMIENTO_MONEDERO m JOIN MONEDERO w ON w.id_monedero = m.id_monedero
                WHERE w.id_estudiante = ?""", Integer.class, student.studentId());
    }

    private int processedEvents(String eventId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM EVENTO_PROCESADO WHERE id_evento = ?", Integer.class,
                eventId);
    }

    private int createMembership(String name, String price, int days) throws Exception {
        String body = mvc.perform(json(post("/api/v1/finance/memberships"),
                        "{\"name\":\"%s\",\"price\":%s,\"durationDays\":%d}".formatted(name, price, days)).with(ADMIN))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private Student registerStudent() throws Exception {
        String email = "stripe-" + UUID.randomUUID() + "@example.com";
        TestJwt.syncStudent(mvc, email);
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.id_estudiante AS student_id, u.id_usuario AS user_id
                FROM ESTUDIANTE e JOIN USUARIO u ON u.id_usuario = e.id_usuario WHERE u.correo = ?
                """, email);
        return new Student(((Number) row.get("STUDENT_ID")).intValue(), ((Number) row.get("USER_ID")).intValue());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private record Student(int studentId, int userId) {
        RequestPostProcessor auth() { return TestJwt.user(userId, "ESTUDIANTE"); }
    }
}
