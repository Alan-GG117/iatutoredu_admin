package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.StudentDirectoryPort;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcademicAccessPolicyTest {
    @Mock StudentDirectoryPort students;
    @InjectMocks AcademicAccessPolicy policy;

    @Test
    void studentCanAccessOwnRecord() {
        when(students.findUserIdByStudentId(7)).thenReturn(Optional.of(100));

        assertThatCode(() -> policy.requireStudentAccess(user(100, CurrentUser.STUDENT), 7))
                .doesNotThrowAnyException();
    }

    @Test
    void studentCannotAccessAnotherStudent() {
        when(students.findUserIdByStudentId(7)).thenReturn(Optional.of(100));

        assertStatus(() -> policy.requireStudentAccess(user(200, CurrentUser.STUDENT), 7), HttpStatus.FORBIDDEN);
    }

    @Test
    void tutorCannotAccessStudentRecords() {
        when(students.findUserIdByStudentId(7)).thenReturn(Optional.of(100));

        assertStatus(() -> policy.requireStudentAccess(user(100, "TUTOR"), 7), HttpStatus.FORBIDDEN);
    }

    @Test
    void advisorGetsNotFoundForUnknownStudent() {
        when(students.findUserIdByStudentId(99)).thenReturn(Optional.empty());

        assertStatus(() -> policy.requireStudentAccess(user(1, CurrentUser.ADVISOR), 99), HttpStatus.NOT_FOUND);
    }

    @Test
    void onlyAdminPassesAdminCheck() {
        assertThatCode(() -> policy.requireAdmin(user(1, CurrentUser.ADMIN))).doesNotThrowAnyException();
        assertStatus(() -> policy.requireAdmin(user(1, CurrentUser.ADVISOR)), HttpStatus.FORBIDDEN);
    }

    @Test
    void studentDoesNotPassAdvisorCheck() {
        assertStatus(() -> policy.requireAdvisorOrAdmin(user(1, CurrentUser.STUDENT)), HttpStatus.FORBIDDEN);
    }

    static CurrentUser user(int userId, String role) {
        return new CurrentUser(userId, Set.of(role));
    }

    static void assertStatus(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, HttpStatus status) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(status);
    }
}
