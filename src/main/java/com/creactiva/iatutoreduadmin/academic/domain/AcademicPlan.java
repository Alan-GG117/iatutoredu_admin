package com.creactiva.iatutoreduadmin.academic.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public record AcademicPlan(Integer id, Integer studentId, String objective, List<PlanSubject> subjects) {

    public AcademicPlan {
        subjects = List.copyOf(subjects);
    }

    public static AcademicPlan create(Integer studentId, String objective, List<Subject> subjects) {
        return new AcademicPlan(null, studentId, objective, subjects.stream().map(PlanSubject::pending).toList());
    }

    /** Reestructura el plan: conserva el estado de las materias que permanecen y agrega las nuevas como pendientes. */
    public AcademicPlan restructure(String newObjective, List<Subject> newSubjects) {
        Map<Integer, PlanSubject> current = subjects.stream()
                .collect(Collectors.toMap(PlanSubject::subjectId, Function.identity()));
        List<PlanSubject> updated = newSubjects.stream()
                .map(subject -> Optional.ofNullable(current.get(subject.id()))
                        .map(existing -> new PlanSubject(subject.id(), subject.name(), existing.status(),
                                existing.progressPercent()))
                        .orElseGet(() -> PlanSubject.pending(subject)))
                .toList();
        return new AcademicPlan(id, studentId, newObjective, updated);
    }

    public boolean includesSubject(Integer subjectId) {
        return subjects.stream().anyMatch(subject -> subject.subjectId().equals(subjectId));
    }

    public AcademicPlan withSubjectStatus(Integer subjectId, PlanSubjectStatus status) {
        List<PlanSubject> updated = subjects.stream()
                .map(subject -> subject.subjectId().equals(subjectId) ? subject.withStatus(status) : subject)
                .toList();
        return new AcademicPlan(id, studentId, objective, updated);
    }

    /** Aplica el avance reportado por el agente IA a una materia del plan (fase 6). */
    public AcademicPlan withSubjectProgress(Integer subjectId, BigDecimal percent) {
        List<PlanSubject> updated = subjects.stream()
                .map(subject -> subject.subjectId().equals(subjectId) ? subject.withAgentProgress(percent) : subject)
                .toList();
        return new AcademicPlan(id, studentId, objective, updated);
    }
}
