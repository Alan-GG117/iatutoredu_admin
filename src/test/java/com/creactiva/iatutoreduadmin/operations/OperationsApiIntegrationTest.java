package com.creactiva.iatutoreduadmin.operations;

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
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OperationsApiIntegrationTest {
    private static final RequestPostProcessor ADMIN = staff(1, "ADMIN");
    private static final String PASSWORD = "contrasena-segura-123";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void studentBooksOnDemandAndTutorClosesSessionWithReport() throws Exception {
        Tutor tutor = createTutor();
        int subjectId = createSubject();
        Student student = registerStudent();
        topUp(student, "200.00");
        LocalDateTime start = futureSlot(2);

        int sessionId = bookingId(mvc.perform(json(post("/api/v1/tutoring/bookings"),
                        booking(tutor.tutorId(), subjectId, start, 45)).with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROGRAMADA"))
                .andExpect(jsonPath("$.bookingStatus").value("CONFIRMADA"))
                .andExpect(jsonPath("$.billingMode").value("MONEDERO"))
                .andExpect(jsonPath("$.amount").value(112.5))
                .andExpect(jsonPath("$.durationMinutes").value(45))
                .andExpect(jsonPath("$.link").value(startsWith("https://aula.test.invalid/sesion/")))
                .andReturn().getResponse().getContentAsString());
        assertThat(balance(student)).isEqualByComparingTo("87.50");

        // Otro estudiante no puede ocupar un horario que se traslapa con el del tutor; no se le cobra nada.
        Student other = registerStudent();
        topUp(other, "200.00");
        mvc.perform(json(post("/api/v1/tutoring/bookings"), booking(tutor.tutorId(), subjectId,
                        start.plusMinutes(30), 30)).with(other.auth()))
                .andExpect(status().isConflict());
        assertThat(balance(other)).isEqualByComparingTo("200.00");
        // Terminar justo cuando inicia la otra sesion no es traslape.
        mvc.perform(json(post("/api/v1/tutoring/bookings"), booking(tutor.tutorId(), subjectId,
                        start.minusMinutes(30), 30)).with(other.auth()))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/tutoring/tutors/" + tutor.tutorId() + "/agenda")
                        .param("from", start.minusDays(1).toString()).param("to", start.plusDays(1).toString())
                        .with(other.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].startAt").value(start.toString() + ":00"));

        String reportUrl = "/api/v1/tutoring/sessions/" + sessionId + "/closure-report";
        mvc.perform(json(post(reportUrl), closureReport()).with(tutor.auth()))
                .andExpect(status().isConflict());

        // Se simula que la sesion ya ocurrio.
        LocalDateTime past = LocalDateTime.now().minusHours(2).truncatedTo(ChronoUnit.MINUTES);
        jdbc.update("UPDATE SESION SET inicio = ?, fin = ? WHERE id_sesion = ?", past, past.plusMinutes(45),
                sessionId);

        mvc.perform(json(post(reportUrl), closureReport()).with(student.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(post(reportUrl), """
                        {"topics":" ","obstacles":"Ninguno","suggestedActivities":"Ejercicios",
                         "comprehension":"Alta"}""").with(tutor.auth()))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post(reportUrl), closureReport()).with(tutor.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.topics").value("Limites y derivadas"))
                .andExpect(jsonPath("$.continuityRequired").value(true))
                .andExpect(jsonPath("$.authorUserId").value(tutor.userId()));
        mvc.perform(json(post(reportUrl), closureReport()).with(tutor.auth()))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/tutoring/sessions/" + sessionId).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA"))
                .andExpect(jsonPath("$.bookingStatus").value("COMPLETA"));
        mvc.perform(get(reportUrl).with(staff(2, "ASESOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obstacles").value("Regla de la cadena"));
        mvc.perform(get("/api/v1/tutoring/sessions/" + sessionId).with(other.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tutoring/tutor/sessions").with(tutor.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/v1/tutoring/students/" + student.studentId() + "/sessions").with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void activeMembershipCoversBookingWithoutCharge() throws Exception {
        Tutor tutor = createTutor();
        int subjectId = createSubject();
        Student student = registerStudent();
        int membershipId = JsonPath.read(mvc.perform(json(post("/api/v1/finance/memberships"),
                        "{\"name\":\"Oro\",\"price\":100,\"durationDays\":180}").with(ADMIN))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        topUp(student, "150.00");
        mvc.perform(json(post("/api/v1/finance/subscriptions/" + student.studentId()),
                        "{\"membershipId\":" + membershipId + "}").with(student.auth()))
                .andExpect(status().isCreated());

        mvc.perform(json(post("/api/v1/tutoring/bookings"), booking(tutor.tutorId(), subjectId, futureSlot(3), 120))
                        .with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.billingMode").value("MEMBRESIA"))
                .andExpect(jsonPath("$.amount").value(0));
        assertThat(balance(student)).isEqualByComparingTo("50.00");
    }

    @Test
    void insufficientBalanceRejectsBookingWithoutSideEffects() throws Exception {
        Tutor tutor = createTutor();
        int subjectId = createSubject();
        Student student = registerStudent();
        topUp(student, "10.00");

        mvc.perform(json(post("/api/v1/tutoring/bookings"), booking(tutor.tutorId(), subjectId, futureSlot(4), 15))
                        .with(student.auth()))
                .andExpect(status().isConflict());

        assertThat(balance(student)).isEqualByComparingTo("10.00");
        Integer bookings = jdbc.queryForObject("SELECT COUNT(*) FROM RESERVA_HORA_TUTOR WHERE id_estudiante = ?",
                Integer.class, student.studentId());
        assertThat(bookings).isZero();
    }

    @Test
    void bookingInputIsValidated() throws Exception {
        Tutor tutor = createTutor();
        int subjectId = createSubject();
        Student student = registerStudent();

        mvc.perform(json(post("/api/v1/tutoring/bookings"), booking(tutor.tutorId(), subjectId, futureSlot(5), 10))
                        .with(student.auth()))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/v1/tutoring/bookings"), "{\"subjectId\":" + subjectId + "}")
                        .with(student.auth()))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/v1/tutoring/bookings"), booking(999999, subjectId, futureSlot(5), 30))
                        .with(student.auth()))
                .andExpect(status().isNotFound());
        mvc.perform(json(post("/api/v1/tutoring/bookings"), booking(tutor.tutorId(), subjectId, futureSlot(5), 30))
                        .with(tutor.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tutoring/tutors/" + tutor.tutorId() + "/agenda").param("from", "manana")
                        .with(student.auth()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tutoring/tutors"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminRegistersTutorWhoCanLogIn() throws Exception {
        Tutor tutor = createTutor();

        mvc.perform(json(post("/api/v1/auth/login"), "{\"email\":\"%s\",\"password\":\"%s\"}"
                        .formatted(tutor.email(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("TUTOR"));
        mvc.perform(get("/api/v1/tutoring/tutors").with(staff(5, "ESTUDIANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tutorId == %d)].specialty".formatted(tutor.tutorId()))
                        .value("Matematicas"));

        String body = tutorBody(tutor.email());
        mvc.perform(json(post("/api/v1/users/tutors"), body).with(ADMIN))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/v1/users/tutors"), tutorBody("otro-" + UUID.randomUUID() + "@example.com"))
                        .with(staff(9, "ASESOR")))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/users/tutors"), "{\"name\":\"Sin correo\"}").with(ADMIN))
                .andExpect(status().isBadRequest());
    }

    @Test
    void supportTicketFlowMeasuresSla() throws Exception {
        Student student = registerStudent();
        Student other = registerStudent();
        Advisor advisor = createAdvisor();
        Advisor otherAdvisor = createAdvisor();

        int ticketId = JsonPath.read(mvc.perform(json(post("/api/v1/support/tickets"),
                        "{\"description\":\"La IA no pudo explicar integrales\"}").with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ABIERTO"))
                .andExpect(jsonPath("$.priority").value("MEDIA"))
                .andExpect(jsonPath("$.withinSla").value(true))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String url = "/api/v1/support/tickets/" + ticketId;

        mvc.perform(get(url).with(other.auth())).andExpect(status().isForbidden());
        mvc.perform(json(patch(url + "/response"), "{\"response\":\"Hola\"}").with(advisor.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(patch(url + "/assignment"), "{\"advisorId\":" + otherAdvisor.advisorId() + "}")
                        .with(advisor.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(patch(url + "/assignment"),
                        "{\"advisorId\":" + advisor.advisorId() + ",\"priority\":\"ALTA\"}").with(advisor.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advisorId").value(advisor.advisorId()))
                .andExpect(jsonPath("$.priority").value("ALTA"))
                .andExpect(jsonPath("$.assignedAt").isNotEmpty());
        mvc.perform(patch(url + "/close").with(advisor.auth())).andExpect(status().isConflict());
        mvc.perform(json(patch(url + "/response"), "{\"response\":\"Revisa este video y ejercicios\"}")
                        .with(otherAdvisor.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(patch(url + "/response"), "{\"response\":\"Revisa este video y ejercicios\"}")
                        .with(advisor.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_REVISION"))
                .andExpect(jsonPath("$.firstResponseAt").isNotEmpty());
        mvc.perform(patch(url + "/close").with(advisor.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CERRADO"))
                .andExpect(jsonPath("$.withinSla").value(true));
        mvc.perform(patch(url + "/close").with(ADMIN)).andExpect(status().isConflict());

        mvc.perform(get("/api/v1/support/tickets").with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/support/tickets").param("status", "PERDIDO").with(student.auth()))
                .andExpect(status().isBadRequest());

        // Dos tickets historicos cerrados: uno en 2 h (cumple) y otro en 26 h (incumple).
        moveTicket(ticketId, LocalDateTime.of(2020, 1, 1, 10, 0), LocalDateTime.of(2020, 1, 1, 12, 0));
        int slowId = JsonPath.read(mvc.perform(json(post("/api/v1/support/tickets"), "{\"description\":\"Otra\"}")
                .with(student.auth())).andReturn().getResponse().getContentAsString(), "$.id");
        moveTicket(slowId, LocalDateTime.of(2020, 1, 1, 11, 0), LocalDateTime.of(2020, 1, 2, 13, 0));

        mvc.perform(get("/api/v1/support/sla").param("from", "2020-01-01T00:00").param("to", "2020-01-03T00:00")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetHours").value(24))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.closedWithinSla").value(1))
                .andExpect(jsonPath("$.closedOutsideSla").value(1))
                .andExpect(jsonPath("$.averageResolutionHours").value(14.0))
                .andExpect(jsonPath("$.compliancePercent").value(50.0));
        mvc.perform(get("/api/v1/support/sla").with(student.auth())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/support/tickets/" + slowId).with(student.auth()))
                .andExpect(jsonPath("$.withinSla").value(false))
                .andExpect(jsonPath("$.elapsedMinutes").value(26 * 60));
    }

    private void moveTicket(int ticketId, LocalDateTime createdAt, LocalDateTime closedAt) {
        jdbc.update("""
                UPDATE SOPORTE SET fecha_creacion = ?, fecha_cierre = ?, estado = 'CERRADO',
                       respuesta = COALESCE(respuesta, 'Atendido') WHERE id_soporte = ?""",
                createdAt, closedAt, ticketId);
    }

    private Tutor createTutor() throws Exception {
        String email = "tutor-" + UUID.randomUUID() + "@example.com";
        String body = mvc.perform(json(post("/api/v1/users/tutors"), tutorBody(email)).with(ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.specialty").value("Matematicas"))
                .andReturn().getResponse().getContentAsString();
        return new Tutor(JsonPath.read(body, "$.tutorId"), JsonPath.read(body, "$.userId"), email);
    }

    private static String tutorBody(String email) {
        return """
                {"name":"Tutor Prueba","email":"%s","password":"%s","specialty":"Matematicas"}
                """.formatted(email, PASSWORD);
    }

    private Advisor createAdvisor() {
        String email = "asesor-" + UUID.randomUUID() + "@example.com";
        Integer roleId = jdbc.queryForObject("SELECT id_rol FROM ROL WHERE nombre = 'ASESOR'", Integer.class);
        jdbc.update("INSERT INTO USUARIO (id_rol, nombre, correo, contrasena_hash, fecha_registro) " +
                "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)", roleId, "Asesor Soporte", email, "hash-solo-prueba");
        Integer userId = jdbc.queryForObject("SELECT id_usuario FROM USUARIO WHERE correo = ?", Integer.class, email);
        jdbc.update("INSERT INTO ASESOR_ACADEMICO (id_usuario, region_asignada) VALUES (?, ?)", userId, "Centro");
        Integer advisorId = jdbc.queryForObject("SELECT id_asesor FROM ASESOR_ACADEMICO WHERE id_usuario = ?",
                Integer.class, userId);
        return new Advisor(userId, advisorId);
    }

    private int createSubject() throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/academic/subjects"),
                        "{\"name\":\"Calculo\",\"educationLevel\":\"Bachillerato\"}").with(ADMIN))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private Student registerStudent() throws Exception {
        String email = "agenda-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Alumno Agenda","email":"%s","password":"%s","academicProgram":"Bachillerato"}
                        """.formatted(email, PASSWORD))).andExpect(status().isCreated());
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.id_estudiante AS student_id, u.id_usuario AS user_id
                FROM ESTUDIANTE e JOIN USUARIO u ON u.id_usuario = e.id_usuario WHERE u.correo = ?
                """, email);
        return new Student(((Number) row.get("STUDENT_ID")).intValue(), ((Number) row.get("USER_ID")).intValue());
    }

    private void topUp(Student student, String amount) throws Exception {
        mvc.perform(json(post("/api/v1/finance/wallet/topup"), "{\"amount\":" + amount + "}").with(student.auth()))
                .andExpect(status().isCreated());
    }

    private BigDecimal balance(Student student) {
        return jdbc.queryForObject("SELECT saldo_actual FROM MONEDERO WHERE id_estudiante = ?", BigDecimal.class,
                student.studentId());
    }

    /** Horario futuro en minutos exactos, a varios dias para no depender de la hora de ejecucion. */
    private static LocalDateTime futureSlot(int daysAhead) {
        return LocalDateTime.now().plusDays(daysAhead).withHour(16).truncatedTo(ChronoUnit.HOURS);
    }

    private static String booking(int tutorId, int subjectId, LocalDateTime start, int minutes) {
        return "{\"tutorId\":%d,\"subjectId\":%d,\"startAt\":\"%s\",\"durationMinutes\":%d}"
                .formatted(tutorId, subjectId, start, minutes);
    }

    private static String closureReport() {
        return """
                {"topics":"Limites y derivadas","obstacles":"Regla de la cadena",
                 "suggestedActivities":"Ejercicios 1 a 10","comprehension":"Media","continuityRequired":true}""";
    }

    private static int bookingId(String body) {
        return JsonPath.read(body, "$.sessionId");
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

    private record Tutor(int tutorId, int userId, String email) {
        RequestPostProcessor auth() { return staff(userId, "TUTOR"); }
    }

    private record Advisor(int userId, int advisorId) {
        RequestPostProcessor auth() { return staff(userId, "ASESOR"); }
    }
}
