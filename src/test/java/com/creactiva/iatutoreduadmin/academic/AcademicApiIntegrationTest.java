package com.creactiva.iatutoreduadmin.academic;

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

import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AcademicApiIntegrationTest {
    private static final RequestPostProcessor ADMIN = staff(9001, "ADMIN");
    private static final RequestPostProcessor ADVISOR = staff(9002, "ASESOR");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void advisorManagesPlanAndActivitiesUpdateStudentProgress() throws Exception {
        RegisteredStudent student = registerStudent();
        int algebra = createSubject("Algebra");
        int physics = createSubject("Fisica");
        int chemistry = createSubject("Quimica");
        String plansUrl = "/api/v1/academic/plans/" + student.studentId();

        mvc.perform(json(post(plansUrl), planBody(algebra, physics)).with(ADVISOR))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subjects.length()").value(2))
                .andExpect(jsonPath("$.subjects[0].status").value("PENDIENTE"));
        mvc.perform(json(post(plansUrl), planBody(algebra)).with(ADVISOR))
                .andExpect(status().isConflict());

        mvc.perform(json(patch(plansUrl + "/subjects/" + algebra), "{\"status\":\"COMPLETADA\"}").with(ADVISOR))
                .andExpect(status().isOk());
        mvc.perform(json(put(plansUrl), planBody(algebra, chemistry)).with(ADVISOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects[?(@.subjectId == " + algebra + ")].status").value("COMPLETADA"))
                .andExpect(jsonPath("$.subjects[?(@.subjectId == " + chemistry + ")].status").value("PENDIENTE"));

        String activitiesUrl = "/api/v1/academic/activities/" + student.studentId();
        int first = createdId(mvc.perform(json(post(activitiesUrl), "{\"type\":\"QUIZ\"}").with(ADVISOR))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(json(post(activitiesUrl), "{\"type\":\"EJERCICIO\"}").with(ADVISOR))
                .andExpect(status().isCreated());

        mvc.perform(patch(activitiesUrl + "/" + first + "/complete").with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETADA"));
        mvc.perform(patch(activitiesUrl + "/" + first + "/complete").with(student.auth()))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/academic/progress/" + student.studentId()).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.globalPercentage").value(50.0))
                .andExpect(jsonPath("$.completedActivities").value(1))
                .andExpect(jsonPath("$.totalActivities").value(2))
                .andExpect(jsonPath("$.subjects.length()").value(2));

        mvc.perform(delete("/api/v1/academic/subjects/" + algebra).with(ADMIN))
                .andExpect(status().isConflict());
    }

    @Test
    void studentOnlyReadsOwnAcademicData() throws Exception {
        RegisteredStudent owner = registerStudent();
        RegisteredStudent other = registerStudent();

        mvc.perform(get("/api/v1/academic/progress/" + owner.studentId()).with(owner.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.globalPercentage").value(0.0));
        mvc.perform(get("/api/v1/academic/progress/" + owner.studentId()).with(other.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/academic/activities/" + owner.studentId()), "{\"type\":\"QUIZ\"}")
                        .with(owner.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/academic/subjects"), "{\"name\":\"Historia\",\"educationLevel\":\"Bachillerato\"}")
                        .with(owner.auth()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/academic/progress/" + owner.studentId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void evaluationsAreValidatedAndListed() throws Exception {
        RegisteredStudent student = registerStudent();
        String url = "/api/v1/academic/evaluations/" + student.studentId();

        mvc.perform(json(post(url), "{\"score\":101}").with(ADVISOR))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post(url), "{\"score\":88.5,\"feedback\":\"Buen avance\"}").with(ADVISOR))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(88.5));
        mvc.perform(get(url).with(student.auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].feedback").value("Buen avance"));
    }

    @Test
    void advisorGetsNotFoundForUnknownStudent() throws Exception {
        mvc.perform(get("/api/v1/academic/progress/999999").with(ADVISOR))
                .andExpect(status().isNotFound());
    }

    private RegisteredStudent registerStudent() throws Exception {
        String email = "alumno-" + UUID.randomUUID() + "@example.com";
        mvc.perform(json(post("/api/v1/auth/register"), """
                        {"name":"Alumno Prueba","email":"%s","password":"contrasena-segura-123","academicProgram":"Bachillerato"}
                        """.formatted(email)))
                .andExpect(status().isCreated());
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.id_estudiante AS student_id, u.id_usuario AS user_id
                FROM ESTUDIANTE e JOIN USUARIO u ON u.id_usuario = e.id_usuario
                WHERE u.correo = ?""", email);
        return new RegisteredStudent(((Number) row.get("STUDENT_ID")).intValue(),
                ((Number) row.get("USER_ID")).intValue());
    }

    private int createSubject(String name) throws Exception {
        String body = "{\"name\":\"%s\",\"educationLevel\":\"Bachillerato\"}".formatted(name);
        return createdId(mvc.perform(json(post("/api/v1/academic/subjects"), body).with(ADMIN))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private static int createdId(String responseBody) {
        return JsonPath.read(responseBody, "$.id");
    }

    private static String planBody(Integer... subjectIds) {
        return "{\"objective\":\"Aprobar el semestre\",\"subjectIds\":" + java.util.Arrays.toString(subjectIds) + "}";
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor staff(int userId, String role) {
        return jwt().jwt(token -> token.subject(String.valueOf(userId)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private record RegisteredStudent(int studentId, int userId) {
        RequestPostProcessor auth() {
            return staff(userId, "ESTUDIANTE");
        }
    }
}
