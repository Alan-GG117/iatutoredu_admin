package com.creactiva.iatutoreduadmin.identity.application;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sincroniza el usuario autenticado en Auth0 con su registro local (idempotente):
 * <ul>
 *   <li>Ya vinculado por {@code auth0_sub}: no cambia nada.</li>
 *   <li>Cuenta previa con el mismo correo y sin {@code auth0_sub}: se vincula solo si Auth0 marca el correo
 *       como verificado (evita tomar una cuenta ajena registrando su correo en Auth0).</li>
 *   <li>Nuevo ESTUDIANTE: crea USUARIO + ESTUDIANTE ({@code newStudent = true}).</li>
 *   <li>ADMIN pre-creado en Auth0: crea su USUARIO vinculado.</li>
 *   <li>TUTOR / ASESOR_ACADEMICO sin registro: se rechaza; solo un ADMIN los da de alta.</li>
 * </ul>
 * El monedero y el expediente CRM se siguen creando bajo demanda en sus modulos.
 */
@Service
public class UserSyncService {
    private static final String FALLBACK_EMAIL_DOMAIN = "@sin-correo.invalid";
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+$");
    /** Precedencia si el token trae varios roles. */
    private static final List<String> ROLE_PRECEDENCE =
            List.of(CurrentUser.ADMIN, CurrentUser.ADVISOR, CurrentUser.TUTOR, CurrentUser.STUDENT);

    private final IdentityPort identities;

    public UserSyncService(IdentityPort identities) {
        this.identities = identities;
    }

    public SyncResult sync(IdentityClaims claims) {
        String subject = requireSubject(claims.subject());
        Optional<Account> linked = identities.findByAuth0Sub(subject);
        if (linked.isPresent()) {
            return new SyncResult(linked.get(), false);
        }
        try {
            return register(claims, subject);
        } catch (DataIntegrityViolationException concurrentSync) {
            // Dos sincronizaciones simultaneas del mismo usuario: la otra ya lo registro.
            return identities.findByAuth0Sub(subject)
                    .map(account -> new SyncResult(account, false))
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                            "El correo ya esta asociado a otra cuenta."));
        }
    }

    private SyncResult register(IdentityClaims claims, String subject) {
        boolean hasEmail = claims.email() != null && !claims.email().isBlank();
        String email = hasEmail ? validEmail(claims.email()) : fallbackEmail(subject);
        if (hasEmail) {
            Optional<Account> previous = identities.findByEmail(email);
            if (previous.isPresent()) {
                if (previous.get().auth0Sub() == null && claims.emailVerified()) {
                    return new SyncResult(identities.linkAuth0Sub(previous.get().id(), subject), false);
                }
                throw new ApiException(HttpStatus.CONFLICT,
                        "El correo ya esta asociado a otra cuenta; verifique su correo o contacte a un administrador.");
            }
        }
        String name = displayName(claims.name(), email);
        String role = primaryRole(claims.roles());
        if (CurrentUser.STUDENT.equals(role)) {
            return new SyncResult(identities.createStudent(subject, name, email, IdentityText.PENDING_PROFILE_VALUE),
                    true);
        }
        if (CurrentUser.ADMIN.equals(role)) {
            return new SyncResult(identities.createAdmin(subject, name, email), false);
        }
        if (role != null) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Las cuentas de tutor y asesor academico solo las da de alta un administrador.");
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "El token no incluye un rol reconocido.");
    }

    private static String requireSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "El token no identifica al usuario.");
        }
        if (subject.length() > IdentityText.MAX_SUBJECT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El identificador del usuario excede 128 caracteres.");
        }
        return subject;
    }

    private static String validEmail(String raw) {
        String email = IdentityText.normalizeEmail(raw);
        if (email.length() > IdentityText.MAX_EMAIL || !EMAIL.matcher(email).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El correo del token no es valido.");
        }
        return email;
    }

    /** Correo sustituto unico y no entregable cuando el token no trae correo (USUARIO.correo es NOT NULL). */
    private static String fallbackEmail(String subject) {
        return subject.replaceAll("[^A-Za-z0-9._-]", "-").toLowerCase(Locale.ROOT) + FALLBACK_EMAIL_DOMAIN;
    }

    private static String displayName(String name, String email) {
        String value = name == null || name.isBlank() ? email.substring(0, email.indexOf('@')) : name.trim();
        return IdentityText.truncate(value, IdentityText.MAX_NAME);
    }

    private static String primaryRole(Set<String> roles) {
        return ROLE_PRECEDENCE.stream().filter(roles::contains).findFirst().orElse(null);
    }

    /** {@code newStudent} es verdadero solo cuando esta sincronizacion creo al estudiante. */
    public record SyncResult(Account account, boolean newStudent) { }
}
