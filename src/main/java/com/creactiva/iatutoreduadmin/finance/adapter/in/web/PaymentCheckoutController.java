package com.creactiva.iatutoreduadmin.finance.adapter.in.web;

import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceRequests.MembershipCheckoutRequest;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceRequests.WalletCheckoutRequest;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.CheckoutResponse;
import com.creactiva.iatutoreduadmin.finance.application.CheckoutService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Inicio de cobros con Stripe Checkout para el estudiante autenticado (JWT de Auth0). Solo crean la sesion y el
 * PAGO PENDIENTE; el abono o la activacion ocurren al recibir el webhook firmado.
 */
@RestController
@RequestMapping("/api/v1/payments/checkout")
public class PaymentCheckoutController {
    private final CheckoutService checkout;

    public PaymentCheckoutController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    @PostMapping("/wallet")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutResponse wallet(@Valid @RequestBody WalletCheckoutRequest request, Authentication authentication) {
        return CheckoutResponse.from(checkout.startWalletTopUp(CurrentUser.from(authentication), request.amount()));
    }

    @PostMapping("/membership")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutResponse membership(@Valid @RequestBody MembershipCheckoutRequest request,
                                       Authentication authentication) {
        return CheckoutResponse.from(checkout.startMembershipPurchase(CurrentUser.from(authentication),
                request.membershipId()));
    }
}
