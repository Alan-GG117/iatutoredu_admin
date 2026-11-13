package com.creactiva.iatutoreduadmin.academic.domain;

import java.math.BigDecimal;

/**
 * Materia dentro del plan. {@code progressPercent} es el avance reportado por el agente IA (fase 6,
 * evento NivelProgresoActualizado); es 0 mientras el agente no reporte nada.
 */
public record PlanSubject(Integer subjectId, String subjectName, PlanSubjectStatus status,
                          BigDecimal progressPercent) {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public PlanSubject {
        progressPercent = progressPercent == null ? ZERO : progressPercent.setScale(2);
    }

    public PlanSubject(Integer subjectId, String subjectName, PlanSubjectStatus status) {
        this(subjectId, subjectName, status, ZERO);
    }

    public static PlanSubject pending(Subject subject) {
        return new PlanSubject(subject.id(), subject.name(), PlanSubjectStatus.PENDIENTE);
    }

    public PlanSubject withStatus(PlanSubjectStatus newStatus) {
        return new PlanSubject(subjectId, subjectName, newStatus, progressPercent);
    }

    /** Guarda el avance del agente y deriva el estado: 0 PENDIENTE, 100 COMPLETADA, intermedio EN_CURSO. */
    public PlanSubject withAgentProgress(BigDecimal percent) {
        if (!isValidPercent(percent)) {
            throw new IllegalArgumentException("El avance debe estar entre 0 y 100 con dos decimales como maximo.");
        }
        PlanSubjectStatus derived = percent.signum() == 0 ? PlanSubjectStatus.PENDIENTE
                : percent.compareTo(HUNDRED) == 0 ? PlanSubjectStatus.COMPLETADA
                : PlanSubjectStatus.EN_CURSO;
        return new PlanSubject(subjectId, subjectName, derived, percent);
    }

    public static boolean isValidPercent(BigDecimal percent) {
        return percent != null && percent.signum() >= 0 && percent.compareTo(HUNDRED) <= 0
                && percent.stripTrailingZeros().scale() <= 2;
    }
}
