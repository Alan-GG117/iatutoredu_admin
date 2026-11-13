package com.creactiva.iatutoreduadmin.identity.application;

import com.creactiva.iatutoreduadmin.identity.application.port.out.AccessTokenIssuer;
import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.application.port.out.PasswordHasher;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.TutorAccount;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService {
    private static final String STUDENT_ROLE = "ESTUDIANTE";
    private static final int BCRYPT_MAX_BYTES = 72;

    private final IdentityPort identities;
    private final PasswordHasher passwordHasher;
    private final AccessTokenIssuer tokenIssuer;

    public AuthService(IdentityPort identities, PasswordHasher passwordHasher, AccessTokenIssuer tokenIssuer) {
        this.identities = identities;
        this.passwordHasher = passwordHasher;
        this.tokenIssuer = tokenIssuer;
    }

    @Transactional
    public AuthResult registerStudent(String name, String email, String rawPassword, String program) {
        String normalizedEmail = normalizeEmail(email);
        validatePassword(rawPassword);
        if (identities.emailExists(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "El correo ya esta registrado.");
        }
        Account account = identities.createStudent(name.trim(), normalizedEmail,
                passwordHasher.hash(rawPassword), program.trim());
        return new AuthResult(account, tokenIssuer.issue(account));
    }

    /** Alta de tutor por ADMIN (fase 5). No emite token: el tutor inicia sesion con sus credenciales. */
    @Transactional
    public TutorAccount registerTutor(CurrentUser requester, String name, String email, String rawPassword,
                                      String specialty) {
        if (!requester.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "No tiene permiso para esta operacion.");
        }
        String normalizedEmail = normalizeEmail(email);
        validatePassword(rawPassword);
        if (identities.emailExists(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "El correo ya esta registrado.");
        }
        return identities.createTutor(name.trim(), normalizedEmail, passwordHasher.hash(rawPassword),
                specialty.trim());
    }

    @Transactional(readOnly = true)
    public AuthResult login(String email, String rawPassword) {
        Account account = identities.findByEmail(normalizeEmail(email))
                .orElseThrow(this::invalidCredentials);
        if (!passwordHasher.matches(rawPassword, account.passwordHash())) {
            throw invalidCredentials();
        }
        return new AuthResult(account, tokenIssuer.issue(account));
    }

    @Transactional(readOnly = true)
    public Account getProfile(Integer id) {
        return identities.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "No se encontro el usuario."));
    }

    private ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Credenciales invalidas.");
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void validatePassword(String rawPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "La contrasena excede el maximo admitido por BCrypt (72 bytes UTF-8).");
        }
    }

    public record AuthResult(Account account, AccessTokenIssuer.IssuedToken token) { }
}
