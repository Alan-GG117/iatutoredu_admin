package com.creactiva.iatutoreduadmin.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Tras validar el JWT, adjunta al token el id interno de USUARIO vinculado a su {@code sub}
 * ({@link LocalUserReference}). Si el usuario aun no se ha sincronizado no adjunta nada y
 * {@link CurrentUser#from} respondera 403. No se registra como bean: solo vive en la cadena de usuarios.
 */
public class AuthenticatedUserFilter extends OncePerRequestFilter {
    private final AuthenticatedUserLookup lookup;
    private final SecurityContextHolderStrategy contexts = SecurityContextHolder.getContextHolderStrategy();

    public AuthenticatedUserFilter(AuthenticatedUserLookup lookup) {
        this.lookup = lookup;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = contexts.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token
                && !(token.getDetails() instanceof LocalUserReference)
                && token.getToken().getSubject() != null) {
            lookup.findUserIdBySubject(token.getToken().getSubject()).ifPresent(userId -> {
                JwtAuthenticationToken resolved =
                        new JwtAuthenticationToken(token.getToken(), token.getAuthorities(), token.getName());
                resolved.setDetails(new LocalUserReference(userId));
                SecurityContext context = contexts.createEmptyContext();
                context.setAuthentication(resolved);
                contexts.setContext(context);
            });
        }
        chain.doFilter(request, response);
    }
}
