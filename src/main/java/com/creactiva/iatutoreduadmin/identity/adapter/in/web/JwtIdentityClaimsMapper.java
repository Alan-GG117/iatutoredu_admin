package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.IdentityClaims;
import com.creactiva.iatutoreduadmin.shared.security.Auth0Claims;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Extrae {@code sub}, correo, nombre y roles del JWT de Auth0 ya validado. Acepta los claims estandar
 * ({@code email}, {@code email_verified}, {@code name}) o su version con el namespace de la API, que es como
 * la Action Post-Login suele inyectarlos en el access token. Los roles salen de las authorities ya mapeadas.
 */
@Component
class JwtIdentityClaimsMapper {
    private static final String ROLE_PREFIX = "ROLE_";
    private final String namespace;

    JwtIdentityClaimsMapper(@Value("${app.security.auth0.claims-namespace}") String namespace) {
        this.namespace = namespace;
    }

    IdentityClaims from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            throw new AccessDeniedException("Se requiere un token Bearer valido.");
        }
        Jwt jwt = token.getToken();
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .collect(Collectors.toSet());
        Object verified = claim(jwt, "email_verified");
        return new IdentityClaims(jwt.getSubject(), text(claim(jwt, "email")), Boolean.TRUE.equals(verified),
                text(claim(jwt, "name")), roles);
    }

    private Object claim(Jwt jwt, String name) {
        Object standard = jwt.getClaim(name);
        return standard != null ? standard : jwt.getClaim(Auth0Claims.namespaced(namespace, name));
    }

    private static String text(Object value) {
        return value instanceof String text && !text.isBlank() ? text : null;
    }
}
