package com.creactiva.iatutoreduadmin.finance.adapter.in.web;

import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.WebhookResponse;
import com.creactiva.iatutoreduadmin.finance.application.PaymentWebhookService;
import com.creactiva.iatutoreduadmin.shared.security.UserApiSecurityConfiguration;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Webhook de Stripe. Publico (sin JWT): su autenticidad la prueba la firma {@value #SIGNATURE_HEADER}, que se
 * verifica sobre el cuerpo crudo. Por eso el cuerpo se recibe como bytes y se decodifica en UTF-8 sin pasar por
 * ningun conversor JSON: cualquier re-serializacion invalidaria la firma. Firma ausente o invalida: 400.
 */
@RestController
public class StripeWebhookController {
    static final String SIGNATURE_HEADER = "Stripe-Signature";

    private final PaymentWebhookService webhooks;

    public StripeWebhookController(PaymentWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping(UserApiSecurityConfiguration.STRIPE_WEBHOOK_PATH)
    public WebhookResponse receive(@RequestBody(required = false) byte[] body,
                                   @RequestHeader(value = SIGNATURE_HEADER, required = false) String signature) {
        String payload = body == null ? null : new String(body, StandardCharsets.UTF_8);
        return new WebhookResponse(true, webhooks.handle(payload, signature));
    }
}
