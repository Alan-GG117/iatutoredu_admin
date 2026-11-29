package com.creactiva.iatutoreduadmin.finance.domain;

/**
 * Metodos de pago. {@code MONEDERO} es un pago descontado de {@code MONEDERO.saldo_actual} y {@code STRIPE} un
 * cobro real con Stripe Checkout. Nunca se reciben ni almacenan datos de tarjeta: Stripe los captura en su pagina.
 */
public enum PaymentMethod {
    /**
     * Historico: recargas simuladas del prototipo, ya retiradas (ningun flujo las crea). Se conserva solo para
     * poder leer los PAGO existentes con este valor en {@code metodo_pago}.
     */
    @Deprecated
    TARJETA_SIMULADA,
    MONEDERO,
    STRIPE
}
