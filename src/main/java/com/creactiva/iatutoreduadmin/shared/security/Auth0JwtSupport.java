package com.creactiva.iatutoreduadmin.shared.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Validacion de tokens de Auth0 (issuer + audience) y mapeo de roles del claim personalizado. */
public final class Auth0JwtSupport {
    private static final String ROLE_PREFIX = "ROLE_";

    private Auth0JwtSupport() { }

    /** Timestamps (exp/nbf), issuer exacto y que el audience contenga el de esta API. */
    public static OAuth2TokenValidator<Jwt> validator(String issuer, String audience) {
        requireText(issuer, "AUTH0_ISSUER_URI");
        requireText(audience, "AUTH0_AUDIENCE");
        OAuth2TokenValidator<Jwt> audienceValidator = new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                aud -> aud != null && aud.contains(audience));
        return new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer), audienceValidator);
    }

    /** Convierte {@code ["ADMIN"]} del claim de roles en {@code ROLE_ADMIN}; el principal es el {@code sub}. */
    public static JwtAuthenticationConverter authenticationConverter(String rolesClaim) {
        requireText(rolesClaim, "El claim de roles");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(rolesConverter(rolesClaim));
        return converter;
    }

    static Converter<Jwt, Collection<GrantedAuthority>> rolesConverter(String rolesClaim) {
        return jwt -> {
            List<String> roles = jwt.hasClaim(rolesClaim) ? jwt.getClaimAsStringList(rolesClaim) : null;
            if (roles == null) return List.of();
            return roles.stream()
                    .filter(Objects::nonNull)
                    .map(role -> role.trim().toUpperCase(Locale.ROOT))
                    .filter(role -> !role.isEmpty())
                    .distinct()
                    .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(ROLE_PREFIX + role))
                    .toList();
        };
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " debe estar configurado.");
        }
    }
}
