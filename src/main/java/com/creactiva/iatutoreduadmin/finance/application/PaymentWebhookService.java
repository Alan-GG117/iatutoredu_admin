package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.GatewayEvent;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.InvalidWebhookSignatureException;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.PaymentGatewayException;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Entrada de webhooks de la pasarela. Sin transaccion propia a proposito: verifica la firma antes de tocar la
 * base y, si la transaccion de {@link PaymentConfirmationService} se revierte porque otra peticion registro el
 * mismo evento en paralelo, lo reporta como DUPLICADO (200) en lugar de un error que provocaria reintentos.
 */
@Service
public class PaymentWebhookService {
    private static final Logger LOG = LoggerFactory.getLogger(PaymentWebhookService.class);

    private final PaymentGatewayPort gateway;
    private final PaymentConfirmationService confirmations;

    public PaymentWebhookService(PaymentGatewayPort gateway, PaymentConfirmationService confirmations) {
        this.gateway = gateway;
        this.confirmations = confirmations;
    }

    public WebhookOutcome handle(String payload, String signatureHeader) {
        GatewayEvent event = verify(payload, signatureHeader);
        try {
            WebhookOutcome outcome = confirmations.apply(event);
            LOG.info("Webhook {} ({}): {}", event.eventId(), event.type(), outcome);
            return outcome;
        } catch (DataIntegrityViolationException concurrentDuplicate) {
            LOG.info("Webhook {} ({}) registrado en paralelo por otra peticion: DUPLICADO",
                    event.eventId(), event.type());
            return WebhookOutcome.DUPLICADO;
        }
    }

    private GatewayEvent verify(String payload, String signatureHeader) {
        if (payload == null || payload.isBlank() || signatureHeader == null || signatureHeader.isBlank()) {
            throw invalidSignature();
        }
        try {
            return gateway.verifyWebhook(payload, signatureHeader);
        } catch (InvalidWebhookSignatureException exception) {
            LOG.warn("Webhook rechazado: {}", exception.getMessage());
            throw invalidSignature();
        } catch (PaymentGatewayException exception) {
            LOG.error("Webhook recibido sin STRIPE_WEBHOOK_SECRET configurado");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "La pasarela de pagos no esta configurada.");
        }
    }

    private static ApiException invalidSignature() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Firma del webhook ausente o invalida.");
    }
}
