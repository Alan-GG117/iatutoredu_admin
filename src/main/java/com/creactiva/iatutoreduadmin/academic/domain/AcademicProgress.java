package com.creactiva.iatutoreduadmin.academic.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Avance del estudiante: el porcentaje global se calcula sobre sus actividades
 * y el desglose por materia proviene del estado de cada materia del plan.
 */
public record AcademicProgress(Integer studentId, BigDecimal globalPercentage, long completedActivities,
                               long totalActivities, List<PlanSubject> subjects) {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    public AcademicProgress {
        subjects = List.copyOf(subjects);
    }

    public static BigDecimal percentageOf(long completed, long total) {
        if (total <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return BigDecimal.valueOf(completed).multiply(ONE_HUNDRED)
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }
}
