package com.creactiva.iatutoreduadmin.crm;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CrmApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void studentCanSubmitMetadataAndAdvisorCanVerifyBeforeApproval() throws Exception {
        Student student = registerStudent();
        String docsUrl = "/api/v1/crm/students/" + student.studentId() + "/documents";
        mvc.perform(get("/api/v1/crm/students/" + student.studentId()).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NUEVO"));

        String document = mvc.perform(json(post(docsUrl), "{\"name\":\"identificacion.pdf\",\"type\":\"IDENTIFICACION\"}")
                        .with(student.auth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDIENTE"))
                .andReturn().getResponse().getContentAsString();
        int documentId = JsonPath.read(document, "$.id");
        mvc.perform(get(docsUrl).with(student.auth()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));

        mvc.perform(json(patch("/api/v1/crm/students/" + student.studentId() + "/status"),
                        "{\"status\":\"EN_REVISION\"}").with(staff(student.userId(), "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(json(patch(docsUrl + "/" + documentId + "/verification"),
                        "{\"status\":\"VERIFICADO\",\"note\":\"Legible\"}")
                        .with(staff(student.userId(), "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewerUserId").value(student.userId()));
        mvc.perform(json(patch("/api/v1/crm/students/" + student.studentId() + "/status"),
                        "{\"status\":\"APROBADO\"}").with(staff(student.userId(), "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APROBADO"));
        mvc.perform(get("/api/v1/crm/students/" + student.studentId() + "/transitions").with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[2].newStatus").value("APROBADO"));
        mvc.perform(get("/api/v1/crm/students/" + student.studentId() + "/transitions").with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[2].newStatus").value("APROBADO"));
    }

    @Test
    void approvalRequiresVerifiedDocumentsAndTransitionsAreEnforced() throws Exception {
        Student student = registerStudent();
        String statusUrl = "/api/v1/crm/students/" + student.studentId() + "/status";
        mvc.perform(json(patch(statusUrl), "{\"status\":\"ACTIVO\"}").with(staff(student.userId(), "ADMIN")))
                .andExpect(status().isConflict());
        mvc.perform(json(patch(statusUrl), "{\"status\":\"EN_REVISION\"}").with(staff(student.userId(), "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(json(patch(statusUrl), "{\"status\":\"APROBADO\"}").with(staff(student.userId(), "ADMIN")))
                .andExpect(status().isConflict());
    }

    @Test
    void studentsCannotVerifyDocumentsOrReadAnotherStudentsFile() throws Exception {
        Student owner = registerStudent();
        Student other = registerStudent();
        String docsUrl = "/api/v1/crm/students/" + owner.studentId() + "/documents";
        String document = mvc.perform(json(post(docsUrl), "{\"name\":\"constancia\",\"type\":\"ACADEMICO\"}")
                        .with(owner.auth()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int documentId = JsonPath.read(document, "$.id");
        mvc.perform(get("/api/v1/crm/students/" + owner.studentId()).with(other.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(patch(docsUrl + "/" + documentId + "/verification"), "{\"status\":\"VERIFICADO\"}")
                        .with(owner.auth()))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyTheAssignedAdvisorCanManageTheExpediente() throws Exception {
        Student student = registerStudent();
        Advisor advisor = createAdvisor();
        String url = "/api/v1/crm/students/" + student.studentId();
        mvc.perform(json(patch(url + "/advisor"), "{\"advisorId\":" + advisor.advisorId() + "}")
                        .with(staff(student.userId(), "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advisorId").value(advisor.advisorId()));
        mvc.perform(get(url).with(staff(advisor.userId(), "ASESOR")))
                .andExpect(status().isOk());
        mvc.perform(json(patch(url + "/status"), "{\"status\":\"EN_REVISION\"}")
                        .with(staff(advisor.userId(), "ASESOR")))
                .andExpect(status().isOk());

        Student unassignedStudent = registerStudent();
        mvc.perform(get("/api/v1/crm/students/" + unassignedStudent.studentId())
                        .with(staff(advisor.userId(), "ASESOR")))
                .andExpect(status().isForbidden());
    }

    private Student registerStudent() throws Exception {
        String email = "crm-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Alumno CRM","email":"%s","password":"contrasena-segura-123","academicProgram":"Bachillerato"}
                        """.formatted(email))).andExpect(status().isCreated());
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.id_estudiante AS student_id, u.id_usuario AS user_id
                FROM ESTUDIANTE e JOIN USUARIO u ON u.id_usuario = e.id_usuario WHERE u.correo = ?
                """, email);
        return new Student(((Number) row.get("STUDENT_ID")).intValue(), ((Number) row.get("USER_ID")).intValue());
    }

    private Advisor createAdvisor() {
        String email = "asesor-" + UUID.randomUUID() + "@example.com";
        Integer roleId = jdbc.queryForObject("SELECT id_rol FROM ROL WHERE nombre = 'ASESOR'", Integer.class);
        jdbc.update("INSERT INTO USUARIO (id_rol, nombre, correo, contrasena_hash, fecha_registro) " +
                        "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)",
                roleId, "Asesor CRM", email, "hash-solo-prueba");
        Integer userId = jdbc.queryForObject("SELECT id_usuario FROM USUARIO WHERE correo = ?", Integer.class, email);
        jdbc.update("INSERT INTO ASESOR_ACADEMICO (id_usuario, region_asignada) VALUES (?, ?)", userId, "Norte");
        Integer advisorId = jdbc.queryForObject("SELECT id_asesor FROM ASESOR_ACADEMICO WHERE id_usuario = ?",
                Integer.class, userId);
        return new Advisor(userId, advisorId);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor staff(int userId, String role) {
        return jwt().jwt(token -> token.subject(String.valueOf(userId)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private record Student(int studentId, int userId) {
        RequestPostProcessor auth() { return staff(userId, "ESTUDIANTE"); }
    }
    private record Advisor(int userId, int advisorId) { }
}
