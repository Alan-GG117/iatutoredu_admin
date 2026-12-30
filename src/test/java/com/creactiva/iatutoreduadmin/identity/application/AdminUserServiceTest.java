package com.creactiva.iatutoreduadmin.identity.application;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityProviderPort;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Reglas de gestion de usuarios y compensacion entre Auth0 y MySQL. */
class AdminUserServiceTest {
    private static final String SUBJECT = "auth0|u7";
    private static final CurrentUser ADMIN = new CurrentUser(1, Set.of("ADMIN"));

    private final IdentityPort identities = mock(IdentityPort.class);
    private final IdentityProviderPort provider = mock(IdentityProviderPort.class);
    private final AdminUserService service = new AdminUserService(identities, provider);

    @Test
    void adminCannotBlockOrChangeOwnRole() {
        assertStatus(HttpStatus.CONFLICT, () -> service.changeStatus(ADMIN, 1, false));
        assertStatus(HttpStatus.CONFLICT, () -> service.changeRole(ADMIN, 1, UserRole.TUTOR));
        verifyNoInteractions(provider, identities);
    }

    @Test
    void changesProviderBeforeDatabase() {
        existing(SUBJECT);
        service.changeStatus(ADMIN, 7, false);

        InOrder order = inOrder(provider, identities);
        order.verify(provider).setBlocked(SUBJECT, true);
        order.verify(identities).updateActive(7, false);
    }

    @Test
    void providerFailureLeavesDatabaseUntouched() {
        existing(SUBJECT);
        ApiException failure = new ApiException(HttpStatus.BAD_GATEWAY, "Auth0");
        doThrow(failure).when(provider).setBlocked(anyString(), anyBoolean());
        doThrow(failure).when(provider).replaceRole(anyString(), any());

        assertStatus(HttpStatus.BAD_GATEWAY, () -> service.changeStatus(ADMIN, 7, false));
        assertStatus(HttpStatus.BAD_GATEWAY, () -> service.changeRole(ADMIN, 7, UserRole.ADMIN));
        verify(identities, never()).updateActive(anyInt(), anyBoolean());
        verify(identities, never()).changeRole(anyInt(), any(), anyString());
    }

    @Test
    void databaseFailureRevertsProvider() {
        existing(SUBJECT);
        when(identities.updateActive(7, false)).thenThrow(new IllegalStateException("db"));
        when(identities.changeRole(7, UserRole.ADMIN, "POR_DEFINIR")).thenThrow(new IllegalStateException("db"));
        when(identities.updateProfile(7, "Ana", "nuevo@example.com"))
                .thenThrow(new DataIntegrityViolationException("correo"));

        assertThatThrownBy(() -> service.changeStatus(ADMIN, 7, false)).hasMessage("db");
        verify(provider).setBlocked(SUBJECT, false);
        assertThatThrownBy(() -> service.changeRole(ADMIN, 7, UserRole.ADMIN)).hasMessage("db");
        verify(provider).replaceRole(SUBJECT, UserRole.TUTOR);
        assertStatus(HttpStatus.CONFLICT, () -> service.updateProfile(7, null, "Nuevo@Example.com"));
        verify(provider).updateProfile(SUBJECT, null, "nuevo@example.com");
        verify(provider).updateProfile(SUBJECT, null, "ana@example.com");
    }

    @Test
    void failedRevertKeepsOriginalError() {
        existing(SUBJECT);
        when(identities.updateActive(7, false)).thenThrow(new IllegalStateException("db"));
        doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "Auth0")).when(provider).setBlocked(SUBJECT, false);

        assertThatThrownBy(() -> service.changeStatus(ADMIN, 7, false)).hasMessage("db")
                .satisfies(error -> assertThat(error.getSuppressed()).hasSize(1));
    }

    @Test
    void unchangedProfileDoesNotCallProvider() {
        Account account = existing(SUBJECT);
        assertThat(service.updateProfile(7, " Ana ", "ANA@example.com")).isEqualTo(account);
        verifyNoInteractions(provider);
    }

    @Test
    void accountNotLinkedToAuth0IsRejected() {
        existing(null);
        assertStatus(HttpStatus.CONFLICT, () -> service.changeStatus(ADMIN, 7, false));
        assertStatus(HttpStatus.CONFLICT, () -> service.createPasswordReset(7));
        verifyNoInteractions(provider);
    }

    private Account existing(String subject) {
        Account account = new Account(7, subject, "Ana", "ana@example.com", "TUTOR", null, null, 3, null, true);
        when(identities.findById(7)).thenReturn(Optional.of(account));
        return account;
    }

    private static void assertStatus(HttpStatus status, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.getStatus()).isEqualTo(status));
    }
}
