package com.creactiva.iatutoreduadmin.integration.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * Eventos del contrato con el agente IA (documento de diseno, seccion 4). El servicio administrativo publica
 * SuscripcionActivada y consume los demas. PreguntaRespondida no forma parte de esta fase.
 */
public enum IntegrationEventType {
    SUSCRIPCION_ACTIVADA("SuscripcionActivada", Direction.OUTBOUND),
    NIVEL_PROGRESO_ACTUALIZADO("NivelProgresoActualizado", Direction.INBOUND),
    TUTOR_HUMANO_SOLICITADO("TutorHumanoSolicitado", Direction.INBOUND),
    RIESGO_ABANDONO_DETECTADO("RiesgoAbandonoDetectado", Direction.INBOUND);

    public enum Direction { INBOUND, OUTBOUND }

    private final String wireName;
    private final Direction direction;

    IntegrationEventType(String wireName, Direction direction) {
        this.wireName = wireName;
        this.direction = direction;
    }

    /** Nombre del evento en el contrato (campo {@code type} del sobre). */
    public String wireName() {
        return wireName;
    }

    public Direction direction() {
        return direction;
    }

    public static Optional<IntegrationEventType> inboundFromWireName(String name) {
        return Arrays.stream(values())
                .filter(type -> type.direction == Direction.INBOUND && type.wireName.equals(name))
                .findFirst();
    }
}
