package com.creactiva.iatutoreduadmin.finance.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Movimiento inalterable del monedero; toda variacion de saldo queda registrada como uno de ellos. */
public record WalletMovement(Integer id, Integer walletId, MovementType type, BigDecimal amount,
                             LocalDateTime createdAt) {
}
