package com.creactiva.iatutoreduadmin.finance.application.port.out;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Pasarela de pagos externa (Stripe Checkout en {@code finance/adapter/out/stripe}). Los casos de uso solo
 * conocen estos tipos; ninguna clase de {@code com.stripe.*} cruza este puerto.
 */
public interface PaymentGatewayPort {

    /**
     * Crea una sesion de pago alojada por la pasarela por un unico concepto.
     *
     * @throws PaymentGatewayException si la pasarela no esta configurada o rechaza la solicitud
     */
    CheckoutSession createCheckoutSession(CheckoutCommand command);

    /**
     * Verifica criptograficamente la firma del webhook sobre el cuerpo crudo y lo interpreta.
     *
     * @throws InvalidWebhookSignatureException si la firma falta, no coincide, expiro o el cuerpo es invalido
     * @throws PaymentGatewayException si falta el secreto de firma
     */
    GatewayEvent verifyWebhook(String payload, String signatureHeader);

    /**
     * Cobro a solicitar. {@code amount} esta en unidades de la moneda (ej. 250.00 MXN) y siempre lo calcula el
     * backend. {@code metadata} viaja a la sesion y al PaymentIntent para trazabilidad.
     */
    record CheckoutCommand(BigDecimal amount, String currency, String description, String clientReferenceId,
                           Map<String, String> metadata) {
        public CheckoutCommand {
            metadata = Map.copyOf(metadata);
        }
    }

    /** Sesion creada: el frontend redirige a {@code checkoutUrl}. */
    record CheckoutSession(String sessionId, String checkoutUrl) { }

    /**
     * Evento verificado. Para eventos de sesion de Checkout trae sus datos; para otros tipos, {@code sessionId}
     * es {@code null}. {@code amountMinor} esta en la unidad minima de la moneda (centavos).
     */
    record GatewayEvent(String eventId, String type, String sessionId, String paymentIntentId, boolean paid,
                        Long amountMinor, String currency, Map<String, String> metadata) {
        public GatewayEvent {
            metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
        }
    }

    /** Falla de comunicacion o configuracion con la pasarela. */
    class PaymentGatewayException extends RuntimeException {
        private final boolean notConfigured;

        public PaymentGatewayException(String message, boolean notConfigured, Throwable cause) {
            super(message, cause);
            this.notConfigured = notConfigured;
        }

        public static PaymentGatewayException notConfigured(String message) {
            return new PaymentGatewayException(message, true, null);
        }

        public boolean isNotConfigured() {
            return notConfigured;
        }
    }

    /** El webhook no proviene de la pasarela (firma ausente o invalida) o su cuerpo no es interpretable. */
    class InvalidWebhookSignatureException extends RuntimeException {
        public InvalidWebhookSignatureException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
