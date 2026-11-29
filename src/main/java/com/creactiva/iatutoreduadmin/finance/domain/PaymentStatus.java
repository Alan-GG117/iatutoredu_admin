package com.creactiva.iatutoreduadmin.finance.domain;

/**
 * Estados de PAGO.estado (restriccion CHECK de V3). Los pagos con monedero o recarga simulada nacen
 * {@code COMPLETADO}; los de Stripe nacen {@code PENDIENTE} y solo el webhook firmado los confirma o falla.
 * {@code REEMBOLSADO} queda reservado: los reembolsos automaticos estan fuera de la fase 2.
 */
public enum PaymentStatus {
    PENDIENTE,
    COMPLETADO,
    FALLIDO,
    REEMBOLSADO
}
