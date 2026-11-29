package com.creactiva.iatutoreduadmin.finance.application.port.out;

import java.time.LocalDateTime;

/**
 * Registro de eventos de la pasarela ya procesados (tabla compartida EVENTO_PROCESADO, PK {@code id_evento})
 * para que un reintento del mismo webhook nunca repita efectos financieros.
 */
public interface ProcessedGatewayEventPort {
    boolean exists(String eventId);

    /**
     * Inserta el registro. Si otro proceso ya registro el mismo eventId falla por llave primaria
     * ({@code DataIntegrityViolationException}) y la transaccion que lo invoca se revierte.
     */
    void record(String eventId, String type, String outcome, LocalDateTime receivedAt);
}
