package com.creactiva.iatutoreduadmin.integration.adapter.out.log;

import com.creactiva.iatutoreduadmin.integration.adapter.contract.EventContracts.OutboundEnvelope;
import com.creactiva.iatutoreduadmin.integration.adapter.contract.EventContracts.SuscripcionActivadaPayload;
import com.creactiva.iatutoreduadmin.integration.application.port.out.IntegrationEventPublisher;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.Envelope;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.SuscripcionActivadaEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publicador del prototipo: serializa el evento con el formato del contrato y lo registra en el log. No hay
 * broker; un adaptador de RabbitMQ reemplazara a este implementando el mismo puerto.
 */
@Component
public class LoggingEventPublisher implements IntegrationEventPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(LoggingEventPublisher.class);

    private final JsonMapper mapper;

    public LoggingEventPublisher(JsonMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void publish(Envelope<?> event) {
        LOG.info("Evento de integracion publicado (sin broker): {}", mapper.writeValueAsString(toWire(event)));
    }

    /** Formato JSON del evento tal como lo recibiria el agente. */
    public OutboundEnvelope toWire(Envelope<?> event) {
        Object payload = event.payload() instanceof SuscripcionActivadaEvent activated
                ? SuscripcionActivadaPayload.from(activated)
                : event.payload();
        return new OutboundEnvelope(event.eventId(), event.type().wireName(), event.occurredAt(), payload);
    }
}
