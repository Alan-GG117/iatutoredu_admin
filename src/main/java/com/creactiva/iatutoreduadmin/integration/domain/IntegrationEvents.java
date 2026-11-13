package com.creactiva.iatutoreduadmin.integration.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Eventos de integracion con el agente IA, como records inmutables sin dependencias de frameworks. */
public final class IntegrationEvents {
    private IntegrationEvents() { }

    /** Sobre comun: identificador unico (idempotencia), tipo, fecha de ocurrencia y contenido. */
    public record Envelope<T>(UUID eventId, IntegrationEventType type, LocalDateTime occurredAt, T payload) { }

    /** Publicado por el servicio administrativo al comprar una membresia. */
    public record SuscripcionActivadaEvent(Integer idEstudiante, String tipoMembresia, LocalDateTime fechaVigencia) { }

    /** Publicado por el agente: avance de una materia, de 0 a 100. */
    public record NivelProgresoActualizadoEvent(Integer idEstudiante, Integer idMateria, BigDecimal nuevoPorcentaje) { }

    /** Publicado por el agente: el estudiante necesita atencion humana (RF-28). */
    public record TutorHumanoSolicitadoEvent(Integer idEstudiante, String motivo, String contextoConversacion) { }

    /** Publicado por el agente: dias consecutivos sin actividad del estudiante. */
    public record RiesgoAbandonoDetectadoEvent(Integer idEstudiante, Integer diasInactivo) { }
}
