package com.creactiva.iatutoreduadmin.academic.domain;

public record PlanSubject(Integer subjectId, String subjectName, PlanSubjectStatus status) {

    public static PlanSubject pending(Subject subject) {
        return new PlanSubject(subject.id(), subject.name(), PlanSubjectStatus.PENDIENTE);
    }

    public PlanSubject withStatus(PlanSubjectStatus newStatus) {
        return new PlanSubject(subjectId, subjectName, newStatus);
    }
}
