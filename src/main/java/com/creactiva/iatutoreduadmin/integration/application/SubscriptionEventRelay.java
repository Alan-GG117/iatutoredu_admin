package com.creactiva.iatutoreduadmin.integration.application;

import com.creactiva.iatutoreduadmin.finance.domain.SubscriptionActivated;
import com.creactiva.iatutoreduadmin.integration.application.port.out.IntegrationEventPublisher;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEventType;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.Envelope;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.SuscripcionActivadaEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Publica SuscripcionActivada hacia el agente IA cuando se confirma la compra de una membresia. Se ejecuta
 * despues del commit: una compra revertida no genera evento. Si la publicacion falla se registra el error y
 * el evento se pierde (no hay outbox en esta fase); la compra ya confirmada no se ve afectada.
 */
@Component
public class SubscriptionEventRelay {
    private static final Logger LOG = LoggerFactory.getLogger(SubscriptionEventRelay.class);

    private final IntegrationEventPublisher publisher;
    private final Clock clock;

    @Autowired
    public SubscriptionEventRelay(IntegrationEventPublisher publisher) {
        this(publisher, Clock.systemDefaultZone());
    }

    SubscriptionEventRelay(IntegrationEventPublisher publisher, Clock clock) {
        this.publisher = publisher;
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSubscriptionActivated(SubscriptionActivated activated) {
        Envelope<SuscripcionActivadaEvent> event = new Envelope<>(UUID.randomUUID(),
                IntegrationEventType.SUSCRIPCION_ACTIVADA, LocalDateTime.now(clock),
                new SuscripcionActivadaEvent(activated.studentId(), activated.membershipName(),
                        activated.expiresAt()));
        try {
            publisher.publish(event);
        } catch (RuntimeException exception) {
            LOG.error("No se pudo publicar {} {} del estudiante {}", event.type().wireName(), event.eventId(),
                    activated.studentId(), exception);
        }
    }
}
