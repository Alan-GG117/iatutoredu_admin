package com.creactiva.iatutoreduadmin.finance.application.port.out;

import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import com.creactiva.iatutoreduadmin.finance.domain.WalletMovement;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface WalletPort {
    Optional<Wallet> findByStudentId(Integer studentId);

    /** Crea el monedero con saldo 0 si no existe. */
    Wallet ensureWallet(Integer studentId);

    /**
     * Obtiene (creandolo si falta) el monedero con bloqueo de escritura hasta el fin de la transaccion,
     * para serializar las variaciones de saldo concurrentes.
     */
    Wallet lockWallet(Integer studentId);

    /** Persiste el nuevo saldo y registra el movimiento que lo justifica. */
    WalletMovement applyMovement(Wallet updated, MovementType type, BigDecimal amount, LocalDateTime at);

    /**
     * Igual que {@link #applyMovement(Wallet, MovementType, BigDecimal, LocalDateTime)}, enlazando el movimiento
     * al PAGO que lo origina (MOVIMIENTO_MONEDERO.id_pago, unico: un pago abona a lo mas una vez).
     */
    WalletMovement applyMovement(Wallet updated, MovementType type, BigDecimal amount, LocalDateTime at,
                                 Integer paymentId);

    List<WalletMovement> findMovements(Integer walletId);
}
