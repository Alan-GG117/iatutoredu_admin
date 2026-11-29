package com.creactiva.iatutoreduadmin.integration;

import com.creactiva.iatutoreduadmin.integration.adapter.out.log.LoggingEventPublisher;
import com.creactiva.iatutoreduadmin.integration.application.port.out.IntegrationEventPublisher;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEventType;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.Envelope;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.SuscripcionActivadaEvent;
import com.jayway.jsonpath.JsonPath;
import com.creactiva.iatutoreduadmin.finance.application.port.out.WalletPort;
import com.creactiva.iatutoreduadmin.support.TestJwt;
import com.creactiva.iatutoreduadmin.support.TestWallet;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestJwt.LookupConfiguration.class)
class IntegrationApiIntegrationTest {
    private static final String API_KEY = "test-only-internal-api-key-not-for-production";
    private static final RequestPostProcessor ADMIN = staff(1, "ADMIN");
    private static final RequestPostProcessor ADVISOR = staff(2, "ASESOR_ACADEMICO");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired WalletPort wallets;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JsonMapper mapper;
    @MockitoSpyBean IntegrationEventPublisher publisher;

    @Test
    void internalEndpointsRequireServiceApiKey() throws Exception {
        Student student = registerStudent();
        String url = "/api/v1/internal/students/" + student.studentId() + "/profile";

        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header("X-API-Key", "clave-incorrecta-clave-incorrecta-123"))
                .andExpect(status().isUnauthorized());
        // La cadena interna ignora los Bearer tokens de usuario (no es un Resource Server): sigue sin autenticar.
        mvc.perform(get(url).header("Authorization", "Bearer eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ4In0.firma"))
                .andExpect(status().isUnauthorized());
        // Aun con un usuario autenticado en el contexto, sin el rol de servicio no hay acceso.
        mvc.perform(get(url).with(student.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(get(url).header("X-API-Key", API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(student.studentId()))
                .andExpect(jsonPath("$.name").value("Alumno Integracion"))
                .andExpect(jsonPath("$.academicProgram").value("Bachillerato"))
                .andExpect(jsonPath("$.email").doesNotExist());
        // La API key no sirve para el resto de la API.
        mvc.perform(get("/api/v1/finance/memberships").header("X-API-Key", API_KEY))
                .andExpect(status().isUnauthorized());
        mvc.perform(service(get("/api/v1/internal/students/999999/profile"))).andExpect(status().isNotFound());
    }

    @Test
    void subscriptionPurchasePublishesEventAndInternalQueryReflectsIt() throws Exception {
        Student student = registerStudent();
        String url = "/api/v1/internal/students/" + student.studentId() + "/subscription";
        mvc.perform(service(get(url)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        int membershipId = JsonPath.read(mvc.perform(json(post("/api/v1/finance/memberships"),
                        "{\"name\":\"Diamante\",\"price\":100,\"durationDays\":180}").with(ADMIN))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        clearInvocations(publisher);

        // Compra rechazada por saldo insuficiente: la transaccion se revierte y no se publica nada.
        mvc.perform(json(post("/api/v1/finance/subscriptions/" + student.studentId()),
                        "{\"membershipId\":" + membershipId + "}").with(student.auth()))
                .andExpect(status().isConflict());
        verify(publisher, never()).publish(any());

        TestWallet.fund(wallets, transactions, student.studentId(), "100.00");
        mvc.perform(json(post("/api/v1/finance/subscriptions/" + student.studentId()),
                        "{\"membershipId\":" + membershipId + "}").with(student.auth()))
                .andExpect(status().isCreated());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Envelope<?>> captor = ArgumentCaptor.forClass(Envelope.class);
        verify(publisher).publish(captor.capture());
        Envelope<?> event = captor.getValue();
        assertThat(event.type()).isEqualTo(IntegrationEventType.SUSCRIPCION_ACTIVADA);
        SuscripcionActivadaEvent payload = (SuscripcionActivadaEvent) event.payload();
        assertThat(payload.idEstudiante()).isEqualTo(student.studentId());
        assertThat(payload.tipoMembresia()).isEqualTo("Diamante");

        // Formato JSON del contrato (snake_case en el contenido).
        String wire = mapper.writeValueAsString(new LoggingEventPublisher(mapper).toWire(event));
        assertThat((String) JsonPath.read(wire, "$.type")).isEqualTo("SuscripcionActivada");
        assertThat((Integer) JsonPath.read(wire, "$.payload.id_estudiante")).isEqualTo(student.studentId());
        assertThat((String) JsonPath.read(wire, "$.payload.tipo_membresia")).isEqualTo("Diamante");
        assertThat((String) JsonPath.read(wire, "$.payload.fecha_vigencia")).isNotBlank();

        mvc.perform(service(get(url)))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.membershipName").value("Diamante"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());
    }

    @Test
    void progressEventUpdatesSubjectAndIsIdempotent() throws Exception {
        Student student = registerStudent();
        int algebra = createSubject("Algebra");
        int fisica = createSubject("Fisica");
        int quimica = createSubject("Quimica");
        mvc.perform(json(post("/api/v1/academic/plans/" + student.studentId()),
                        "{\"objective\":\"Preparar examen\",\"subjectIds\":[%d,%d]}".formatted(algebra, fisica))
                        .with(ADVISOR))
                .andExpect(status().isCreated());

        String eventId = UUID.randomUUID().toString();
        String body = event(eventId, "NivelProgresoActualizado", """
                {"id_estudiante":%d,"id_materia":%d,"nuevo_porcentaje":45.5}""".formatted(student.studentId(), algebra));
        mvc.perform(service(json(post("/api/v1/internal/events"), body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PROCESADO"))
                .andExpect(jsonPath("$.type").value("NivelProgresoActualizado"));
        mvc.perform(service(json(post("/api/v1/internal/events"), body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("DUPLICADO"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM EVENTO_PROCESADO WHERE id_evento = ?", Integer.class,
                eventId)).isEqualTo(1);

        mvc.perform(get("/api/v1/academic/plans/" + student.studentId()).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects[?(@.subjectId == %d)].status".formatted(algebra)).value("EN_CURSO"))
                .andExpect(jsonPath("$.subjects[?(@.subjectId == %d)].progressPercent".formatted(algebra))
                        .value(45.5))
                .andExpect(jsonPath("$.subjects[?(@.subjectId == %d)].progressPercent".formatted(fisica)).value(0.0));

        mvc.perform(service(json(post("/api/v1/internal/events"), event(UUID.randomUUID().toString(),
                        "NivelProgresoActualizado", """
                        {"id_estudiante":%d,"id_materia":%d,"nuevo_porcentaje":100}"""
                                .formatted(student.studentId(), algebra)))))
                .andExpect(jsonPath("$.outcome").value("PROCESADO"));
        mvc.perform(get("/api/v1/academic/plans/" + student.studentId()).with(student.auth()))
                .andExpect(jsonPath("$.subjects[?(@.subjectId == %d)].status".formatted(algebra)).value("COMPLETADA"));

        mvc.perform(service(json(post("/api/v1/internal/events"), event(UUID.randomUUID().toString(),
                        "NivelProgresoActualizado", """
                        {"id_estudiante":%d,"id_materia":%d,"nuevo_porcentaje":20}"""
                                .formatted(student.studentId(), quimica)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("IGNORADO"));
    }

    @Test
    void invalidEventsAreRejectedAndNotRecorded() throws Exception {
        Student student = registerStudent();
        String eventId = UUID.randomUUID().toString();

        mvc.perform(service(json(post("/api/v1/internal/events"), event(eventId, "NivelProgresoActualizado", """
                        {"id_estudiante":%d,"id_materia":1,"nuevo_porcentaje":101}""".formatted(student.studentId())))))
                .andExpect(status().isBadRequest());
        mvc.perform(service(json(post("/api/v1/internal/events"), event(eventId, "RiesgoAbandonoDetectado", """
                        {"id_estudiante":%d}""".formatted(student.studentId())))))
                .andExpect(status().isBadRequest());
        mvc.perform(service(json(post("/api/v1/internal/events"), event(eventId, "SuscripcionActivada", "{}"))))
                .andExpect(status().isBadRequest());
        mvc.perform(service(json(post("/api/v1/internal/events"), event(eventId, "PreguntaRespondida", "{}"))))
                .andExpect(status().isBadRequest());
        mvc.perform(service(json(post("/api/v1/internal/events"), event(eventId, "TutorHumanoSolicitado", "[]"))))
                .andExpect(status().isBadRequest());
        mvc.perform(service(json(post("/api/v1/internal/events"),
                        "{\"type\":\"TutorHumanoSolicitado\",\"payload\":{}}")))
                .andExpect(status().isBadRequest());
        mvc.perform(service(json(post("/api/v1/internal/events"), event(eventId, "RiesgoAbandonoDetectado", """
                        {"id_estudiante":999999,"dias_inactivo":7}"""))))
                .andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM EVENTO_PROCESADO WHERE id_evento = ?", Integer.class,
                eventId)).isZero();
    }

    @Test
    void agentEventsOpenSupportTickets() throws Exception {
        Student student = registerStudent();
        Advisor advisor = createAdvisor();
        mvc.perform(get("/api/v1/crm/students/" + student.studentId()).with(ADMIN)).andExpect(status().isOk());
        mvc.perform(json(patch("/api/v1/crm/students/" + student.studentId() + "/advisor"),
                        "{\"advisorId\":" + advisor.advisorId() + "}").with(ADMIN))
                .andExpect(status().isOk());

        String longContext = "El estudiante pregunta por derivadas. ".repeat(200);
        mvc.perform(service(json(post("/api/v1/internal/events"), event(UUID.randomUUID().toString(),
                        "TutorHumanoSolicitado", mapper.writeValueAsString(Map.of(
                                "id_estudiante", student.studentId(),
                                "motivo", "Baja confianza en la respuesta",
                                "contexto_conversacion", longContext))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PROCESADO"));
        mvc.perform(service(json(post("/api/v1/internal/events"), event(UUID.randomUUID().toString(),
                        "RiesgoAbandonoDetectado", """
                        {"id_estudiante":%d,"dias_inactivo":7}""".formatted(student.studentId())))))
                .andExpect(status().isOk());

        String tickets = mvc.perform(get("/api/v1/support/tickets").with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        // Mas reciente primero: la alerta de abandono.
        assertThat((String) JsonPath.read(tickets, "$[0].priority")).isEqualTo("ALTA");
        assertThat((Integer) JsonPath.read(tickets, "$[0].advisorId")).isEqualTo(advisor.advisorId());
        assertThat((String) JsonPath.read(tickets, "$[0].assignedAt")).isNotBlank();
        String derivation = JsonPath.read(tickets, "$[1].description");
        assertThat(derivation).startsWith("[Derivacion del Tutor IA] Motivo: Baja confianza en la respuesta")
                .hasSize(2000);
        assertThat((String) JsonPath.read(tickets, "$[1].priority")).isEqualTo("MEDIA");
        assertThat((Object) JsonPath.read(tickets, "$[1].advisorId")).isNull();

        mvc.perform(get("/api/v1/support/tickets").with(advisor.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].description").value(startsWith("[Riesgo de abandono]")));
    }

    private static String event(String eventId, String type, String payload) {
        return """
                {"eventId":"%s","type":"%s","occurredAt":"2026-11-13T10:00:00","payload":%s}"""
                .formatted(eventId, type, payload);
    }

    private int createSubject(String name) throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/academic/subjects"),
                        "{\"name\":\"%s\",\"educationLevel\":\"Bachillerato\"}".formatted(name)).with(ADMIN))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private Advisor createAdvisor() {
        String email = "asesor-int-" + UUID.randomUUID() + "@example.com";
        Integer roleId = jdbc.queryForObject("SELECT id_rol FROM ROL WHERE nombre = 'ASESOR_ACADEMICO'", Integer.class);
        jdbc.update("INSERT INTO USUARIO (id_rol, nombre, correo, contrasena_hash, fecha_registro) " +
                "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)", roleId, "Asesor Integracion", email, "hash-solo-prueba");
        Integer userId = jdbc.queryForObject("SELECT id_usuario FROM USUARIO WHERE correo = ?", Integer.class, email);
        jdbc.update("INSERT INTO ASESOR_ACADEMICO (id_usuario, region_asignada) VALUES (?, ?)", userId, "Centro");
        Integer advisorId = jdbc.queryForObject("SELECT id_asesor FROM ASESOR_ACADEMICO WHERE id_usuario = ?",
                Integer.class, userId);
        return new Advisor(userId, advisorId);
    }

    private Student registerStudent() throws Exception {
        String email = "integracion-" + UUID.randomUUID() + "@example.com";
        int userId = TestJwt.syncStudent(mvc, email);
        // Auth0 no aporta el programa academico; se fija el perfil que verifican las pruebas del API interno.
        jdbc.update("UPDATE USUARIO SET nombre = ? WHERE id_usuario = ?", "Alumno Integracion", userId);
        jdbc.update("UPDATE ESTUDIANTE SET programa_academico = ? WHERE id_usuario = ?", "Bachillerato", userId);
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.id_estudiante AS student_id, u.id_usuario AS user_id
                FROM ESTUDIANTE e JOIN USUARIO u ON u.id_usuario = e.id_usuario WHERE u.correo = ?
                """, email);
        return new Student(((Number) row.get("STUDENT_ID")).intValue(), ((Number) row.get("USER_ID")).intValue());
    }

    private static MockHttpServletRequestBuilder service(MockHttpServletRequestBuilder request) {
        return request.header("X-API-Key", API_KEY);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor staff(int userId, String role) {
        return TestJwt.user(userId, role);
    }

    private record Student(int studentId, int userId) {
        RequestPostProcessor auth() { return staff(userId, "ESTUDIANTE"); }
    }

    private record Advisor(int userId, int advisorId) {
        RequestPostProcessor auth() { return staff(userId, "ASESOR_ACADEMICO"); }
    }
}
