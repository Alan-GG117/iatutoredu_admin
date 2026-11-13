package com.creactiva.iatutoreduadmin.finance.adapter.in.web;

import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceRequests.SubscriptionRequest;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceRequests.TopUpRequest;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.PaymentResponse;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.SubscriptionResponse;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.WalletResponse;
import com.creactiva.iatutoreduadmin.finance.application.PaymentService;
import com.creactiva.iatutoreduadmin.finance.application.SubscriptionService;
import com.creactiva.iatutoreduadmin.finance.application.WalletService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Monedero, suscripciones y pagos. {@code studentId} es ESTUDIANTE.id_estudiante. */
@RestController
@RequestMapping("/api/v1/finance")
public class FinanceController {
    private final WalletService wallets;
    private final SubscriptionService subscriptions;
    private final PaymentService payments;

    public FinanceController(WalletService wallets, SubscriptionService subscriptions, PaymentService payments) {
        this.wallets = wallets;
        this.subscriptions = subscriptions;
        this.payments = payments;
    }

    @GetMapping("/wallet/{studentId}")
    public WalletResponse wallet(@PathVariable Integer studentId, Authentication authentication) {
        return WalletResponse.from(wallets.wallet(CurrentUser.from(authentication), studentId));
    }

    /** Recarga simulada del monedero del estudiante autenticado. */
    @PostMapping("/wallet/topup")
    @ResponseStatus(HttpStatus.CREATED)
    public WalletResponse topUp(@Valid @RequestBody TopUpRequest request, Authentication authentication) {
        return WalletResponse.from(wallets.topUp(CurrentUser.from(authentication), request.amount()));
    }

    @GetMapping("/subscriptions/{studentId}")
    public SubscriptionResponse subscription(@PathVariable Integer studentId, Authentication authentication) {
        return SubscriptionResponse.from(subscriptions.current(CurrentUser.from(authentication), studentId));
    }

    /** Compra una membresia con saldo del monedero; reemplaza la suscripcion vigente desde hoy. */
    @PostMapping("/subscriptions/{studentId}")
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriptionResponse purchase(@PathVariable Integer studentId,
                                         @Valid @RequestBody SubscriptionRequest request,
                                         Authentication authentication) {
        return SubscriptionResponse.from(subscriptions.purchase(CurrentUser.from(authentication), studentId,
                request.membershipId()));
    }

    @GetMapping("/payments/{studentId}")
    public List<PaymentResponse> payments(@PathVariable Integer studentId, Authentication authentication) {
        return payments.history(CurrentUser.from(authentication), studentId).stream()
                .map(PaymentResponse::from).toList();
    }
}
