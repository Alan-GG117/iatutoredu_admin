package com.creactiva.iatutoreduadmin.identity.adapter.out.auth0;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Adaptador de la Auth0 Management API con credenciales Machine-to-Machine (client credentials).
 * Scopes requeridos en la aplicacion M2M: {@code create:users}, {@code read:users}, {@code update:users},
 * {@code read:roles}, {@code create:role_members} y {@code delete:role_members} (asignar y quitar roles), y
 * {@code create:user_tickets}.
 * <p>
 * Nunca registra secretos, tokens ni contrasenas. La contrasena inicial es aleatoria y se descarta: el
 * usuario define la suya con el ticket de cambio de contrasena.
 */
@Component
public class Auth0ManagementAdapter implements IdentityProviderPort {
    private static final Logger log = LoggerFactory.getLogger(Auth0ManagementAdapter.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    private static final long TOKEN_EXPIRY_MARGIN_SECONDS = 60;
    private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<List<Map<String, Object>>> JSON_ARRAY = new ParameterizedTypeReference<>() { };

    /** Roles que administra este sistema; cualquier otro rol del tenant no se toca. */
    private static final Set<String> MANAGED_ROLES = Arrays.stream(UserRole.values())
            .map(Enum::name).collect(Collectors.toUnmodifiableSet());

    private final RestClient http;
    private final String baseUrl;
    private final String clientId;
    private final String clientSecret;
    private final String connection;
    private final long passwordTicketTtlSeconds;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, String> roleIds = new ConcurrentHashMap<>();
    private String cachedToken;
    private Instant cachedTokenExpiresAt = Instant.EPOCH;

    @Autowired
    public Auth0ManagementAdapter(@Value("${app.auth0.management.domain}") String domain,
                                  @Value("${app.auth0.management.client-id:}") String clientId,
                                  @Value("${app.auth0.management.client-secret:}") String clientSecret,
                                  @Value("${app.auth0.management.connection}") String connection,
                                  @Value("${app.auth0.management.password-ticket-ttl-seconds}") long ttlSeconds) {
        this(RestClient.builder().requestFactory(requestFactory()), domain, clientId, clientSecret, connection,
                ttlSeconds, Clock.systemUTC());
    }

    Auth0ManagementAdapter(RestClient.Builder builder, String domain, String clientId, String clientSecret,
                           String connection, long passwordTicketTtlSeconds, Clock clock) {
        if (domain == null || domain.isBlank()) {
            throw new IllegalStateException("AUTH0_MGMT_DOMAIN debe estar configurado.");
        }
        if (passwordTicketTtlSeconds <= 0) {
            throw new IllegalStateException("AUTH0_PASSWORD_TICKET_TTL_SECONDS debe ser mayor que cero.");
        }
        this.http = builder.build();
        this.baseUrl = "https://" + domain.trim().replaceFirst("^https?://", "").replaceAll("/+$", "");
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.connection = connection;
        this.passwordTicketTtlSeconds = passwordTicketTtlSeconds;
        this.clock = clock;
    }

    @Override
    public ProvisionedIdentity provisionUser(String email, String name, StaffRole role) {
        requireCredentials();
        String token = accessToken();
        String userId = createUser(token, email, name);
        try {
            assignRoles(token, userId, List.of(roleId(token, role.name())));
            return new ProvisionedIdentity(userId, passwordTicket(token, userId));
        } catch (RuntimeException failure) {
            log.error("La cuenta {} se creo en Auth0 pero fallo la asignacion de rol o el ticket de contrasena; "
                    + "requiere revision manual en el panel de Auth0.", userId);
            throw failure;
        }
    }

    @Override
    public void updateProfile(String subject, String name, String email) {
        Map<String, Object> changes = new HashMap<>();
        if (name != null) changes.put("name", name);
        if (email != null) changes.put("email", email);
        if (changes.isEmpty()) return;
        requireCredentials();
        String token = accessToken();
        try {
            patchUser(token, subject, changes);
        } catch (RestClientResponseException error) {
            int status = error.getStatusCode().value();
            // Auth0 rechaza asi un correo ya usado o atributos que gestiona un proveedor social (ej. Google).
            if (status == HttpStatus.BAD_REQUEST.value() || status == HttpStatus.CONFLICT.value()) {
                log.warn("Auth0 Management API respondio HTTP {} al actualizar el usuario.", status);
                throw new ApiException(HttpStatus.CONFLICT, "Auth0 no permitio actualizar el usuario: "
                        + "el correo ya esta en uso o la cuenta pertenece a un proveedor externo.");
            }
            throw upstreamError("actualizar el usuario", error);
        } catch (ResourceAccessException error) {
            throw unreachable("actualizar el usuario");
        }
    }

    @Override
    public void setBlocked(String subject, boolean blocked) {
        requireCredentials();
        String token = accessToken();
        call(blocked ? "bloquear el usuario" : "desbloquear el usuario", () -> {
            patchUser(token, subject, Map.of("blocked", blocked));
            return null;
        });
    }

    @Override
    public String createPasswordTicket(String subject) {
        requireCredentials();
        return passwordTicket(accessToken(), subject);
    }

    /**
     * Quita los demas roles del sistema y asigna el nuevo. El id del rol nuevo se resuelve antes de quitar nada,
     * y si la asignacion falla se intenta restituir los roles anteriores para no dejar la cuenta sin rol.
     */
    @Override
    public void replaceRole(String subject, UserRole role) {
        requireCredentials();
        String token = accessToken();
        String newRoleId = roleId(token, role.name());
        List<String> assigned = managedRoleIds(token, subject);
        List<String> previous = assigned.stream().filter(id -> !id.equals(newRoleId)).toList();
        if (!previous.isEmpty()) {
            removeRoles(token, subject, previous);
        }
        if (assigned.contains(newRoleId)) return;
        try {
            assignRoles(token, subject, List.of(newRoleId));
        } catch (RuntimeException failure) {
            restoreRoles(token, subject, previous);
            throw failure;
        }
    }

    synchronized String accessToken() {
        Instant now = clock.instant();
        if (cachedToken != null && now.isBefore(cachedTokenExpiresAt.minusSeconds(TOKEN_EXPIRY_MARGIN_SECONDS))) {
            return cachedToken;
        }
        Map<String, Object> response = call("obtener el token de la Management API", () -> http.post()
                .uri(baseUrl + "/oauth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("grant_type", "client_credentials",
                        "client_id", clientId,
                        "client_secret", clientSecret,
                        "audience", baseUrl + "/api/v2/"))
                .retrieve()
                .body(JSON_OBJECT));
        cachedToken = requiredText(response, "access_token");
        Object expiresIn = response.get("expires_in");
        cachedTokenExpiresAt = now.plusSeconds(expiresIn instanceof Number seconds ? seconds.longValue() : 0);
        return cachedToken;
    }

    private String createUser(String token, String email, String name) {
        Map<String, Object> body = Map.of(
                "connection", connection,
                "email", email,
                "name", name,
                "password", randomPassword(),
                "email_verified", false,
                "verify_email", false);
        try {
            Map<String, Object> created = http.post()
                    .uri(baseUrl + "/api/v2/users")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JSON_OBJECT);
            return requiredText(created, "user_id");
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                throw new ApiException(HttpStatus.CONFLICT, "Ya existe una cuenta con ese correo en Auth0.");
            }
            throw upstreamError("crear el usuario", error);
        } catch (ResourceAccessException error) {
            throw unreachable("crear el usuario");
        }
    }

    private String roleId(String token, String role) {
        String cached = roleIds.get(role);
        if (cached != null) return cached;
        List<Map<String, Object>> found = call("consultar el rol " + role, () -> http.get()
                .uri(baseUrl + "/api/v2/roles?name_filter={name}", role)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(JSON_ARRAY));
        String id = found == null ? null : found.stream()
                .filter(candidate -> role.equals(candidate.get("name")))
                .map(candidate -> Objects.toString(candidate.get("id"), null))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        if (id == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "El rol " + role + " no existe en Auth0.");
        }
        roleIds.put(role, id);
        return id;
    }

    private void patchUser(String token, String userId, Map<String, Object> changes) {
        http.patch()
                .uri(baseUrl + "/api/v2/users/{id}", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(changes)
                .retrieve()
                .toBodilessEntity();
    }

    private List<String> managedRoleIds(String token, String userId) {
        List<Map<String, Object>> roles = call("consultar los roles del usuario", () -> http.get()
                .uri(baseUrl + "/api/v2/users/{id}/roles", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(JSON_ARRAY));
        if (roles == null) return List.of();
        // Misma normalizacion que Auth0JwtSupport: un rol "admin" del tenant tambien otorga ROLE_ADMIN.
        return roles.stream()
                .filter(role -> MANAGED_ROLES.contains(
                        Objects.toString(role.get("name"), "").trim().toUpperCase(Locale.ROOT)))
                .map(role -> Objects.toString(role.get("id"), null))
                .filter(Objects::nonNull)
                .toList();
    }

    private void removeRoles(String token, String userId, List<String> roleIds) {
        call("quitar el rol anterior", () -> http.method(HttpMethod.DELETE)
                .uri(baseUrl + "/api/v2/users/{id}/roles", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("roles", roleIds))
                .retrieve()
                .toBodilessEntity());
    }

    private void restoreRoles(String token, String userId, List<String> previous) {
        if (previous.isEmpty()) return;
        try {
            assignRoles(token, userId, previous);
        } catch (RuntimeException restoreFailure) {
            log.error("La cuenta {} quedo sin rol en Auth0 tras fallar un cambio de rol; requiere revision manual.",
                    userId);
        }
    }

    private void assignRoles(String token, String userId, List<String> roleIds) {
        call("asignar el rol", () -> http.post()
                .uri(baseUrl + "/api/v2/users/{id}/roles", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("roles", roleIds))
                .retrieve()
                .toBodilessEntity());
    }

    private String passwordTicket(String token, String userId) {
        Map<String, Object> ticket = call("generar el ticket de contrasena", () -> http.post()
                .uri(baseUrl + "/api/v2/tickets/password-change")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("user_id", userId,
                        "ttl_sec", passwordTicketTtlSeconds,
                        "mark_email_as_verified", true))
                .retrieve()
                .body(JSON_OBJECT));
        return requiredText(ticket, "ticket");
    }

    private void requireCredentials() {
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "La Management API de Auth0 no esta configurada (AUTH0_MGMT_CLIENT_ID / AUTH0_MGMT_CLIENT_SECRET).");
        }
    }

    private <T> T call(String operation, Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException error) {
            throw upstreamError(operation, error);
        } catch (ResourceAccessException error) {
            throw unreachable(operation);
        }
    }

    private static ApiException upstreamError(String operation, RestClientResponseException error) {
        log.warn("Auth0 Management API respondio HTTP {} al {}.", error.getStatusCode().value(), operation);
        HttpStatus status = error.getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value()
                ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
        return new ApiException(status, "Auth0 rechazo la operacion al " + operation + ".");
    }

    private static ApiException unreachable(String operation) {
        log.warn("No se pudo contactar a Auth0 al {}.", operation);
        return new ApiException(HttpStatus.BAD_GATEWAY, "No se pudo contactar a Auth0 al " + operation + ".");
    }

    private static String requiredText(Map<String, Object> body, String field) {
        Object value = body == null ? null : body.get(field);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Respuesta inesperada de Auth0 (falta " + field + ").");
        }
        return text;
    }

    /** Contrasena inicial desechable que cumple politicas de complejidad; nunca se devuelve ni se guarda. */
    private String randomPassword() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) + "aA1!";
    }

    private static JdkClientHttpRequestFactory requestFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }
}
