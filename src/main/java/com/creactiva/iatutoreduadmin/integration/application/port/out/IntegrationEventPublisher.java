package com.creactiva.iatutoreduadmin.integration.application.port.out;

import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.Envelope;

/**
 * Salida de eventos hacia el agente IA. En el prototipo el adaptador solo registra el mensaje; un adaptador
 * de RabbitMQ lo sustituira sin cambiar los casos de uso.
 */
public interface IntegrationEventPublisher {
    void publish(Envelope<?> event);
}
