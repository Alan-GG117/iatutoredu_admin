package com.creactiva.iatutoreduadmin.finance.domain;

import java.math.BigDecimal;

/**
 * Monedero de un estudiante (tabla MONEDERO). Es inmutable: abonar o cargar devuelve un nuevo estado
 * y quien lo usa debe registrar el movimiento correspondiente en la misma transaccion.
 */
public record Wallet(Integer id, Integer studentId, BigDecimal balance) {
    /** Maximo representable por DECIMAL(10, 2). */
    public static final BigDecimal MAX_BALANCE = new BigDecimal("99999999.99");
    private static final int SCALE = 2;

    public Wallet {
        balance = balance.setScale(SCALE);
    }

    public boolean canCredit(BigDecimal amount) {
        return isValidAmount(amount) && balance.add(amount).compareTo(MAX_BALANCE) <= 0;
    }

    public boolean canDebit(BigDecimal amount) {
        return isValidAmount(amount) && balance.compareTo(amount) >= 0;
    }

    public Wallet credit(BigDecimal amount) {
        if (!canCredit(amount)) {
            throw new IllegalArgumentException("Abono invalido para el monedero.");
        }
        return new Wallet(id, studentId, balance.add(amount));
    }

    public Wallet debit(BigDecimal amount) {
        if (!canDebit(amount)) {
            throw new IllegalArgumentException("Cargo invalido para el monedero.");
        }
        return new Wallet(id, studentId, balance.subtract(amount));
    }

    /** Monto estrictamente positivo y con a lo mas dos decimales. */
    public static boolean isValidAmount(BigDecimal amount) {
        return amount != null && amount.signum() > 0 && amount.stripTrailingZeros().scale() <= SCALE;
    }
}
