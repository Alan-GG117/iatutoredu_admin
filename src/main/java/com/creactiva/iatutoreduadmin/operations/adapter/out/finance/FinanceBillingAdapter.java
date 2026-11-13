package com.creactiva.iatutoreduadmin.operations.adapter.out.finance;

import com.creactiva.iatutoreduadmin.finance.application.SubscriptionService;
import com.creactiva.iatutoreduadmin.finance.application.WalletService;
import com.creactiva.iatutoreduadmin.operations.application.port.out.TutoringBillingPort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Conecta la agenda con los casos de uso internos de finanzas (fase 4): suscripcion vigente y cargo al
 * monedero. Ambos participan en la transaccion de la reserva.
 */
@Component
public class FinanceBillingAdapter implements TutoringBillingPort {
    private final SubscriptionService subscriptions;
    private final WalletService wallets;

    public FinanceBillingAdapter(SubscriptionService subscriptions, WalletService wallets) {
        this.subscriptions = subscriptions;
        this.wallets = wallets;
    }

    @Override
    public boolean hasActiveSubscription(Integer studentId) {
        return subscriptions.activeSubscription(studentId).isPresent();
    }

    @Override
    public void chargeWallet(Integer studentId, BigDecimal amount) {
        wallets.charge(studentId, amount);
    }
}
