package com.creactiva.iatutoreduadmin.operations.application;

import com.creactiva.iatutoreduadmin.operations.domain.TutoringRules;

import java.math.BigDecimal;

/**
 * Parametros de tutorias configurados en el entorno. El precio por minuto sigue pendiente en el Plan
 * Maestro ("$?? MXN"), por eso no tiene valor por omision.
 */
public record TutoringSettings(BigDecimal pricePerMinute, int maxDurationMinutes) {
    public TutoringSettings {
        if (pricePerMinute == null || pricePerMinute.signum() <= 0 || pricePerMinute.scale() > 2) {
            throw new IllegalStateException(
                    "TUTORING_PRICE_PER_MINUTE debe ser mayor que 0 y tener como maximo dos decimales.");
        }
        if (maxDurationMinutes < TutoringRules.MIN_DURATION_MINUTES) {
            throw new IllegalStateException("La duracion maxima de una tutoria no puede ser menor al minimo de 15 minutos.");
        }
    }
}
