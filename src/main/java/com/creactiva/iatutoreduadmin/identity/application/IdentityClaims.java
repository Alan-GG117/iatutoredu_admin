package com.creactiva.iatutoreduadmin.identity.application;

import java.util.Set;

/**
 * Datos de identidad extraidos del JWT de Auth0 ya validado.
 *
 * @param subject       claim {@code sub} (obligatorio)
 * @param email         correo del token, o {@code null} si no viene
 * @param emailVerified si Auth0 marca el correo como verificado
 * @param name          nombre del token, o {@code null}
 * @param roles         roles del claim personalizado, sin prefijo {@code ROLE_}
 */
public record IdentityClaims(String subject, String email, boolean emailVerified, String name, Set<String> roles) {
    public IdentityClaims {
        roles = Set.copyOf(roles);
    }
}
