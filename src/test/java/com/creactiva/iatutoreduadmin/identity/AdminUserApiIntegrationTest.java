package com.creactiva.iatutoreduadmin.identity;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort;
import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort.ProvisionedIdentity;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import com.creactiva.iatutoreduadmin.support.TestJwt;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Gestion de usuarios por ADMIN con H2 y la Auth0 Management API sustituida por un mock (sin red). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestJwt.LookupConfiguration.class)
class AdminUserApiIntegrationTest {
    private static final String USERS = "/api/v1/admin/users";
    private static final int ADMIN_ID = 900_001;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean IdentityProviderPort identityProvider;

    @Test
    void everyEndpointRequiresAdmin() throws Exception {
        List<MockHttpServletRequestBuilder> anonymous = requests();
        for (MockHttpServletRequestBuilder request : anonymous) {
            mvc.perform(request).andExpect(status().isUnauthorized());
        }
        for (String role : List.of("ESTUDIANTE", "TUTOR", "ASESOR_ACADEMICO")) {
            for (MockHttpServletRequestBuilder request : requests()) {
                mvc.perform(request.with(TestJwt.user(1, role))).andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(identityProvider);
    }

    @Test
    void listsUsersWithPaginationAndFilters() throws Exception {
        String tag = "lista" + UUID.randomUUID().toString().substring(0, 8);
        int first = insertUser("Ana " + tag, "TUTOR", true);
        int second = insertUser("Beto " + tag, "TUTOR", false);
        int third = insertUser("Carla " + tag, "ADMIN", true);

        mvc.perform(get(USERS).param("q", tag.toUpperCase()).param("size", "2").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].userId").value(first))
                .andExpect(jsonPath("$.content[0].name").value("Ana " + tag))
                .andExpect(jsonPath("$.content[0].role").value("TUTOR"))
                .andExpect(jsonPath("$.content[0].active").value(true))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get(USERS).param("q", tag).param("size", "2").param("page", "1").with(admin()))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(third));
        mvc.perform(get(USERS).param("q", tag).param("role", "TUTOR").param("active", "false").with(admin()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(second));
        // Busqueda por correo, y comodines de LIKE tratados como texto literal.
        mvc.perform(get(USERS).param("q", emailOf(second)).with(admin()))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(USERS).param("q", "%" + tag).with(admin()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(USERS).param("role", "").param("active", "").param("q", "").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void invalidParametersReturnBadRequest() throws Exception {
        for (String query : List.of("role=JEFE", "active=quizas", "page=-1", "page=x", "size=0", "size=101")) {
            mvc.perform(get(USERS + "?" + query).with(admin())).andExpect(status().isBadRequest());
        }
        mvc.perform(get(USERS + "/abc").with(admin())).andExpect(status().isBadRequest());
    }

    @Test
    void returnsDetailOrNotFound() throws Exception {
        int id = insertUser("Detalle", "ADMIN", true);
        mvc.perform(get(USERS + "/" + id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(id))
                .andExpect(jsonPath("$.email").value(emailOf(id)))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.studentId").value(nullValue()))
                .andExpect(jsonPath("$.tutorId").value(nullValue()))
                .andExpect(jsonPath("$.advisorId").value(nullValue()));
        mvc.perform(get(USERS + "/99999999").with(admin())).andExpect(status().isNotFound());
    }

    @Test
    void createsAdminTutorAndAdvisor() throws Exception {
        for (StaffRole role : StaffRole.values()) {
            String email = uniqueEmail();
            String subject = "auth0|" + UUID.randomUUID();
            when(identityProvider.provisionUser(email, "Persona Nueva", role))
                    .thenReturn(new ProvisionedIdentity(subject, "https://ticket.invalid/alta"));

            String body = mvc.perform(json(post(USERS), """
                            {"name":"Persona Nueva","email":"%s","role":"%s"}""".formatted(email, role)).with(admin()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.user.email").value(email))
                    .andExpect(jsonPath("$.user.role").value(role.name()))
                    .andExpect(jsonPath("$.user.active").value(true))
                    .andExpect(jsonPath("$.passwordSetupUrl").value("https://ticket.invalid/alta"))
                    .andReturn().getResponse().getContentAsString();
            int id = JsonPath.read(body, "$.user.userId");

            assertThat(jdbc.queryForObject("SELECT auth0_sub FROM USUARIO WHERE id_usuario = ?", String.class, id))
                    .isEqualTo(subject);
            assertThat(profiles("TUTOR", id)).isEqualTo(role == StaffRole.TUTOR ? 1 : 0);
            assertThat(profiles("ASESOR_ACADEMICO", id)).isEqualTo(role == StaffRole.ASESOR_ACADEMICO ? 1 : 0);
        }
    }

    @Test
    void rejectsInvalidBodiesWithoutCallingAuth0() throws Exception {
        int id = insertUser("Validaciones", "TUTOR", true);
        String create = "{\"name\":\"A\",\"email\":\"a@example.com\",\"role\":%s}";
        for (String role : List.of("\"ESTUDIANTE\"", "\"JEFE\"", "null")) {
            mvc.perform(json(post(USERS), create.formatted(role)).with(admin())).andExpect(status().isBadRequest());
        }
        for (String body : List.of("{}", "{\"name\":\"  \"}", "{\"email\":\"\"}", "{\"email\":\"no-es-correo\"}")) {
            mvc.perform(json(patch(USERS + "/" + id), body).with(admin())).andExpect(status().isBadRequest());
        }
        mvc.perform(json(patch(USERS + "/" + id + "/status"), "{}").with(admin())).andExpect(status().isBadRequest());
        mvc.perform(json(patch(USERS + "/" + id + "/role"), "{\"role\":\"JEFE\"}").with(admin()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(identityProvider);
    }

    @Test
    void updatesNameAndEmail() throws Exception {
        int id = insertUser("Nombre Viejo", "TUTOR", true);
        String email = uniqueEmail();
        mvc.perform(json(patch(USERS + "/" + id), "{\"name\":\" Nombre Nuevo \",\"email\":\"%s\"}"
                        .formatted(email.toUpperCase())).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nombre Nuevo"))
                .andExpect(jsonPath("$.email").value(email));
        verify(identityProvider).updateProfile(subjectOf(id), "Nombre Nuevo", email);
        assertThat(emailOf(id)).isEqualTo(email);

        String taken = emailOf(insertUser("Otro", "TUTOR", true));
        mvc.perform(json(patch(USERS + "/" + id), "{\"email\":\"" + taken + "\"}").with(admin()))
                .andExpect(status().isConflict());
        assertThat(emailOf(id)).isEqualTo(email);
    }

    @Test
    void blocksAndUnblocks() throws Exception {
        int id = insertUser("Bloqueable", "TUTOR", true);
        for (boolean active : new boolean[]{false, true}) {
            mvc.perform(json(patch(USERS + "/" + id + "/status"), "{\"active\":" + active + "}").with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(active));
            verify(identityProvider).setBlocked(subjectOf(id), !active);
            assertThat(jdbc.queryForObject("SELECT activo FROM USUARIO WHERE id_usuario = ?", Boolean.class, id))
                    .isEqualTo(active);
        }
    }

    @Test
    void roleChangeCreatesMissingProfileAndKeepsPreviousOnes() throws Exception {
        int id = TestJwt.syncStudent(mvc, uniqueEmail());
        int studentId = jdbc.queryForObject("SELECT id_estudiante FROM ESTUDIANTE WHERE id_usuario = ?",
                Integer.class, id);

        for (UserRole role : List.of(UserRole.TUTOR, UserRole.ASESOR_ACADEMICO, UserRole.ADMIN,
                UserRole.ESTUDIANTE, UserRole.TUTOR)) {
            mvc.perform(json(patch(USERS + "/" + id + "/role"), "{\"role\":\"" + role + "\"}").with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value(role.name()))
                    .andExpect(jsonPath("$.studentId").value(studentId))
                    .andExpect(jsonPath("$.tutorId").isNumber());
        }
        verify(identityProvider).replaceRole(subjectOf(id), UserRole.ADMIN);
        for (String table : List.of("ESTUDIANTE", "TUTOR", "ASESOR_ACADEMICO")) {
            assertThat(profiles(table, id)).isEqualTo(1);
        }

        int staff = insertUser("Sin perfil de estudiante", "ADMIN", true);
        mvc.perform(json(patch(USERS + "/" + staff + "/role"), "{\"role\":\"ESTUDIANTE\"}").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").isNumber());
    }

    @Test
    void adminCannotBlockOrDemoteSelf() throws Exception {
        int self = insertUser("Yo", "ADMIN", true);
        RequestPostProcessor me = TestJwt.user(self, "ADMIN");
        mvc.perform(json(patch(USERS + "/" + self + "/status"), "{\"active\":false}").with(me))
                .andExpect(status().isConflict());
        mvc.perform(json(patch(USERS + "/" + self + "/role"), "{\"role\":\"TUTOR\"}").with(me))
                .andExpect(status().isConflict());
        verifyNoInteractions(identityProvider);
        mvc.perform(get(USERS + "/" + self).with(me))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void returnsPasswordResetLink() throws Exception {
        int id = insertUser("Olvidadizo", "TUTOR", true);
        when(identityProvider.createPasswordTicket(subjectOf(id))).thenReturn("https://ticket.invalid/reset");
        mvc.perform(post(USERS + "/" + id + "/password-reset").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordResetUrl").value("https://ticket.invalid/reset"));
    }

    @Test
    void physicalDeletionIsNotExposed() throws Exception {
        int id = insertUser("Permanente", "TUTOR", true);
        mvc.perform(delete(USERS + "/" + id).with(admin())).andExpect(status().isMethodNotAllowed());
    }

    private static List<MockHttpServletRequestBuilder> requests() {
        return List.of(get(USERS), get(USERS + "/1"),
                json(post(USERS), "{\"name\":\"A\",\"email\":\"a@example.com\",\"role\":\"ADMIN\"}"),
                json(patch(USERS + "/1"), "{\"name\":\"A\"}"),
                json(patch(USERS + "/1/status"), "{\"active\":false}"),
                json(patch(USERS + "/1/role"), "{\"role\":\"ADMIN\"}"),
                post(USERS + "/1/password-reset"));
    }

    /** Sin la columna activo cuando es verdadera, para comprobar tambien su valor por defecto. */
    private int insertUser(String name, String role, boolean active) {
        String email = uniqueEmail();
        jdbc.update("INSERT INTO USUARIO (id_rol, auth0_sub, nombre, correo, fecha_registro) "
                        + "SELECT id_rol, ?, ?, ?, CURRENT_TIMESTAMP FROM ROL WHERE nombre = ?",
                "auth0|" + UUID.randomUUID(), name, email, role);
        if (!active) jdbc.update("UPDATE USUARIO SET activo = FALSE WHERE correo = ?", email);
        return jdbc.queryForObject("SELECT id_usuario FROM USUARIO WHERE correo = ?", Integer.class, email);
    }

    private int profiles(String table, int userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE id_usuario = ?", Integer.class, userId);
    }

    private String subjectOf(int userId) {
        return jdbc.queryForObject("SELECT auth0_sub FROM USUARIO WHERE id_usuario = ?", String.class, userId);
    }

    private String emailOf(int userId) {
        return jdbc.queryForObject("SELECT correo FROM USUARIO WHERE id_usuario = ?", String.class, userId);
    }

    private static RequestPostProcessor admin() {
        return TestJwt.user(ADMIN_ID, "ADMIN");
    }

    private static String uniqueEmail() {
        return "gestion-" + UUID.randomUUID() + "@example.com";
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
