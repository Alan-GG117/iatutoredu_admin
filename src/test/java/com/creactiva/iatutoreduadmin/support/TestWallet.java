package com.creactiva.iatutoreduadmin.support;

import com.creactiva.iatutoreduadmin.finance.application.port.out.WalletPort;
import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Da saldo a un monedero en pruebas de integracion que necesitan fondos pero no prueban el cobro (sustituye a la
 * recarga simulada {@code POST /api/v1/finance/wallet/topup}, retirada). Usa la persistencia real: bloquea el
 * monedero y registra el ABONO en una sola transaccion, igual que la confirmacion de un pago de Stripe.
 * El flujo de cobro real (Checkout + webhook) se prueba en {@code StripePaymentsApiIntegrationTest}.
 */
public final class TestWallet {
    private TestWallet() { }

    public static void fund(WalletPort wallets, PlatformTransactionManager transactions, int studentId,
                            String amount) {
        BigDecimal credit = new BigDecimal(amount);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            Wallet updated = wallets.lockWallet(studentId).credit(credit);
            wallets.applyMovement(updated, MovementType.ABONO, credit, LocalDateTime.now());
        });
    }
}
