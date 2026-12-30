package com.creactiva.iatutoreduadmin.identity.application.port.out;

import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;

/**
 * Proveedor externo de identidad (Auth0 Management API). Crea y administra cuentas y roles, y
 * genera enlaces para que el usuario defina su contrasena. El sistema nunca conoce ni guarda la contrasena.
 */
public interface IdentityProviderPort {
    ProvisionedIdentity provisionUser(String email, String name, StaffRole role);

    /** Actualiza nombre y/o correo; un valor {@code null} no se modifica. */
    void updateProfile(String subject, String name, String email);

    void setBlocked(String subject, boolean blocked);

    /** Genera un enlace de un solo uso para definir o restablecer la contrasena. */
    String createPasswordTicket(String subject);

    /** Deja {@code role} como unico rol del sistema asignado a la cuenta. */
    void replaceRole(String subject, UserRole role);

    /** {@code subject} es el user_id de Auth0 (claim {@code sub}); {@code passwordSetupUrl}, el ticket. */
    record ProvisionedIdentity(String subject, String passwordSetupUrl) { }
}
