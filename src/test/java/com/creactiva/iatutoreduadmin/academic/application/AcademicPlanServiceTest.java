package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.AcademicPlanPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.SubjectPort;
import com.creactiva.iatutoreduadmin.academic.domain.AcademicPlan;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubject;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubjectStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Subject;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static com.creactiva.iatutoreduadmin.academic.application.AcademicAccessPolicyTest.assertStatus;
import static com.creactiva.iatutoreduadmin.academic.application.AcademicAccessPolicyTest.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcademicPlanServiceTest {
    private static final int STUDENT_ID = 7;
    private final CurrentUser advisor = user(1, CurrentUser.ADVISOR);
    private final Subject algebra = new Subject(1, "Algebra", "Bachillerato");
    private final Subject physics = new Subject(2, "Fisica", "Bachillerato");

    @Mock AcademicPlanPort plans;
    @Mock SubjectPort subjects;
    @Mock AcademicAccessPolicy access;
    @InjectMocks AcademicPlanService service;

    @Test
    void createsPlanWithPendingSubjects() {
        when(plans.findPlanByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(subjects.findAllById(List.of(1, 2))).thenReturn(List.of(physics, algebra));
        when(plans.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AcademicPlan plan = service.create(advisor, STUDENT_ID, "  Aprobar  ", List.of(1, 2));

        assertThat(plan.objective()).isEqualTo("Aprobar");
        assertThat(plan.subjects()).extracting(PlanSubject::subjectId).containsExactly(1, 2);
        assertThat(plan.subjects()).extracting(PlanSubject::status).containsOnly(PlanSubjectStatus.PENDIENTE);
    }

    @Test
    void rejectsSecondPlanForSameStudent() {
        when(plans.findPlanByStudentId(STUDENT_ID))
                .thenReturn(Optional.of(AcademicPlan.create(STUDENT_ID, "x", List.of(algebra))));

        assertStatus(() -> service.create(advisor, STUDENT_ID, "Otro", List.of(1)), HttpStatus.CONFLICT);
        verify(plans, never()).save(any());
    }

    @Test
    void rejectsRepeatedSubjects() {
        when(plans.findPlanByStudentId(STUDENT_ID)).thenReturn(Optional.empty());

        assertStatus(() -> service.create(advisor, STUDENT_ID, "x", List.of(1, 1)), HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsUnknownSubjects() {
        when(plans.findPlanByStudentId(STUDENT_ID)).thenReturn(Optional.empty());
        when(subjects.findAllById(List.of(1, 99))).thenReturn(List.of(algebra));

        assertStatus(() -> service.create(advisor, STUDENT_ID, "x", List.of(1, 99)), HttpStatus.NOT_FOUND);
    }

    @Test
    void studentCannotCreatePlan() {
        CurrentUser student = user(100, CurrentUser.STUDENT);
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "x")).when(access).requireAdvisorOrAdmin(student);

        assertStatus(() -> service.create(student, STUDENT_ID, "x", List.of(1)), HttpStatus.FORBIDDEN);
        verify(plans, never()).save(any());
    }

    @Test
    void updatesStatusOfSubjectInPlan() {
        when(plans.findPlanByStudentId(STUDENT_ID))
                .thenReturn(Optional.of(AcademicPlan.create(STUDENT_ID, "x", List.of(algebra, physics))));
        when(plans.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AcademicPlan plan = service.updateSubjectStatus(advisor, STUDENT_ID, 2, PlanSubjectStatus.EN_CURSO);

        assertThat(plan.subjects()).extracting(PlanSubject::status)
                .containsExactly(PlanSubjectStatus.PENDIENTE, PlanSubjectStatus.EN_CURSO);
    }

    @Test
    void cannotUpdateSubjectOutsidePlan() {
        when(plans.findPlanByStudentId(STUDENT_ID))
                .thenReturn(Optional.of(AcademicPlan.create(STUDENT_ID, "x", List.of(algebra))));

        assertStatus(() -> service.updateSubjectStatus(advisor, STUDENT_ID, 2, PlanSubjectStatus.EN_CURSO),
                HttpStatus.NOT_FOUND);
    }

    @Test
    void restructureRequiresExistingPlan() {
        when(plans.findPlanByStudentId(STUDENT_ID)).thenReturn(Optional.empty());

        assertStatus(() -> service.restructure(advisor, STUDENT_ID, "x", List.of(1)), HttpStatus.NOT_FOUND);
    }
}
