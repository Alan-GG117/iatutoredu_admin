package com.creactiva.iatutoreduadmin.identity.application;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort;
import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort.ProvisionedIdentity;
import com.creactiva.iatutoreduadmin.identity.domain.StaffAccount;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Alta de TUTOR, ASESOR_ACADEMICO y ADMIN por un ADMIN (la autorizacion se aplica en el adaptador web):
 * crea la cuenta en el proveedor de identidad con su rol y un enlace para definir contrasena, y despues
 * persiste USUARIO + perfil (ADMIN no tiene) con el {@code auth0_sub} devuelto.
 */
@Service
public class StaffProvisioningService {
    private static final Logger log = LoggerFactory.getLogger(StaffProvisioningService.class);

    private final IdentityPort identities;
    private final IdentityProviderPort identityProvider;

    public StaffProvisioningService(IdentityPort identities, IdentityProviderPort identityProvider) {
        this.identities = identities;
        this.identityProvider = identityProvider;
    }

    public ProvisioningResult provision(StaffRole role, String name, String email) {
        String normalizedEmail = IdentityText.normalizeEmail(email);
        String trimmedName = name.trim();
        if (identities.emailExists(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "El correo ya esta registrado.");
        }
        ProvisionedIdentity identity = identityProvider.provisionUser(normalizedEmail, trimmedName, role);
        try {
            StaffAccount account = identities.createStaff(role, identity.subject(), trimmedName, normalizedEmail,
                    IdentityText.PENDING_PROFILE_VALUE);
            return new ProvisioningResult(account, identity.passwordSetupUrl());
        } catch (DataIntegrityViolationException duplicate) {
            // Alta concurrente con el mismo correo: la cuenta de Auth0 queda sin registro local.
            log.error("La cuenta {} se creo en Auth0 pero no se pudo registrar localmente; requiere limpieza manual.",
                    identity.subject());
            throw new ApiException(HttpStatus.CONFLICT, "El correo ya esta registrado.");
        }
    }

    public record ProvisioningResult(StaffAccount account, String passwordSetupUrl) { }
}
