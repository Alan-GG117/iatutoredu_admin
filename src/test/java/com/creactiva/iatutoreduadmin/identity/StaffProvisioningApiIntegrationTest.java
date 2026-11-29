package com.creactiva.iatutoreduadmin.identity;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort;
import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort.ProvisionedIdentity;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.support.TestJwt;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Alta de tutores y asesores por ADMIN, con la Auth0 Management API sustituida por un mock (sin red). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestJwt.LookupConfiguration.class)
class StaffProvisioningApiIntegrationTest {
    private static final String TUTORS = "/api/v1/users/tutors";
    private static final String ADVISORS = "/api/v1/users/advisors";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean IdentityProviderPort identityProvider;

    @Test
    void staffEndpointsRequireToken() throws Exception {
        mvc.perform(json(post(TUTORS), body(uniqueEmail()))).andExpect(status().isUnauthorized());
        mvc.perform(json(post(ADVISORS), body(uniqueEmail()))).andExpect(status().isUnauthorized());
        verify(identityProvider, never()).provisionUser(anyString(), anyString(), any());
    }

    @Test
    void onlyAdminCanProvisionStaff() throws Exception {
        for (String role : new String[]{"ESTUDIANTE", "TUTOR", "ASESOR_ACADEMICO"}) {
            mvc.perform(json(post(TUTORS), body(uniqueEmail())).with(TestJwt.user(1, role)))
                    .andExpect(status().isForbidden());
            mvc.perform(json(post(ADVISORS), body(uniqueEmail())).with(TestJwt.user(1, role)))
                    .andExpect(status().isForbidden());
        }
        verify(identityProvider, never()).provisionUser(anyString(), anyString(), any());
    }

    @Test
    void adminProvisionsTutorInAuth0AndMySql() throws Exception {
        String email = uniqueEmail();
        String subject = "auth0|" + UUID.randomUUID();
        when(identityProvider.provisionUser(email, "Tutora Prueba", StaffRole.TUTOR))
                .thenReturn(new ProvisionedIdentity(subject, "https://tenant.auth0.invalid/lo/reset?ticket=t1"));

        String response = mvc.perform(json(post(TUTORS), body(email.toUpperCase())).with(admin()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Tutora Prueba"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("TUTOR"))
                .andExpect(jsonPath("$.passwordSetupUrl").value("https://tenant.auth0.invalid/lo/reset?ticket=t1"))
                .andReturn().getResponse().getContentAsString();
        int userId = JsonPath.read(response, "$.userId");
        int tutorId = JsonPath.read(response, "$.profileId");

        Map<String, Object> user = jdbc.queryForMap("""
                SELECT u.auth0_sub AS sub, u.contrasena_hash AS hash, r.nombre AS rol
                FROM USUARIO u JOIN ROL r ON r.id_rol = u.id_rol WHERE u.id_usuario = ?""", userId);
        assertThat(user.get("SUB")).isEqualTo(subject);
        assertThat(user.get("HASH")).isNull();
        assertThat(user.get("ROL")).isEqualTo("TUTOR");
        assertThat(jdbc.queryForObject("SELECT id_usuario FROM TUTOR WHERE id_tutor = ?", Integer.class, tutorId))
                .isEqualTo(userId);

        // El tutor creado se autentica despues con su sub de Auth0 y se resuelve a su usuario local.
        mvc.perform(get("/api/v1/users/" + userId).with(jwt().jwt(token -> token.subject(subject))
                        .authorities(new SimpleGrantedAuthority("ROLE_TUTOR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TUTOR"));
    }

    @Test
    void adminProvisionsAcademicAdvisor() throws Exception {
        String email = uniqueEmail();
        String subject = "auth0|" + UUID.randomUUID();
        when(identityProvider.provisionUser(email, "Tutora Prueba", StaffRole.ASESOR_ACADEMICO))
                .thenReturn(new ProvisionedIdentity(subject, "https://tenant.auth0.invalid/lo/reset?ticket=t2"));

        String response = mvc.perform(json(post(ADVISORS), body(email)).with(admin()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ASESOR_ACADEMICO"))
                .andReturn().getResponse().getContentAsString();
        int userId = JsonPath.read(response, "$.userId");
        int advisorId = JsonPath.read(response, "$.profileId");

        assertThat(jdbc.queryForObject("SELECT id_usuario FROM ASESOR_ACADEMICO WHERE id_asesor = ?", Integer.class,
                advisorId)).isEqualTo(userId);
        assertThat(jdbc.queryForObject("SELECT auth0_sub FROM USUARIO WHERE id_usuario = ?", String.class, userId))
                .isEqualTo(subject);
    }

    @Test
    void invalidRequestsAreRejectedBeforeCallingAuth0() throws Exception {
        mvc.perform(json(post(TUTORS), "{\"name\":\"Sin correo\"}").with(admin()))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post(ADVISORS), "{\"name\":\"\",\"email\":\"no-es-correo\"}").with(admin()))
                .andExpect(status().isBadRequest());
        verify(identityProvider, never()).provisionUser(anyString(), anyString(), any());
    }

    @Test
    void existingEmailIsRejectedLocallyAndInAuth0() throws Exception {
        String email = uniqueEmail();
        when(identityProvider.provisionUser(eq(email), anyString(), eq(StaffRole.TUTOR)))
                .thenReturn(new ProvisionedIdentity("auth0|" + UUID.randomUUID(), "https://ticket.invalid"));
        mvc.perform(json(post(TUTORS), body(email)).with(admin())).andExpect(status().isCreated());

        // Ya existe localmente: no se llega a Auth0.
        mvc.perform(json(post(ADVISORS), body(email)).with(admin())).andExpect(status().isConflict());
        verify(identityProvider, never()).provisionUser(eq(email), anyString(), eq(StaffRole.ASESOR_ACADEMICO));

        // Existe solo en Auth0: el adaptador responde 409 y no se persiste nada.
        String auth0Only = uniqueEmail();
        when(identityProvider.provisionUser(eq(auth0Only), anyString(), any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "Ya existe una cuenta con ese correo en Auth0."));
        mvc.perform(json(post(TUTORS), body(auth0Only)).with(admin())).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM USUARIO WHERE correo = ?", Integer.class, auth0Only))
                .isZero();
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return TestJwt.user(9001, "ADMIN");
    }

    private static String uniqueEmail() {
        return "personal-" + UUID.randomUUID() + "@example.com";
    }

    private static String body(String email) {
        return "{\"name\":\"  Tutora Prueba \",\"email\":\"%s\"}".formatted(email);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
