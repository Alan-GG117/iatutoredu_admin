package com.creactiva.iatutoreduadmin.identity.application;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.UserPage;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/**
 * Gestion de usuarios por un ADMIN (la autorizacion se aplica en el adaptador web). Cada cambio se aplica
 * primero en el proveedor de identidad y despues en MySQL; si MySQL falla, se intenta revertir el proveedor.
 * No es transaccional a proposito: las llamadas HTTP no deben retener una conexion de base de datos.
 */
@Service
public class AdminUserService {
    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);
    static final int MAX_PAGE_SIZE = 100;

    private final IdentityPort identities;
    private final IdentityProviderPort identityProvider;

    public AdminUserService(IdentityPort identities, IdentityProviderPort identityProvider) {
        this.identities = identities;
        this.identityProvider = identityProvider;
    }

    /** Filtros opcionales ({@code null} = sin filtro); {@code text} busca en nombre y correo. */
    public UserPage search(UserRole role, Boolean active, String text, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "page debe ser mayor o igual a 0 y size debe estar entre 1 y " + MAX_PAGE_SIZE + ".");
        }
        return identities.search(role, active, text == null || text.isBlank() ? null : text.trim(), page, size);
    }

    public Account get(Integer id) {
        return identities.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "No se encontro el usuario."));
    }

    /** Edicion parcial: un valor {@code null} conserva el actual. */
    public Account updateProfile(Integer id, String name, String email) {
        if (name == null && email == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Indique name y/o email.");
        }
        Account current = linked(id);
        String newName = name == null || name.trim().equals(current.name()) ? null : name.trim();
        String normalizedEmail = email == null ? null : IdentityText.normalizeEmail(email);
        String newEmail = normalizedEmail == null || normalizedEmail.equals(current.email()) ? null : normalizedEmail;
        if (newName == null && newEmail == null) {
            return current;
        }
        if (newEmail != null && identities.emailExists(newEmail)) {
            throw emailTaken();
        }
        identityProvider.updateProfile(current.auth0Sub(), newName, newEmail);
        try {
            return persist(current,
                    () -> identities.updateProfile(id, newName == null ? current.name() : newName,
                            newEmail == null ? current.email() : newEmail),
                    () -> identityProvider.updateProfile(current.auth0Sub(), newName == null ? null : current.name(),
                            newEmail == null ? null : current.email()));
        } catch (DataIntegrityViolationException duplicate) {
            throw emailTaken();
        }
    }

    /** Bloquea o desbloquea la cuenta. Un ADMIN no puede bloquearse a si mismo. */
    public Account changeStatus(CurrentUser requester, Integer id, boolean active) {
        if (!active && requester.userId().equals(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Un administrador no puede bloquear su propia cuenta.");
        }
        Account current = linked(id);
        identityProvider.setBlocked(current.auth0Sub(), !active);
        return persist(current, () -> identities.updateActive(id, active),
                () -> identityProvider.setBlocked(current.auth0Sub(), !current.active()));
    }

    /** Cambia el rol y crea el perfil destino si falta; los perfiles previos se conservan. */
    public Account changeRole(CurrentUser requester, Integer id, UserRole role) {
        if (requester.userId().equals(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Un administrador no puede cambiar su propio rol.");
        }
        Account current = linked(id);
        identityProvider.replaceRole(current.auth0Sub(), role);
        return persist(current, () -> identities.changeRole(id, role, IdentityText.PENDING_PROFILE_VALUE),
                () -> identityProvider.replaceRole(current.auth0Sub(), UserRole.valueOf(current.role())));
    }

    /** Enlace de Auth0 para que el usuario restablezca su contrasena. */
    public String createPasswordReset(Integer id) {
        return identityProvider.createPasswordTicket(linked(id).auth0Sub());
    }

    private Account linked(Integer id) {
        Account account = get(id);
        if (account.auth0Sub() == null) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "El usuario aun no esta vinculado a Auth0; debe iniciar sesion antes de poder gestionarlo.");
        }
        return account;
    }

    private Account persist(Account previous, Supplier<Account> localChange, Runnable revertProvider) {
        try {
            return localChange.get();
        } catch (RuntimeException failure) {
            try {
                revertProvider.run();
                log.warn("Fallo el cambio local del usuario {}; se revirtio el cambio en Auth0.", previous.id());
            } catch (RuntimeException revertFailure) {
                log.error("Fallo el cambio local del usuario {} y no se pudo revertir Auth0 (cuenta {}); "
                        + "requiere revision manual.", previous.id(), previous.auth0Sub());
                failure.addSuppressed(revertFailure);
            }
            throw failure;
        }
    }

    private static ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "El correo ya esta registrado.");
    }
}
