package com.creactiva.iatutoreduadmin.finance.domain;

import java.time.LocalDateTime;

/**
 * Suscripcion derivada del ultimo pago de membresia: inicia en la fecha del pago y dura
 * {@code Membership.durationDays()} dias. Una compra posterior la reemplaza desde su propia fecha.
 */
public record Subscription(Integer paymentId, Membership membership, LocalDateTime startedAt,
                           LocalDateTime expiresAt) {

    public static Subscription from(Payment payment, Membership membership) {
        return new Subscription(payment.id(), membership, payment.paidAt(),
                payment.paidAt().plusDays(membership.durationDays()));
    }

    /** Vigente desde {@code startedAt} (inclusive) hasta {@code expiresAt} (exclusivo). */
    public boolean isActiveAt(LocalDateTime instant) {
        return !instant.isBefore(startedAt) && instant.isBefore(expiresAt);
    }
}
