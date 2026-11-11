package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.ActivityPort;
import com.creactiva.iatutoreduadmin.academic.domain.Activity;
import com.creactiva.iatutoreduadmin.academic.domain.ActivityStatus;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static com.creactiva.iatutoreduadmin.academic.application.AcademicAccessPolicyTest.assertStatus;
import static com.creactiva.iatutoreduadmin.academic.application.AcademicAccessPolicyTest.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActivityServiceTest {
    private static final int STUDENT_ID = 7;
    private final CurrentUser student = user(100, CurrentUser.STUDENT);

    @Mock ActivityPort activities;
    @Mock ProgressService progress;
    @Mock AcademicAccessPolicy access;
    @InjectMocks ActivityService service;

    @Test
    void completingActivityRecalculatesProgress() {
        when(activities.findActivity(3))
                .thenReturn(Optional.of(new Activity(3, STUDENT_ID, "QUIZ", ActivityStatus.PENDIENTE)));
        when(activities.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Activity completed = service.complete(student, STUDENT_ID, 3);

        assertThat(completed.status()).isEqualTo(ActivityStatus.COMPLETADA);
        verify(access).requireStudentAccess(student, STUDENT_ID);
        verify(progress).recalculate(STUDENT_ID);
    }

    @Test
    void cannotCompleteActivityTwice() {
        when(activities.findActivity(3))
                .thenReturn(Optional.of(new Activity(3, STUDENT_ID, "QUIZ", ActivityStatus.COMPLETADA)));

        assertStatus(() -> service.complete(student, STUDENT_ID, 3), HttpStatus.CONFLICT);
        verify(progress, never()).recalculate(any());
    }

    @Test
    void cannotCompleteActivityOfAnotherStudent() {
        when(activities.findActivity(3))
                .thenReturn(Optional.of(new Activity(3, 8, "QUIZ", ActivityStatus.PENDIENTE)));

        assertStatus(() -> service.complete(student, STUDENT_ID, 3), HttpStatus.NOT_FOUND);
        verify(activities, never()).save(any());
    }

    @Test
    void assigningActivityRecalculatesProgress() {
        CurrentUser advisor = user(1, CurrentUser.ADVISOR);
        when(activities.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Activity activity = service.assign(advisor, STUDENT_ID, " EJERCICIO ");

        assertThat(activity.type()).isEqualTo("EJERCICIO");
        assertThat(activity.status()).isEqualTo(ActivityStatus.PENDIENTE);
        verify(access).requireAdvisorOrAdmin(advisor);
        verify(progress).recalculate(STUDENT_ID);
    }
}
