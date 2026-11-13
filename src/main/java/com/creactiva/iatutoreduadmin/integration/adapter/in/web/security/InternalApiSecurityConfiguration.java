package com.creactiva.iatutoreduadmin.integration.adapter.in.web.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Cadena de seguridad propia para {@code /api/v1/internal/**}: solo el agente IA con API key de servicio.
 * Tiene precedencia sobre la cadena JWT de usuarios, que sigue aplicando al resto de la API; un JWT de
 * usuario no da acceso a estos endpoints.
 */
@Configuration
public class InternalApiSecurityConfiguration {
    public static final String INTERNAL_PATHS = "/api/v1/internal/**";

    @Bean
    @Order(1)
    SecurityFilterChain internalApiSecurityFilterChain(HttpSecurity http,
                                                       @Value("${app.integration.api-key}") String apiKey)
            throws Exception {
        return http
                .securityMatcher(INTERNAL_PATHS)
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new ServiceApiKeyFilter(apiKey), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(authorize -> authorize.anyRequest().hasRole(ServiceApiKeyFilter.SERVICE_ROLE))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) ->
                                problem(response, HttpStatus.UNAUTHORIZED, "Se requiere una API key de servicio valida.",
                                        request.getRequestURI()))
                        .accessDeniedHandler((request, response, exception) ->
                                problem(response, HttpStatus.FORBIDDEN, "No tiene permiso para esta operacion.",
                                        request.getRequestURI())))
                .build();
    }

    private static void problem(HttpServletResponse response, HttpStatus status, String detail, String instance)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\",\"instance\":\"%s\"}"
                .formatted(status.getReasonPhrase(), status.value(), detail, instance.replace("\"", "")));
    }
}
