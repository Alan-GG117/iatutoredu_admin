package com.creactiva.iatutoreduadmin.finance.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Movimiento inalterable del monedero; toda variacion de saldo queda registrada como uno de ellos.
 * {@code paymentId} es el PAGO que lo origino (abonos confirmados por Stripe) o {@code null} (cargos).
 */
public record WalletMovement(Integer id, Integer walletId, MovementType type, BigDecimal amount,
                             LocalDateTime createdAt, Integer paymentId) {
}
