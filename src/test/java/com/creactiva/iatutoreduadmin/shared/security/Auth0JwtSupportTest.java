package com.creactiva.iatutoreduadmin.shared.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Auth0JwtSupportTest {
    private static final String ISSUER = "https://tenant.auth0.invalid/";
    private static final String AUDIENCE = "https://api.iatutoredu.com";
    private static final String ROLES = "https://api.iatutoredu.com/roles";

    private final OAuth2TokenValidator<Jwt> validator = Auth0JwtSupport.validator(ISSUER, AUDIENCE);

    @Test
    void acceptsTokenWithExpectedIssuerAndAudience() {
        Jwt jwt = token(builder -> builder.issuer(ISSUER).audience(List.of(AUDIENCE, ISSUER + "userinfo")));
        assertThat(validator.validate(jwt).hasErrors()).isFalse();
    }

    @Test
    void rejectsWrongAudience() {
        Jwt jwt = token(builder -> builder.issuer(ISSUER).audience(List.of("https://otra-api.example")));
        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void rejectsMissingAudience() {
        Jwt jwt = token(builder -> builder.issuer(ISSUER));
        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void rejectsWrongIssuer() {
        Jwt jwt = token(builder -> builder.issuer("https://otro-tenant.auth0.invalid/").audience(List.of(AUDIENCE)));
        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void rejectsExpiredToken() {
        Jwt jwt = token(builder -> builder.issuer(ISSUER).audience(List.of(AUDIENCE))
                .issuedAt(Instant.now().minusSeconds(7200)).expiresAt(Instant.now().minusSeconds(3600)));
        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void requiresIssuerAndAudienceConfiguration() {
        assertThatThrownBy(() -> Auth0JwtSupport.validator(" ", AUDIENCE)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> Auth0JwtSupport.validator(ISSUER, "")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void mapsRolesClaimToPrefixedAuthorities() {
        JwtAuthenticationConverter converter = Auth0JwtSupport.authenticationConverter(ROLES);
        Jwt jwt = token(builder -> builder.subject("auth0|abc")
                .claim(ROLES, List.of("ESTUDIANTE", "tutor", "ASESOR_ACADEMICO", "ADMIN", "ADMIN", " ")));

        var authentication = converter.convert(jwt);

        assertThat(authentication.getName()).isEqualTo("auth0|abc");
        assertThat(roleAuthorities(authentication.getAuthorities()))
                .containsExactlyInAnyOrder("ROLE_ESTUDIANTE", "ROLE_TUTOR", "ROLE_ASESOR_ACADEMICO", "ROLE_ADMIN");
    }

    @Test
    void tokenWithoutRolesClaimHasNoAuthorities() {
        JwtAuthenticationConverter converter = Auth0JwtSupport.authenticationConverter(ROLES);
        Jwt jwt = token(builder -> builder.subject("auth0|abc").claim("scope", "read:all"));
        assertThat(roleAuthorities(converter.convert(jwt).getAuthorities())).isEmpty();
    }

    /** Spring Security 7 agrega authorities de factor (FACTOR_BEARER); aqui solo interesan los roles. */
    private static List<String> roleAuthorities(java.util.Collection<? extends GrantedAuthority> authorities) {
        return authorities.stream().map(GrantedAuthority::getAuthority).filter(a -> a.startsWith("ROLE_")).toList();
    }

    private static Jwt token(Consumer<Jwt.Builder> customizer) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("auth0|abc")
                .issuedAt(Instant.now().minusSeconds(10))
                .expiresAt(Instant.now().plusSeconds(600));
        customizer.accept(builder);
        return builder.build();
    }
}
