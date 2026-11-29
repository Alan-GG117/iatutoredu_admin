package com.creactiva.iatutoreduadmin.shared.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Usuario autenticado que realiza la peticion: id interno de USUARIO (resuelto a partir del {@code sub} de
 * Auth0 por {@link AuthenticatedUserFilter}) y sus roles (claim de roles de Auth0).
 */
public record CurrentUser(Integer userId, Set<String> roles) {
    public static final String STUDENT = "ESTUDIANTE";
    public static final String TUTOR = "TUTOR";
    public static final String ADVISOR = "ASESOR_ACADEMICO";
    public static final String ADMIN = "ADMIN";
    private static final String ROLE_PREFIX = "ROLE_";

    public CurrentUser {
        roles = Set.copyOf(roles);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean isAdmin() {
        return hasRole(ADMIN);
    }

    public boolean isAdvisorOrAdmin() {
        return hasRole(ADVISOR) || hasRole(ADMIN);
    }

    public static CurrentUser from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new AccessDeniedException("Se requiere un token Bearer valido.");
        }
        if (!(jwtAuthentication.getDetails() instanceof LocalUserReference localUser)) {
            throw new AccessDeniedException(
                    "El usuario autenticado no esta registrado; sincronice su cuenta con POST /api/v1/users/me/sync.");
        }
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .collect(Collectors.toSet());
        return new CurrentUser(localUser.userId(), roles);
    }
}
