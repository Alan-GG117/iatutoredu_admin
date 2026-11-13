package com.creactiva.iatutoreduadmin.operations.application.port.out;

import java.math.BigDecimal;

/** Cobertura de una reserva: suscripcion vigente o cargo al monedero (lo resuelve el modulo de finanzas). */
public interface TutoringBillingPort {
    boolean hasActiveSubscription(Integer studentId);

    /** Retiene el importe del monedero; falla con 409 si el saldo es insuficiente. */
    void chargeWallet(Integer studentId, BigDecimal amount);
}
