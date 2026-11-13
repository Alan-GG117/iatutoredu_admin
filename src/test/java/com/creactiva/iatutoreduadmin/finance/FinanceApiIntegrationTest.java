package com.creactiva.iatutoreduadmin.finance;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FinanceApiIntegrationTest {
    private static final RequestPostProcessor ADMIN = staff(1, "ADMIN");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void studentTopsUpAndBuysMembershipWithWalletBalance() throws Exception {
        Student student = registerStudent();
        int membershipId = createMembership("Plata", "500.00", 30);
        String walletUrl = "/api/v1/finance/wallet/" + student.studentId();
        String subscriptionUrl = "/api/v1/finance/subscriptions/" + student.studentId();

        mvc.perform(get(walletUrl).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.movements.length()").value(0));
        mvc.perform(get(subscriptionUrl).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.membership").doesNotExist());

        mvc.perform(json(post(subscriptionUrl), "{\"membershipId\":" + membershipId + "}").with(student.auth()))
                .andExpect(status().isConflict());

        mvc.perform(json(post("/api/v1/finance/wallet/topup"), "{\"amount\":600.00}").with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(600.0))
                .andExpect(jsonPath("$.movements[0].type").value("ABONO"));

        mvc.perform(json(post(subscriptionUrl), "{\"membershipId\":" + membershipId + "}").with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.membership.name").value("Plata"));

        mvc.perform(get(walletUrl).with(student.auth()))
                .andExpect(jsonPath("$.balance").value(100.0))
                .andExpect(jsonPath("$.movements.length()").value(2))
                .andExpect(jsonPath("$.movements[0].type").value("CARGO"));
        mvc.perform(get("/api/v1/finance/payments/" + student.studentId()).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].method").value("MONEDERO"))
                .andExpect(jsonPath("$[0].membershipId").value(membershipId))
                .andExpect(jsonPath("$[1].method").value("TARJETA_SIMULADA"));

        BigDecimal stored = jdbc.queryForObject("SELECT saldo_actual FROM MONEDERO WHERE id_estudiante = ?",
                BigDecimal.class, student.studentId());
        assertThat(stored).isEqualByComparingTo("100.00");
    }

    @Test
    void newPurchaseReplacesCurrentSubscription() throws Exception {
        Student student = registerStudent();
        int bronce = createMembership("Bronce", "100.00", 30);
        int oro = createMembership("Oro", "200.00", 180);
        String subscriptionUrl = "/api/v1/finance/subscriptions/" + student.studentId();
        mvc.perform(json(post("/api/v1/finance/wallet/topup"), "{\"amount\":300}").with(student.auth()))
                .andExpect(status().isCreated());

        mvc.perform(json(post(subscriptionUrl), "{\"membershipId\":" + bronce + "}").with(student.auth()))
                .andExpect(status().isCreated());
        mvc.perform(json(post(subscriptionUrl), "{\"membershipId\":" + oro + "}").with(student.auth()))
                .andExpect(status().isCreated());

        mvc.perform(get(subscriptionUrl).with(staff(2, "ASESOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.membership.id").value(oro));
    }

    @Test
    void financialDataIsProtected() throws Exception {
        Student owner = registerStudent();
        Student other = registerStudent();
        int membershipId = createMembership("Diamante", "50.00", 30);

        mvc.perform(get("/api/v1/finance/wallet/" + owner.studentId()).with(other.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/finance/payments/" + owner.studentId()).with(other.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/finance/subscriptions/" + owner.studentId()),
                        "{\"membershipId\":" + membershipId + "}").with(other.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/finance/wallet/topup"), "{\"amount\":10}").with(ADMIN))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/finance/memberships"),
                        "{\"name\":\"PLUS\",\"price\":10,\"durationDays\":30}").with(owner.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/finance/wallet/999999").with(ADMIN))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/finance/memberships"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidAmountsAreRejected() throws Exception {
        Student student = registerStudent();
        for (String amount : new String[] {"0", "-5", "10.001", "100000000"}) {
            mvc.perform(json(post("/api/v1/finance/wallet/topup"), "{\"amount\":" + amount + "}")
                            .with(student.auth()))
                    .andExpect(status().isBadRequest());
        }
        Integer movements = jdbc.queryForObject("""
                SELECT COUNT(*) FROM MOVIMIENTO_MONEDERO m JOIN MONEDERO w ON w.id_monedero = m.id_monedero
                WHERE w.id_estudiante = ?""", Integer.class, student.studentId());
        assertThat(movements).isZero();
    }

    @Test
    void adminManagesCatalogButCannotRemovePurchasedMembership() throws Exception {
        int membershipId = createMembership("Temporal", "80.00", 30);
        String url = "/api/v1/finance/memberships/" + membershipId;
        mvc.perform(json(put(url), "{\"name\":\"Temporal 2\",\"price\":90,\"durationDays\":45}").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.durationDays").value(45));

        Student student = registerStudent();
        mvc.perform(json(post("/api/v1/finance/wallet/topup"), "{\"amount\":90}").with(student.auth()))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/api/v1/finance/subscriptions/" + student.studentId()),
                        "{\"membershipId\":" + membershipId + "}").with(student.auth()))
                .andExpect(status().isCreated());

        mvc.perform(delete(url).with(ADMIN)).andExpect(status().isConflict());
        mvc.perform(json(put(url), "{\"name\":\"Temporal 2\",\"price\":90,\"durationDays\":60}").with(ADMIN))
                .andExpect(status().isConflict());

        int unused = createMembership("Sin uso", "10.00", 30);
        mvc.perform(delete("/api/v1/finance/memberships/" + unused).with(ADMIN))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/finance/memberships/" + unused).with(student.auth()))
                .andExpect(status().isNotFound());
    }

    private int createMembership(String name, String price, int days) throws Exception {
        String body = mvc.perform(json(post("/api/v1/finance/memberships"),
                        "{\"name\":\"%s\",\"price\":%s,\"durationDays\":%d}".formatted(name, price, days)).with(ADMIN))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private Student registerStudent() throws Exception {
        String email = "finanzas-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Alumno Finanzas","email":"%s","password":"contrasena-segura-123","academicProgram":"Bachillerato"}
                        """.formatted(email))).andExpect(status().isCreated());
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.id_estudiante AS student_id, u.id_usuario AS user_id
                FROM ESTUDIANTE e JOIN USUARIO u ON u.id_usuario = e.id_usuario WHERE u.correo = ?
                """, email);
        return new Student(((Number) row.get("STUDENT_ID")).intValue(), ((Number) row.get("USER_ID")).intValue());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor staff(int userId, String role) {
        return jwt().jwt(token -> token.subject(String.valueOf(userId)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private record Student(int studentId, int userId) {
        RequestPostProcessor auth() { return staff(userId, "ESTUDIANTE"); }
    }
}
