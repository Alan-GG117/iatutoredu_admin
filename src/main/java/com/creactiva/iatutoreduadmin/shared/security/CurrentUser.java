package com.creactiva.iatutoreduadmin.shared.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.stream.Collectors;

/** Usuario autenticado que realiza la peticion: id de USUARIO (subject del JWT) y sus roles. */
public record CurrentUser(Integer userId, Set<String> roles) {
    public static final String STUDENT = "ESTUDIANTE";
    public static final String TUTOR = "TUTOR";
    public static final String ADVISOR = "ASESOR";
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
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .collect(Collectors.toSet());
        try {
            return new CurrentUser(Integer.valueOf(jwtAuthentication.getToken().getSubject()), roles);
        } catch (NumberFormatException exception) {
            throw new AccessDeniedException("El token no identifica a un usuario valido.");
        }
    }
}
