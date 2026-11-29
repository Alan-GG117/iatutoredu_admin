package com.creactiva.iatutoreduadmin.identity.application.port.out;

import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;

/**
 * Proveedor externo de identidad (Auth0 Management API). Crea la cuenta, le asigna el rol y genera el
 * enlace para que el usuario defina su contrasena. El sistema nunca conoce ni guarda la contrasena.
 */
public interface IdentityProviderPort {
    ProvisionedIdentity provisionUser(String email, String name, StaffRole role);

    /** {@code subject} es el user_id de Auth0 (claim {@code sub}); {@code passwordSetupUrl}, el ticket. */
    record ProvisionedIdentity(String subject, String passwordSetupUrl) { }
}
