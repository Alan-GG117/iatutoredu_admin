package com.creactiva.iatutoreduadmin.finance.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Pago registrado en PAGO. Con {@code membershipId} es la compra de una membresia; sin el es una
 * recarga del monedero.
 */
public record Payment(Integer id, Integer userId, Integer membershipId, BigDecimal amount,
                      PaymentMethod method, LocalDateTime paidAt) {
}
