package com.creactiva.iatutoreduadmin.integration.adapter.in.web.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Autentica al agente IA en los endpoints internos con una API key compartida (cabecera {@value #HEADER}).
 * La comparacion es de tiempo constante. Si la clave falta o no coincide no se autentica y la cadena
 * responde 401. No se registra como bean para que no se aplique al resto de la API.
 */
public class ServiceApiKeyFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-API-Key";
    static final String SERVICE_PRINCIPAL = "agente-ia";
    static final String SERVICE_ROLE = "SERVICE";
    private static final int MIN_KEY_BYTES = 32;

    private final byte[] expectedKey;
    private final SecurityContextHolderStrategy contexts = SecurityContextHolder.getContextHolderStrategy();

    public ServiceApiKeyFilter(String configuredKey) {
        if (configuredKey == null || configuredKey.getBytes(StandardCharsets.UTF_8).length < MIN_KEY_BYTES) {
            throw new IllegalStateException("INTERNAL_API_KEY debe contener al menos 32 bytes UTF-8.");
        }
        this.expectedKey = configuredKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (provided != null && MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
            SecurityContext context = contexts.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(SERVICE_PRINCIPAL, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + SERVICE_ROLE))));
            contexts.setContext(context);
        }
        try {
            chain.doFilter(request, response);
        } finally {
            contexts.clearContext();
        }
    }
}
