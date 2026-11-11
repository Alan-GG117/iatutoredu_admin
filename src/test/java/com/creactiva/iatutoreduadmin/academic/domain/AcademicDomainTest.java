package com.creactiva.iatutoreduadmin.academic.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AcademicDomainTest {
    private final Subject algebra = new Subject(1, "Algebra", "Bachillerato");
    private final Subject physics = new Subject(2, "Fisica", "Bachillerato");
    private final Subject chemistry = new Subject(3, "Quimica", "Bachillerato");

    @Test
    void percentageIsZeroWhenThereAreNoActivities() {
        assertThat(AcademicProgress.percentageOf(0, 0)).isEqualByComparingTo("0.00");
    }

    @Test
    void percentageIsRoundedToTwoDecimals() {
        assertThat(AcademicProgress.percentageOf(1, 3)).isEqualTo(new BigDecimal("33.33"));
        assertThat(AcademicProgress.percentageOf(2, 3)).isEqualTo(new BigDecimal("66.67"));
        assertThat(AcademicProgress.percentageOf(4, 4)).isEqualTo(new BigDecimal("100.00"));
    }

    @Test
    void newPlanStartsWithAllSubjectsPending() {
        AcademicPlan plan = AcademicPlan.create(10, "Aprobar el modulo", List.of(algebra, physics));

        assertThat(plan.subjects()).extracting(PlanSubject::status)
                .containsOnly(PlanSubjectStatus.PENDIENTE);
    }

    @Test
    void restructureKeepsStatusOfRetainedSubjectsAndAddsNewOnesAsPending() {
        AcademicPlan plan = AcademicPlan.create(10, "Objetivo", List.of(algebra, physics))
                .withSubjectStatus(1, PlanSubjectStatus.COMPLETADA);

        AcademicPlan restructured = plan.restructure("Nuevo objetivo", List.of(algebra, chemistry));

        assertThat(restructured.objective()).isEqualTo("Nuevo objetivo");
        assertThat(restructured.subjects()).containsExactly(
                new PlanSubject(1, "Algebra", PlanSubjectStatus.COMPLETADA),
                new PlanSubject(3, "Quimica", PlanSubjectStatus.PENDIENTE));
    }

    @Test
    void completingActivityChangesOnlyItsStatus() {
        Activity activity = new Activity(5, 10, "QUIZ", ActivityStatus.PENDIENTE);

        Activity completed = activity.complete();

        assertThat(completed.isCompleted()).isTrue();
        assertThat(completed.id()).isEqualTo(5);
        assertThat(activity.isCompleted()).isFalse();
    }
}
