package com.creactiva.iatutoreduadmin.integration.adapter.in.web;

import com.creactiva.iatutoreduadmin.integration.adapter.contract.EventContracts.InboundEnvelope;
import com.creactiva.iatutoreduadmin.integration.adapter.contract.EventContracts.NivelProgresoActualizadoPayload;
import com.creactiva.iatutoreduadmin.integration.adapter.contract.EventContracts.RiesgoAbandonoDetectadoPayload;
import com.creactiva.iatutoreduadmin.integration.adapter.contract.EventContracts.TutorHumanoSolicitadoPayload;
import com.creactiva.iatutoreduadmin.integration.application.InboundEventService;
import com.creactiva.iatutoreduadmin.integration.domain.EventOutcome;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEventType;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.Envelope;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Entrada de eventos del agente IA mientras no exista broker. Recibe el sobre del contrato, interpreta el
 * contenido segun el tipo, lo valida y lo entrega al caso de uso. Reenviar un evento ya procesado responde
 * 200 con resultado DUPLICADO, sin repetir su efecto.
 */
@RestController
@RequestMapping("/api/v1/internal")
public class InternalEventController {
    private final InboundEventService events;
    private final JsonMapper mapper;
    private final Validator validator;

    public InternalEventController(InboundEventService events, JsonMapper mapper, Validator validator) {
        this.events = events;
        this.mapper = mapper;
        this.validator = validator;
    }

    @PostMapping("/events")
    public EventReceipt receive(@Valid @RequestBody InboundEnvelope envelope) {
        IntegrationEventType type = IntegrationEventType.inboundFromWireName(envelope.type()).orElseThrow(() ->
                new ApiException(HttpStatus.BAD_REQUEST, "Tipo de evento no soportado: " + envelope.type()));
        Object payload = switch (type) {
            case NIVEL_PROGRESO_ACTUALIZADO ->
                    read(envelope.payload(), NivelProgresoActualizadoPayload.class).toEvent();
            case TUTOR_HUMANO_SOLICITADO -> read(envelope.payload(), TutorHumanoSolicitadoPayload.class).toEvent();
            case RIESGO_ABANDONO_DETECTADO ->
                    read(envelope.payload(), RiesgoAbandonoDetectadoPayload.class).toEvent();
            case SUSCRIPCION_ACTIVADA -> throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Tipo de evento no soportado: " + envelope.type());
        };
        EventOutcome outcome = events.handle(new Envelope<>(envelope.eventId(), type, envelope.occurredAt(), payload));
        return new EventReceipt(envelope.eventId(), type.wireName(), outcome);
    }

    private <T> T read(JsonNode node, Class<T> payloadType) {
        if (node == null || !node.isObject()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "payload debe ser un objeto JSON.");
        }
        T payload;
        try {
            payload = mapper.treeToValue(node, payloadType);
        } catch (JacksonException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "payload contiene datos invalidos para el tipo de evento.");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, violations.stream()
                    .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                    .map(violation -> "payload." + violation.getPropertyPath() + ": " + violation.getMessage())
                    .collect(Collectors.joining("; ")));
        }
        return payload;
    }

    public record EventReceipt(UUID eventId, String type, EventOutcome outcome) { }
}
