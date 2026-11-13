package com.creactiva.iatutoreduadmin.integration.adapter.contract;

import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.NivelProgresoActualizadoEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.RiesgoAbandonoDetectadoEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.SuscripcionActivadaEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.TutorHumanoSolicitadoEvent;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Formato JSON del contrato con el agente IA. El sobre usa camelCase como el resto de la API; el contenido
 * de cada evento usa los nombres en snake_case definidos en el flujo de trabajo (id_estudiante, ...).
 * Los campos desconocidos se ignoran para tolerar versiones nuevas del agente.
 */
public final class EventContracts {
    private EventContracts() { }

    /** Sobre de un evento entrante; {@code payload} se interpreta segun {@code type}. */
    public record InboundEnvelope(@NotNull UUID eventId, @NotBlank String type, @NotNull LocalDateTime occurredAt,
                                  @NotNull JsonNode payload) { }

    /** Sobre de un evento saliente. */
    public record OutboundEnvelope(UUID eventId, String type, LocalDateTime occurredAt, Object payload) { }

    public record NivelProgresoActualizadoPayload(
            @JsonProperty("id_estudiante") @NotNull Integer idEstudiante,
            @JsonProperty("id_materia") @NotNull Integer idMateria,
            @JsonProperty("nuevo_porcentaje") @NotNull @DecimalMin("0") @DecimalMax("100")
            @Digits(integer = 3, fraction = 2) BigDecimal nuevoPorcentaje) {
        public NivelProgresoActualizadoEvent toEvent() {
            return new NivelProgresoActualizadoEvent(idEstudiante, idMateria, nuevoPorcentaje);
        }
    }

    public record TutorHumanoSolicitadoPayload(
            @JsonProperty("id_estudiante") @NotNull Integer idEstudiante,
            @JsonProperty("motivo") @NotBlank @Size(max = 2000) String motivo,
            /* Opcional; se recorta para caber en la descripcion del ticket. */
            @JsonProperty("contexto_conversacion") String contextoConversacion) {
        public TutorHumanoSolicitadoEvent toEvent() {
            return new TutorHumanoSolicitadoEvent(idEstudiante, motivo, contextoConversacion);
        }
    }

    public record RiesgoAbandonoDetectadoPayload(
            @JsonProperty("id_estudiante") @NotNull Integer idEstudiante,
            @JsonProperty("dias_inactivo") @NotNull @Positive Integer diasInactivo) {
        public RiesgoAbandonoDetectadoEvent toEvent() {
            return new RiesgoAbandonoDetectadoEvent(idEstudiante, diasInactivo);
        }
    }

    public record SuscripcionActivadaPayload(
            @JsonProperty("id_estudiante") Integer idEstudiante,
            @JsonProperty("tipo_membresia") String tipoMembresia,
            @JsonProperty("fecha_vigencia") LocalDateTime fechaVigencia) {
        public static SuscripcionActivadaPayload from(SuscripcionActivadaEvent event) {
            return new SuscripcionActivadaPayload(event.idEstudiante(), event.tipoMembresia(), event.fechaVigencia());
        }
    }
}
