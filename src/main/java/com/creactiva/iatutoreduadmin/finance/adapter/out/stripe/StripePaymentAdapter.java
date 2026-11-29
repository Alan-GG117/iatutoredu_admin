package com.creactiva.iatutoreduadmin.finance.adapter.out.stripe;

import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort;
import com.stripe.StripeClient;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Adaptador de Stripe: crea sesiones de Checkout (pago unico, moneda {@code mxn}) y verifica la firma
 * HMAC-SHA256 de los webhooks ({@code Stripe-Signature}) con {@link Webhook#constructEvent}. Es la unica clase
 * que usa {@code com.stripe.*}. Sin {@code STRIPE_SECRET_KEY}/URLs o sin {@code STRIPE_WEBHOOK_SECRET} la
 * aplicacion arranca igual y solo la operacion correspondiente responde 503.
 */
@Component
public class StripePaymentAdapter implements PaymentGatewayPort {
    private static final String CHECKOUT_SESSION_EVENT_PREFIX = "checkout.session.";
    private static final String PAID = "paid";

    private final StripeClient client;
    private final String webhookSecret;
    private final String successUrl;
    private final String cancelUrl;

    public StripePaymentAdapter(@Value("${app.stripe.secret-key:}") String secretKey,
                                @Value("${app.stripe.webhook-secret:}") String webhookSecret,
                                @Value("${app.stripe.success-url:}") String successUrl,
                                @Value("${app.stripe.cancel-url:}") String cancelUrl) {
        this.client = isBlank(secretKey) ? null : new StripeClient(secretKey.trim());
        this.webhookSecret = isBlank(webhookSecret) ? null : webhookSecret.trim();
        this.successUrl = successUrl;
        this.cancelUrl = cancelUrl;
    }

    @Override
    public CheckoutSession createCheckoutSession(CheckoutCommand command) {
        if (client == null || isBlank(successUrl) || isBlank(cancelUrl)) {
            throw PaymentGatewayException.notConfigured(
                    "Faltan STRIPE_SECRET_KEY, STRIPE_SUCCESS_URL o STRIPE_CANCEL_URL.");
        }
        try {
            Session session = client.v1().checkout().sessions().create(sessionParams(command));
            return new CheckoutSession(session.getId(), session.getUrl());
        } catch (StripeException exception) {
            throw new PaymentGatewayException("Stripe rechazo la creacion de la sesion: "
                    + exception.getStripeError(), false, exception);
        }
    }

    /** Parametros de la sesion; separado para probarlo sin llamadas de red. */
    SessionCreateParams sessionParams(CheckoutCommand command) {
        long amountMinor = command.amount().movePointRight(2).longValueExact();
        SessionCreateParams.LineItem.PriceData.ProductData product =
                SessionCreateParams.LineItem.PriceData.ProductData.builder().setName(command.description()).build();
        SessionCreateParams.LineItem.PriceData price = SessionCreateParams.LineItem.PriceData.builder()
                .setCurrency(command.currency().toLowerCase(Locale.ROOT))
                .setUnitAmount(amountMinor)
                .setProductData(product)
                .build();
        SessionCreateParams.PaymentIntentData.Builder paymentIntent = SessionCreateParams.PaymentIntentData.builder();
        SessionCreateParams.Builder builder = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .setClientReferenceId(command.clientReferenceId())
                .addLineItem(SessionCreateParams.LineItem.builder().setQuantity(1L).setPriceData(price).build());
        command.metadata().forEach((key, value) -> {
            builder.putMetadata(key, value);
            paymentIntent.putMetadata(key, value);
        });
        return builder.setPaymentIntentData(paymentIntent.build()).build();
    }

    @Override
    public GatewayEvent verifyWebhook(String payload, String signatureHeader) {
        if (webhookSecret == null) {
            throw PaymentGatewayException.notConfigured("Falta STRIPE_WEBHOOK_SECRET.");
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, signatureHeader, webhookSecret);
        } catch (SignatureVerificationException exception) {
            throw new InvalidWebhookSignatureException("Firma de Stripe invalida: " + exception.getMessage(),
                    exception);
        } catch (RuntimeException malformed) {
            // Cuerpo que no es JSON de evento o cabecera sin el formato t=...,v1=...
            throw new InvalidWebhookSignatureException("Webhook de Stripe malformado.", malformed);
        }
        return toGatewayEvent(event);
    }

    static GatewayEvent toGatewayEvent(Event event) {
        if (event.getType() == null || !event.getType().startsWith(CHECKOUT_SESSION_EVENT_PREFIX)) {
            return new GatewayEvent(event.getId(), event.getType(), null, null, false, null, null, null);
        }
        Session session = checkoutSession(event);
        return new GatewayEvent(event.getId(), event.getType(), session.getId(), session.getPaymentIntent(),
                PAID.equals(session.getPaymentStatus()), session.getAmountTotal(), session.getCurrency(),
                session.getMetadata());
    }

    /** Si la version de API del evento difiere de la del SDK, se deserializa igualmente (campos estables). */
    private static Session checkoutSession(Event event) {
        StripeObject object = event.getDataObjectDeserializer().getObject().orElseGet(() -> {
            try {
                return event.getDataObjectDeserializer().deserializeUnsafe();
            } catch (EventDataObjectDeserializationException exception) {
                throw new IllegalStateException("No se pudo leer la sesion del evento " + event.getId(), exception);
            }
        });
        if (!(object instanceof Session session)) {
            throw new IllegalStateException("El evento " + event.getId() + " no contiene una sesion de Checkout.");
        }
        return session;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
