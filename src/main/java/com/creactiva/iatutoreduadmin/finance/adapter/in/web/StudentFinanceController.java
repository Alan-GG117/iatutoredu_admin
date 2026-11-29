package com.creactiva.iatutoreduadmin.finance.adapter.in.web;

import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.MySubscriptionResponse;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.MyWalletResponse;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.PaymentResponse;
import com.creactiva.iatutoreduadmin.finance.application.PaymentService;
import com.creactiva.iatutoreduadmin.finance.application.SubscriptionService;
import com.creactiva.iatutoreduadmin.finance.application.WalletService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Consultas financieras del estudiante autenticado. El estudiante se resuelve exclusivamente a partir del
 * {@code sub} del JWT de Auth0 ({@link CurrentUser}); ningun endpoint recibe {@code studentId}, por lo que no es
 * posible consultar datos ajenos. Usuario sin sincronizar o sin perfil de ESTUDIANTE: 403.
 */
@RestController
@RequestMapping("/api/v1/finance/me")
@PreAuthorize("hasRole('ESTUDIANTE')")
public class StudentFinanceController {
    private final WalletService wallets;
    private final PaymentService payments;
    private final SubscriptionService subscriptions;

    public StudentFinanceController(WalletService wallets, PaymentService payments,
                                    SubscriptionService subscriptions) {
        this.wallets = wallets;
        this.payments = payments;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/wallet")
    public MyWalletResponse wallet(Authentication authentication) {
        return MyWalletResponse.from(wallets.myWallet(CurrentUser.from(authentication)));
    }

    @GetMapping("/payments")
    public List<PaymentResponse> payments(Authentication authentication) {
        return payments.myHistory(CurrentUser.from(authentication)).stream().map(PaymentResponse::from).toList();
    }

    @GetMapping("/subscription")
    public MySubscriptionResponse subscription(Authentication authentication) {
        return MySubscriptionResponse.from(subscriptions.mine(CurrentUser.from(authentication)));
    }
}
