package com.creactiva.iatutoreduadmin.shared.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Cadena de seguridad de usuarios (Auth0, OAuth2 Resource Server, sin estado). Se evalua despues de la
 * cadena interna {@code /api/v1/internal/**} ({@code @Order(1)}, X-API-Key), que queda intacta y separada.
 * Unica excepcion publica: {@code POST} {@value #STRIPE_WEBHOOK_PATH}, que Stripe invoca sin JWT y cuya
 * autenticidad se verifica con la firma {@code Stripe-Signature} en el propio endpoint.
 */
@Configuration
@EnableMethodSecurity
public class UserApiSecurityConfiguration {
    public static final String STRIPE_WEBHOOK_PATH = "/api/v1/webhooks/stripe";
    private final String issuer;
    private final String audience;
    private final String claimsNamespace;
    private final List<String> allowedOrigins;

    public UserApiSecurityConfiguration(@Value("${app.security.auth0.issuer-uri}") String issuer,
                                        @Value("${app.security.auth0.audience}") String audience,
                                        @Value("${app.security.auth0.claims-namespace}") String claimsNamespace,
                                        @Value("${app.security.cors.allowed-origins}") String allowedOrigins) {
        this.issuer = issuer;
        this.audience = audience;
        this.claimsNamespace = claimsNamespace;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(origin -> !origin.isEmpty()).toList();
    }

    /** Llaves publicas RS256 del tenant (JWKS); se descargan al validar el primer token, no al arrancar. */
    @Bean
    JwtDecoder jwtDecoder() {
        String base = issuer.endsWith("/") ? issuer : issuer + "/";
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(base + ".well-known/jwks.json")
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(Auth0JwtSupport.validator(issuer, audience));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        return Auth0JwtSupport.authenticationConverter(Auth0Claims.roles(claimsNamespace));
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(allowedOrigins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setAllowCredentials(false);
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    @Bean
    @Order(2)
    SecurityFilterChain userApiSecurityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder,
                                                   JwtAuthenticationConverter jwtAuthenticationConverter,
                                                   AuthenticatedUserLookup userLookup) throws Exception {
        return http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST, STRIPE_WEBHOOK_PATH).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .addFilterAfter(new AuthenticatedUserFilter(userLookup), BearerTokenAuthenticationFilter.class)
                .build();
    }
}
