package com.creactiva.iatutoreduadmin.finance.domain;

/**
 * Metodos de pago del prototipo. No hay pasarela real: {@code TARJETA_SIMULADA} representa una recarga
 * aprobada sin cobro y {@code MONEDERO} un pago descontado de {@code MONEDERO.saldo_actual}.
 * Nunca se reciben ni almacenan datos de tarjeta.
 */
public enum PaymentMethod {
    TARJETA_SIMULADA,
    MONEDERO
}
