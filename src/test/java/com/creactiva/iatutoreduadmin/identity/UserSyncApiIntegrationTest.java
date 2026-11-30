package com.creactiva.iatutoreduadmin.identity;

import com.creactiva.iatutoreduadmin.support.TestJwt;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sincronizacion de usuarios de Auth0 (POST /api/v1/users/me/sync) y resolucion del usuario local por sub. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestJwt.LookupConfiguration.class)
class UserSyncApiIntegrationTest {
    private static final String SYNC = "/api/v1/users/me/sync";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void syncRequiresToken() throws Exception {
        mvc.perform(post(SYNC)).andExpect(status().isUnauthorized());
    }

    @Test
    void malformedBearerTokenIsRejected() throws Exception {
        mvc.perform(post(SYNC).header(HttpHeaders.AUTHORIZATION, "Bearer no-es-un-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentSyncIsIdempotent() throws Exception {
        String subject = "auth0|" + UUID.randomUUID();
        String email = "Nuevo-" + UUID.randomUUID() + "@Example.com";
        RequestPostProcessor token = TestJwt.auth0Student(subject, email);

        String first = mvc.perform(post(SYNC).with(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewStudent").value(true))
                .andExpect(jsonPath("$.role").value("ESTUDIANTE"))
                .andExpect(jsonPath("$.email").value(email.toLowerCase()))
                .andExpect(jsonPath("$.name").value("Alumno Prueba"))
                .andExpect(jsonPath("$.studentId").isNumber())
                .andExpect(jsonPath("$.tutorId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.advisorId").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        int userId = JsonPath.read(first, "$.userId");
        int studentId = JsonPath.read(first, "$.studentId");

        mvc.perform(post(SYNC).with(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewStudent").value(false))
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.studentId").value(studentId))
                .andExpect(jsonPath("$.tutorId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.advisorId").value(org.hamcrest.Matchers.nullValue()));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM USUARIO WHERE auth0_sub = ?", Integer.class, subject))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ESTUDIANTE WHERE id_usuario = ?", Integer.class, userId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT contrasena_hash FROM USUARIO WHERE id_usuario = ?", String.class, userId))
                .isNull();
    }

    @Test
    void syncedUserIsResolvedFromSubjectOnProtectedEndpoints() throws Exception {
        String subject = "auth0|" + UUID.randomUUID();
        RequestPostProcessor token = TestJwt.auth0Student(subject, "perfil-" + UUID.randomUUID() + "@example.com");

        // Antes de sincronizar no hay usuario local: los endpoints que lo requieren responden 403.
        mvc.perform(get("/api/v1/users/1").with(token)).andExpect(status().isForbidden());

        int userId = JsonPath.read(mvc.perform(post(SYNC).with(token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.userId");

        mvc.perform(get("/api/v1/users/" + userId).with(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.role").value("ESTUDIANTE"));
        mvc.perform(get("/api/v1/users/" + (userId + 100000)).with(token))
                .andExpect(status().isForbidden());
    }

    @Test
    void preCreatedAdminIsLinkedWithoutStudentProfile() throws Exception {
        String subject = "auth0|" + UUID.randomUUID();
        String email = "admin-" + UUID.randomUUID() + "@example.com";

        String body = mvc.perform(post(SYNC).with(auth0User(subject, email, true, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewStudent").value(false))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.studentId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.tutorId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.advisorId").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        int userId = JsonPath.read(body, "$.userId");

        assertThat(jdbc.queryForObject("SELECT auth0_sub FROM USUARIO WHERE id_usuario = ?", String.class, userId))
                .isEqualTo(subject);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ESTUDIANTE WHERE id_usuario = ?", Integer.class, userId))
                .isZero();
    }

    @Test
    void syncReturnsExistingTutorAndAdvisorProfileIds() throws Exception {
        String tutorSubject = "auth0|" + UUID.randomUUID();
        int tutorId = insertStaffAccount(tutorSubject, "TUTOR", "tutor-" + UUID.randomUUID() + "@example.com");
        mvc.perform(post(SYNC).with(auth0User(tutorSubject, "ignored-tutor@example.com", true, "TUTOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewStudent").value(false))
                .andExpect(jsonPath("$.role").value("TUTOR"))
                .andExpect(jsonPath("$.studentId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.tutorId").value(tutorId))
                .andExpect(jsonPath("$.advisorId").value(org.hamcrest.Matchers.nullValue()));

        String advisorSubject = "auth0|" + UUID.randomUUID();
        int advisorId = insertStaffAccount(advisorSubject, "ASESOR_ACADEMICO",
                "asesor-" + UUID.randomUUID() + "@example.com");
        mvc.perform(post(SYNC).with(auth0User(advisorSubject, "ignored-advisor@example.com", true,
                        "ASESOR_ACADEMICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewStudent").value(false))
                .andExpect(jsonPath("$.role").value("ASESOR_ACADEMICO"))
                .andExpect(jsonPath("$.studentId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.tutorId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.advisorId").value(advisorId));
    }

    @Test
    void staffMustBeProvisionedByAdmin() throws Exception {
        mvc.perform(post(SYNC).with(auth0User("auth0|" + UUID.randomUUID(),
                        "tutor-" + UUID.randomUUID() + "@example.com", true, "TUTOR")))
                .andExpect(status().isForbidden());
        mvc.perform(post(SYNC).with(auth0User("auth0|" + UUID.randomUUID(),
                        "asesor-" + UUID.randomUUID() + "@example.com", true, "ASESOR_ACADEMICO")))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenWithoutRolesIsRejected() throws Exception {
        mvc.perform(post(SYNC).with(jwt().jwt(token -> token.subject("auth0|" + UUID.randomUUID()))
                        .authorities(List.of())))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenWithoutEmailGetsPlaceholderEmail() throws Exception {
        String subject = "google-oauth2|" + UUID.randomUUID();
        mvc.perform(post(SYNC).with(jwt().jwt(token -> token.subject(subject))
                        .authorities(new SimpleGrantedAuthority("ROLE_ESTUDIANTE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewStudent").value(true))
                .andExpect(jsonPath("$.email").value(subject.replace('|', '-') + "@sin-correo.invalid"));
    }

    @Test
    void previousAccountIsLinkedOnlyWithVerifiedEmail() throws Exception {
        String email = "previo-" + UUID.randomUUID() + "@example.com";
        int previousUserId = insertLegacyStudentUser(email);

        mvc.perform(post(SYNC).with(auth0User("auth0|" + UUID.randomUUID(), email, false, "ESTUDIANTE")))
                .andExpect(status().isConflict());

        String subject = "auth0|" + UUID.randomUUID();
        mvc.perform(post(SYNC).with(auth0User(subject, email, true, "ESTUDIANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewStudent").value(false))
                .andExpect(jsonPath("$.userId").value(previousUserId));
        assertThat(jdbc.queryForObject("SELECT auth0_sub FROM USUARIO WHERE id_usuario = ?", String.class,
                previousUserId)).isEqualTo(subject);

        // Una vez vinculada, otra identidad de Auth0 con el mismo correo no puede tomarla.
        mvc.perform(post(SYNC).with(auth0User("auth0|" + UUID.randomUUID(), email, true, "ESTUDIANTE")))
                .andExpect(status().isConflict());
    }

    @Test
    void corsPreflightAllowsConfiguredOriginOnly() throws Exception {
        mvc.perform(options(SYNC)
                        .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
        mvc.perform(options(SYNC)
                        .header(HttpHeaders.ORIGIN, "https://sitio-ajeno.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    private int insertLegacyStudentUser(String email) {
        Integer roleId = jdbc.queryForObject("SELECT id_rol FROM ROL WHERE nombre = 'ESTUDIANTE'", Integer.class);
        jdbc.update("INSERT INTO USUARIO (id_rol, nombre, correo, contrasena_hash, fecha_registro) "
                + "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)", roleId, "Cuenta previa", email, "hash-previo");
        Integer userId = jdbc.queryForObject("SELECT id_usuario FROM USUARIO WHERE correo = ?", Integer.class, email);
        jdbc.update("INSERT INTO ESTUDIANTE (id_usuario, programa_academico, estatus) VALUES (?, ?, ?)",
                userId, "Bachillerato", "ACTIVO");
        return userId;
    }

    private int insertStaffAccount(String subject, String role, String email) {
        Integer roleId = jdbc.queryForObject("SELECT id_rol FROM ROL WHERE nombre = ?", Integer.class, role);
        jdbc.update("INSERT INTO USUARIO (id_rol, auth0_sub, nombre, correo, contrasena_hash, fecha_registro) "
                + "VALUES (?, ?, ?, ?, NULL, CURRENT_TIMESTAMP)", roleId, subject, "Cuenta " + role, email);
        Integer userId = jdbc.queryForObject("SELECT id_usuario FROM USUARIO WHERE auth0_sub = ?", Integer.class,
                subject);
        if ("TUTOR".equals(role)) {
            jdbc.update("INSERT INTO TUTOR (id_usuario, especialidad) VALUES (?, ?)", userId, "Matematicas");
            return jdbc.queryForObject("SELECT id_tutor FROM TUTOR WHERE id_usuario = ?", Integer.class, userId);
        }
        jdbc.update("INSERT INTO ASESOR_ACADEMICO (id_usuario, region_asignada) VALUES (?, ?)", userId, "Norte");
        return jdbc.queryForObject("SELECT id_asesor FROM ASESOR_ACADEMICO WHERE id_usuario = ?", Integer.class,
                userId);
    }

    private static RequestPostProcessor auth0User(String subject, String email, boolean verified, String role) {
        return jwt().jwt(token -> token.subject(subject)
                        .claim("https://api.iatutoredu.com/email", email)
                        .claim("https://api.iatutoredu.com/email_verified", verified)
                        .claim(TestJwt.ROLES_CLAIM, List.of(role)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
