package com.creactiva.iatutoreduadmin.finance.adapter.out.stripe;

import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.CheckoutCommand;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.GatewayEvent;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.InvalidWebhookSignatureException;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.PaymentGatewayException;
import com.stripe.Stripe;
import com.stripe.param.checkout.SessionCreateParams;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verificacion real de firma con {@code Webhook.constructEvent} del SDK (HMAC-SHA256 calculado aqui con un
 * secreto de prueba) y construccion de parametros de Checkout. No hay llamadas de red a Stripe.
 */
class StripePaymentAdapterTest {
    private static final String WEBHOOK_SECRET = "whsec_unit_test_secret";
    private static final String SUCCESS = "https://app.test.invalid/pagos/exito?session_id={CHECKOUT_SESSION_ID}";
    private static final String CANCEL = "https://app.test.invalid/pagos/cancelado";

    private final StripePaymentAdapter adapter =
            new StripePaymentAdapter("sk_test_unit_only", WEBHOOK_SECRET, SUCCESS, CANCEL);

    @Test
    void validSignatureYieldsCheckoutSessionEvent() {
        String payload = completedEvent("evt_test_valid", Stripe.API_VERSION);

        GatewayEvent event = adapter.verifyWebhook(payload, sign(payload, WEBHOOK_SECRET, now()));

        assertThat(event.eventId()).isEqualTo("evt_test_valid");
        assertThat(event.type()).isEqualTo("checkout.session.completed");
        assertThat(event.sessionId()).isEqualTo("cs_test_123");
        assertThat(event.paymentIntentId()).isEqualTo("pi_test_123");
        assertThat(event.paid()).isTrue();
        assertThat(event.amountMinor()).isEqualTo(25000L);
        assertThat(event.currency()).isEqualTo("mxn");
        assertThat(event.metadata()).containsEntry("tipoPago", "RECARGA_MONEDERO").containsEntry("userId", "7");
    }

    @Test
    void eventFromOtherApiVersionIsStillRead() {
        String payload = completedEvent("evt_test_old_version", "2020-08-27");

        GatewayEvent event = adapter.verifyWebhook(payload, sign(payload, WEBHOOK_SECRET, now()));

        assertThat(event.sessionId()).isEqualTo("cs_test_123");
        assertThat(event.amountMinor()).isEqualTo(25000L);
    }

    @Test
    void nonCheckoutEventsCarryNoSession() {
        String payload = """
                {"id":"evt_test_other","object":"event","type":"customer.created","api_version":"%s",
                 "data":{"object":{"id":"cus_1","object":"customer"}}}""".formatted(Stripe.API_VERSION);

        GatewayEvent event = adapter.verifyWebhook(payload, sign(payload, WEBHOOK_SECRET, now()));

        assertThat(event.type()).isEqualTo("customer.created");
        assertThat(event.sessionId()).isNull();
        assertThat(event.paid()).isFalse();
    }

    @Test
    void invalidMissingOrExpiredSignaturesAreRejected() {
        String payload = completedEvent("evt_test_invalid", Stripe.API_VERSION);
        long now = now();

        assertRejected(payload, sign(payload, "whsec_otro_secreto", now));
        assertRejected(payload, sign(payload, WEBHOOK_SECRET, now).replace("v1=", "v1=0"));
        assertRejected(payload.replace("25000", "99999"), sign(payload, WEBHOOK_SECRET, now));
        assertRejected(payload, sign(payload, WEBHOOK_SECRET, now - 3600));
        assertRejected(payload, "sin-formato");
        assertRejected(payload, "");
        assertRejected(payload, null);
        assertRejected("no es json", sign("no es json", WEBHOOK_SECRET, now));
    }

    @Test
    void missingConfigurationIsReportedAsNotConfigured() {
        StripePaymentAdapter unconfigured = new StripePaymentAdapter("", "", SUCCESS, CANCEL);

        assertThatThrownBy(() -> unconfigured.verifyWebhook("{}", "t=1,v1=abc"))
                .isInstanceOf(PaymentGatewayException.class)
                .satisfies(e -> assertThat(((PaymentGatewayException) e).isNotConfigured()).isTrue());
        assertThatThrownBy(() -> unconfigured.createCheckoutSession(command()))
                .isInstanceOf(PaymentGatewayException.class)
                .satisfies(e -> assertThat(((PaymentGatewayException) e).isNotConfigured()).isTrue());
    }

    @Test
    void checkoutParamsUseMxnMinorUnitsUrlsAndMetadata() {
        SessionCreateParams params = adapter.sessionParams(command());

        assertThat(params.getMode()).isEqualTo(SessionCreateParams.Mode.PAYMENT);
        assertThat(params.getSuccessUrl()).isEqualTo(SUCCESS);
        assertThat(params.getCancelUrl()).isEqualTo(CANCEL);
        assertThat(params.getClientReferenceId()).isEqualTo("7");
        SessionCreateParams.LineItem item = params.getLineItems().getFirst();
        assertThat(item.getQuantity()).isEqualTo(1L);
        assertThat(item.getPriceData().getCurrency()).isEqualTo("mxn");
        assertThat(item.getPriceData().getUnitAmount()).isEqualTo(25050L);
        assertThat(item.getPriceData().getProductData().getName()).isEqualTo("Recarga de monedero");
        assertThat(params.getMetadata()).containsEntry("userId", "7").containsEntry("studentId", "3")
                .containsEntry("tipoPago", "RECARGA_MONEDERO");
        assertThat(params.getPaymentIntentData().getMetadata()).isEqualTo(params.getMetadata());
    }

    private void assertRejected(String payload, String signature) {
        assertThatThrownBy(() -> adapter.verifyWebhook(payload, signature))
                .isInstanceOf(InvalidWebhookSignatureException.class);
    }

    private static CheckoutCommand command() {
        return new CheckoutCommand(new BigDecimal("250.50"), "MXN", "Recarga de monedero", "7",
                Map.of("userId", "7", "studentId", "3", "tipoPago", "RECARGA_MONEDERO"));
    }

    private static String completedEvent(String eventId, String apiVersion) {
        return """
                {"id":"%s","object":"event","type":"checkout.session.completed","api_version":"%s",
                 "data":{"object":{"id":"cs_test_123","object":"checkout.session","payment_intent":"pi_test_123",
                 "payment_status":"paid","status":"complete","amount_total":25000,"currency":"mxn",
                 "metadata":{"userId":"7","studentId":"3","tipoPago":"RECARGA_MONEDERO"}}}}"""
                .formatted(eventId, apiVersion);
    }

    private static long now() {
        return Instant.now().getEpochSecond();
    }

    /** Mismo esquema que Stripe: {@code t=<ts>,v1=hex(HMAC_SHA256(secret, "<ts>.<payload>"))}. */
    private static String sign(String payload, String secret, long timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
