package com.creactiva.iatutoreduadmin.finance.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Pago registrado en PAGO. Con {@code membershipId} es la compra de una membresia; sin el es una
 * recarga del monedero. Solo un pago {@code COMPLETADO} tiene efectos (saldo o suscripcion).
 */
public record Payment(Integer id, Integer userId, Integer membershipId, BigDecimal amount,
                      PaymentMethod method, LocalDateTime paidAt, PaymentStatus status, String currency) {
    /** Moneda de todos los cobros del prototipo (PAGO.moneda). */
    public static final String DEFAULT_CURRENCY = "MXN";

    /** Pago inmediato (monedero o recarga simulada): nace completado y en la moneda por defecto. */
    public Payment(Integer id, Integer userId, Integer membershipId, BigDecimal amount, PaymentMethod method,
                   LocalDateTime paidAt) {
        this(id, userId, membershipId, amount, method, paidAt, PaymentStatus.COMPLETADO, DEFAULT_CURRENCY);
    }

    public PaymentType type() {
        return membershipId == null ? PaymentType.RECARGA_MONEDERO : PaymentType.MEMBRESIA;
    }

    public boolean isPending() {
        return status == PaymentStatus.PENDIENTE;
    }
}
