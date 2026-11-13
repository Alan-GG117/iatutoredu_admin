package com.creactiva.iatutoreduadmin.operations.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Reglas de programacion y cobro de tutorias. */
public final class TutoringRules {
    /** Minimo de 15 minutos por sesion (Plan Maestro, servicio On-Demand). */
    public static final int MIN_DURATION_MINUTES = 15;

    private TutoringRules() { }

    /** Regla inicial del Plan Maestro: precio por minuto x minutos reservados, a dos decimales. */
    public static BigDecimal onDemandAmount(BigDecimal pricePerMinute, int minutes) {
        return pricePerMinute.multiply(BigDecimal.valueOf(minutes)).setScale(2, RoundingMode.HALF_UP);
    }
}
