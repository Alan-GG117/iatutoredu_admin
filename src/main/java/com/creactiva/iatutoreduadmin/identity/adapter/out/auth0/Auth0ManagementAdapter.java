package com.creactiva.iatutoreduadmin.identity.adapter.out.auth0;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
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
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Adaptador de la Auth0 Management API con credenciales Machine-to-Machine (client credentials).
 * Scopes requeridos en la aplicacion M2M: {@code create:users}, {@code read:roles},
 * {@code create:role_members} (asignar roles) y {@code create:user_tickets}.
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

    private final RestClient http;
    private final String baseUrl;
    private final String clientId;
    private final String clientSecret;
    private final String connection;
    private final long passwordTicketTtlSeconds;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<StaffRole, String> roleIds = new ConcurrentHashMap<>();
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
            assignRole(token, userId, roleId(token, role));
            return new ProvisionedIdentity(userId, passwordTicket(token, userId));
        } catch (RuntimeException failure) {
            log.error("La cuenta {} se creo en Auth0 pero fallo la asignacion de rol o el ticket de contrasena; "
                    + "requiere revision manual en el panel de Auth0.", userId);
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

    private String roleId(String token, StaffRole role) {
        String cached = roleIds.get(role);
        if (cached != null) return cached;
        List<Map<String, Object>> found = call("consultar el rol " + role.name(), () -> http.get()
                .uri(baseUrl + "/api/v2/roles?name_filter={name}", role.name())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(JSON_ARRAY));
        String id = found == null ? null : found.stream()
                .filter(candidate -> role.name().equals(candidate.get("name")))
                .map(candidate -> Objects.toString(candidate.get("id"), null))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        if (id == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "El rol " + role.name() + " no existe en Auth0.");
        }
        roleIds.put(role, id);
        return id;
    }

    private void assignRole(String token, String userId, String roleId) {
        call("asignar el rol", () -> http.post()
                .uri(baseUrl + "/api/v2/users/{id}/roles", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("roles", List.of(roleId)))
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
