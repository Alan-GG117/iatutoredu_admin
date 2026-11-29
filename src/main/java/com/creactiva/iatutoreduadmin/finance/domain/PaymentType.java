package com.creactiva.iatutoreduadmin.finance.domain;

/**
 * Proposito de un cobro con la pasarela (metadata {@code tipoPago} de la sesion de Stripe). En PAGO se
 * distingue igual que antes: con {@code id_membresia} es compra de membresia; sin ella, recarga del monedero.
 */
public enum PaymentType {
    RECARGA_MONEDERO,
    MEMBRESIA
}
