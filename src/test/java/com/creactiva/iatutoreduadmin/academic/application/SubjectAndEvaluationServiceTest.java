package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.AcademicPlanPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.ActivityPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.EvaluationPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.ProgressPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.SubjectPort;
import com.creactiva.iatutoreduadmin.academic.domain.ActivityStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Evaluation;
import com.creactiva.iatutoreduadmin.academic.domain.Subject;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Optional;

import static com.creactiva.iatutoreduadmin.academic.application.AcademicAccessPolicyTest.assertStatus;
import static com.creactiva.iatutoreduadmin.academic.application.AcademicAccessPolicyTest.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubjectAndEvaluationServiceTest {
    private final CurrentUser admin = user(1, CurrentUser.ADMIN);
    private final CurrentUser advisor = user(2, CurrentUser.ADVISOR);

    @Mock SubjectPort subjects;
    @Mock AcademicPlanPort plans;
    @Mock EvaluationPort evaluations;
    @Mock ProgressPort progress;
    @Mock ActivityPort activities;
    @Mock AcademicAccessPolicy access;

    @Test
    void cannotDeleteSubjectAssignedToPlan() {
        SubjectService service = new SubjectService(subjects, plans, access);
        when(subjects.findById(1)).thenReturn(Optional.of(new Subject(1, "Algebra", "Bachillerato")));
        when(plans.isSubjectInUse(1)).thenReturn(true);

        assertStatus(() -> service.delete(admin, 1), HttpStatus.CONFLICT);
        verify(subjects, never()).deleteById(any());
    }

    @Test
    void deletingUnknownSubjectReturnsNotFound() {
        SubjectService service = new SubjectService(subjects, plans, access);
        when(subjects.findById(1)).thenReturn(Optional.empty());

        assertStatus(() -> service.delete(admin, 1), HttpStatus.NOT_FOUND);
    }

    @Test
    void evaluationScoreMustBeBetweenZeroAndOneHundred() {
        EvaluationService service = new EvaluationService(evaluations, access);

        assertStatus(() -> service.record(advisor, 7, new BigDecimal("100.01"), null), HttpStatus.BAD_REQUEST);
        assertStatus(() -> service.record(advisor, 7, new BigDecimal("-1"), null), HttpStatus.BAD_REQUEST);
        verify(evaluations, never()).save(any());
    }

    @Test
    void blankFeedbackIsStoredAsNull() {
        EvaluationService service = new EvaluationService(evaluations, access);
        when(evaluations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Evaluation evaluation = service.record(advisor, 7, new BigDecimal("85.50"), "   ");

        assertThat(evaluation.feedback()).isNull();
        assertThat(evaluation.score()).isEqualByComparingTo("85.50");
    }

    @Test
    void recalculatePersistsPercentageFromActivities() {
        ProgressService service = new ProgressService(progress, activities, plans, access);
        when(activities.countByStudentIdAndStatus(7, ActivityStatus.COMPLETADA)).thenReturn(1L);
        when(activities.countByStudentId(7)).thenReturn(4L);

        BigDecimal percentage = service.recalculate(7);

        assertThat(percentage).isEqualByComparingTo("25.00");
        verify(progress).savePercentage(7, percentage);
    }
}
