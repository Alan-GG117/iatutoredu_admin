package com.creactiva.iatutoreduadmin.finance.application.port.out;

import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentPort {
    /** Registra un pago inmediato, ya {@code COMPLETADO} (compra con saldo del monedero). */
    Payment record(Integer userId, Integer membershipId, BigDecimal amount, PaymentMethod method,
                   LocalDateTime paidAt);

    /** Pagos del usuario, del mas reciente al mas antiguo (cualquier estado). */
    List<Payment> findByUserId(Integer userId);

    /** Ultimo pago COMPLETADO con membresia del usuario; define la suscripcion vigente. */
    Optional<Payment> findLatestMembershipPayment(Integer userId);

    // --- Pagos con pasarela (fase 2: Stripe Checkout) ---

    /** Registra un pago {@code PENDIENTE} asociado a la sesion de la pasarela; aun no tiene efectos. */
    Payment recordPending(Integer userId, Integer membershipId, BigDecimal amount, String currency,
                          PaymentMethod method, LocalDateTime createdAt, String gatewaySessionId);

    /**
     * Obtiene el pago de la sesion con bloqueo de escritura hasta el fin de la transaccion, para que dos
     * webhooks concurrentes de la misma sesion se serialicen.
     */
    Optional<Payment> lockByGatewaySessionId(String gatewaySessionId);

    /** PENDIENTE a COMPLETADO; {@code paidAt} pasa a ser la fecha del pago. */
    Payment markCompleted(Integer paymentId, String gatewayPaymentId, LocalDateTime paidAt);

    /** PENDIENTE a FALLIDO, sin efectos sobre saldo ni suscripcion. */
    Payment markFailed(Integer paymentId);
}
