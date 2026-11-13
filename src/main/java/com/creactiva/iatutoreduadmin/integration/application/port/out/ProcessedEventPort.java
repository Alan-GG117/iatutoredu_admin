package com.creactiva.iatutoreduadmin.integration.application.port.out;

import com.creactiva.iatutoreduadmin.integration.domain.EventOutcome;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEventType;

import java.time.LocalDateTime;
import java.util.UUID;

/** Registro de eventos entrantes ya procesados (EVENTO_PROCESADO) para garantizar idempotencia. */
public interface ProcessedEventPort {
    boolean exists(UUID eventId);

    /** Inserta el registro; falla con conflicto si otro proceso registro el mismo eventId en paralelo. */
    void record(UUID eventId, IntegrationEventType type, EventOutcome outcome, LocalDateTime receivedAt);
}
