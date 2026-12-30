package com.creactiva.iatutoreduadmin.identity.adapter.out.auth0;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort.ProvisionedIdentity;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Adaptador de Auth0 Management API contra un servidor HTTP simulado (sin llamadas reales a internet). */
class Auth0ManagementAdapterTest {
    private static final String BASE = "https://tenant.auth0.invalid";
    private static final String USER_ID = "auth0|abc123";
    private static final String USER_URL = BASE + "/api/v2/users/auth0%7Cabc123";

    private MockRestServiceServer server;
    private Auth0ManagementAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        adapter = new Auth0ManagementAdapter(builder, "https://tenant.auth0.invalid/", "client-id", "client-secret",
                "Username-Password-Authentication", 3600, Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"),
                ZoneOffset.UTC));
    }

    @Test
    void provisionsUserWithRoleAndPasswordTicket() {
        expectToken();
        server.expect(requestTo(BASE + "/api/v2/users"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer mgmt-token"))
                .andExpect(jsonPath("$.connection").value("Username-Password-Authentication"))
                .andExpect(jsonPath("$.email").value("tutor@example.com"))
                .andExpect(jsonPath("$.name").value("Tutor"))
                .andExpect(jsonPath("$.password").isNotEmpty())
                .andRespond(withSuccess("{\"user_id\":\"" + USER_ID + "\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/api/v2/roles?name_filter=TUTOR"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"id\":\"rol_tutor\",\"name\":\"TUTOR\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/api/v2/users/auth0%7Cabc123/roles"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"roles\":[\"rol_tutor\"]}"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(BASE + "/api/v2/tickets/password-change"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.user_id").value(USER_ID))
                .andExpect(jsonPath("$.ttl_sec").value(3600))
                .andRespond(withSuccess("{\"ticket\":\"https://tenant.auth0.invalid/lo/reset?ticket=xyz\"}",
                        MediaType.APPLICATION_JSON));

        ProvisionedIdentity identity = adapter.provisionUser("tutor@example.com", "Tutor", StaffRole.TUTOR);

        assertThat(identity.subject()).isEqualTo(USER_ID);
        assertThat(identity.passwordSetupUrl()).isEqualTo("https://tenant.auth0.invalid/lo/reset?ticket=xyz");
        server.verify();
    }

    @Test
    void reusesManagementTokenUntilItExpires() {
        expectToken();
        assertThat(adapter.accessToken()).isEqualTo("mgmt-token");
        assertThat(adapter.accessToken()).isEqualTo("mgmt-token");
        server.verify();
    }

    @Test
    void existingAuth0UserMapsToConflict() {
        expectToken();
        server.expect(requestTo(BASE + "/api/v2/users"))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"statusCode\":409,\"message\":\"The user already exists.\"}"));

        assertThatThrownBy(() -> adapter.provisionUser("tutor@example.com", "Tutor", StaffRole.TUTOR))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void missingRoleInAuth0IsReportedAsBadGateway() {
        expectToken();
        server.expect(requestTo(BASE + "/api/v2/users"))
                .andRespond(withSuccess("{\"user_id\":\"" + USER_ID + "\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/api/v2/roles?name_filter=ASESOR_ACADEMICO"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> adapter.provisionUser("asesor@example.com", "Asesor", StaffRole.ASESOR_ACADEMICO))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void rejectedTokenRequestIsReportedAsBadGateway() {
        server.expect(requestTo(BASE + "/oauth/token")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> adapter.provisionUser("tutor@example.com", "Tutor", StaffRole.TUTOR))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void missingCredentialsFailWithoutCallingAuth0() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer unused = MockRestServiceServer.bindTo(builder).build();
        Auth0ManagementAdapter unconfigured = new Auth0ManagementAdapter(builder, "tenant.auth0.invalid", "", "",
                "Username-Password-Authentication", 3600, Clock.systemUTC());

        assertThatThrownBy(() -> unconfigured.provisionUser("tutor@example.com", "Tutor", StaffRole.TUTOR))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        unused.verify();
    }

    @Test
    void provisionsAdminWithAdminRole() {
        expectToken();
        server.expect(requestTo(BASE + "/api/v2/users")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"user_id\":\"" + USER_ID + "\"}", MediaType.APPLICATION_JSON));
        expectRoleLookup("ADMIN", "rol_admin");
        expectRoleChange(HttpMethod.POST, "rol_admin", HttpStatus.NO_CONTENT);
        expectTicket();

        assertThat(adapter.provisionUser("admin@example.com", "Admin", StaffRole.ADMIN).subject()).isEqualTo(USER_ID);
        server.verify();
    }

    @Test
    void updatesOnlyProvidedProfileFields() {
        expectToken();
        server.expect(requestTo(USER_URL)).andExpect(method(HttpMethod.PATCH))
                .andExpect(header("Authorization", "Bearer mgmt-token"))
                .andExpect(content().json("{\"email\":\"nuevo@example.com\"}", JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        adapter.updateProfile(USER_ID, null, "nuevo@example.com");
        server.verify();
    }

    @Test
    void rejectedProfileUpdateMapsToConflict() {
        expectToken();
        server.expect(requestTo(USER_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> adapter.updateProfile(USER_ID, "Nombre", "usado@example.com"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void blocksAndUnblocksUser() {
        expectToken();
        for (boolean blocked : new boolean[]{true, false}) {
            server.expect(requestTo(USER_URL)).andExpect(method(HttpMethod.PATCH))
                    .andExpect(content().json("{\"blocked\":" + blocked + "}", JsonCompareMode.STRICT))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        }

        adapter.setBlocked(USER_ID, true);
        adapter.setBlocked(USER_ID, false);
        server.verify();
    }

    @Test
    void createsPasswordTicketForExistingUser() {
        expectToken();
        expectTicket();

        assertThat(adapter.createPasswordTicket(USER_ID)).isEqualTo("https://tenant.auth0.invalid/lo/reset?ticket=xyz");
        server.verify();
    }

    @Test
    void replacesOnlyManagedRoles() {
        expectToken();
        expectRoleLookup("TUTOR", "rol_tutor");
        expectAssignedRoles("[{\"id\":\"rol_est\",\"name\":\"ESTUDIANTE\"},{\"id\":\"rol_x\",\"name\":\"OTRA_APP\"}]");
        expectRoleChange(HttpMethod.DELETE, "rol_est", HttpStatus.NO_CONTENT);
        expectRoleChange(HttpMethod.POST, "rol_tutor", HttpStatus.NO_CONTENT);

        adapter.replaceRole(USER_ID, UserRole.TUTOR);
        server.verify();
    }

    @Test
    void replacingWithAlreadyAssignedRoleChangesNothing() {
        expectToken();
        expectRoleLookup("TUTOR", "rol_tutor");
        expectAssignedRoles("[{\"id\":\"rol_tutor\",\"name\":\"TUTOR\"}]");

        adapter.replaceRole(USER_ID, UserRole.TUTOR);
        server.verify();
    }

    @Test
    void restoresPreviousRoleWhenAssignmentFails() {
        expectToken();
        expectRoleLookup("ADMIN", "rol_admin");
        expectAssignedRoles("[{\"id\":\"rol_tutor\",\"name\":\"TUTOR\"}]");
        expectRoleChange(HttpMethod.DELETE, "rol_tutor", HttpStatus.NO_CONTENT);
        expectRoleChange(HttpMethod.POST, "rol_admin", HttpStatus.INTERNAL_SERVER_ERROR);
        expectRoleChange(HttpMethod.POST, "rol_tutor", HttpStatus.NO_CONTENT);

        assertThatThrownBy(() -> adapter.replaceRole(USER_ID, UserRole.ADMIN))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
        server.verify();
    }

    private void expectRoleLookup(String name, String id) {
        server.expect(requestTo(BASE + "/api/v2/roles?name_filter=" + name)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"id\":\"%s\",\"name\":\"%s\"}]".formatted(id, name),
                        MediaType.APPLICATION_JSON));
    }

    private void expectAssignedRoles(String roles) {
        server.expect(requestTo(USER_URL + "/roles")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(roles, MediaType.APPLICATION_JSON));
    }

    private void expectRoleChange(HttpMethod method, String roleId, HttpStatus response) {
        server.expect(requestTo(USER_URL + "/roles")).andExpect(method(method))
                .andExpect(content().json("{\"roles\":[\"" + roleId + "\"]}", JsonCompareMode.STRICT))
                .andRespond(withStatus(response));
    }

    private void expectTicket() {
        server.expect(requestTo(BASE + "/api/v2/tickets/password-change")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.user_id").value(USER_ID))
                .andRespond(withSuccess("{\"ticket\":\"https://tenant.auth0.invalid/lo/reset?ticket=xyz\"}",
                        MediaType.APPLICATION_JSON));
    }

    private void expectToken() {
        server.expect(requestTo(BASE + "/oauth/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.grant_type").value("client_credentials"))
                .andExpect(jsonPath("$.client_id").value("client-id"))
                .andExpect(jsonPath("$.client_secret").value("client-secret"))
                .andExpect(jsonPath("$.audience").value(BASE + "/api/v2/"))
                .andRespond(withSuccess("{\"access_token\":\"mgmt-token\",\"expires_in\":86400}",
                        MediaType.APPLICATION_JSON));
    }
}
