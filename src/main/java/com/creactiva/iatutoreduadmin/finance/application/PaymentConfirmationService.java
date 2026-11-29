package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.FinanceStudentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.MembershipPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.GatewayEvent;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.ProcessedGatewayEventPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.WalletPort;
import com.creactiva.iatutoreduadmin.finance.domain.Membership;
import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.Subscription;
import com.creactiva.iatutoreduadmin.finance.domain.SubscriptionActivated;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

/**
 * Paso 2 del cobro con pasarela: aplica un evento ya verificado en una sola transaccion.
 * <ol>
 *   <li>Si su id ya esta en EVENTO_PROCESADO no hace nada (DUPLICADO).</li>
 *   <li>Bloquea el PAGO de la sesion; solo un pago {@code PENDIENTE} cambia de estado (transicion atomica).</li>
 *   <li>Pago confirmado: PAGO a COMPLETADO y, segun su tipo, abono al MONEDERO con su MOVIMIENTO_MONEDERO
 *       (enlazado por {@code id_pago}) o activacion de la suscripcion.</li>
 *   <li>Registra el id del evento. Un registro concurrente del mismo id falla por llave primaria y revierte
 *       todo lo anterior, de modo que el saldo nunca se abona dos veces.</li>
 * </ol>
 */
@Service
public class PaymentConfirmationService {
    public static final String SESSION_COMPLETED = "checkout.session.completed";
    public static final String SESSION_ASYNC_SUCCEEDED = "checkout.session.async_payment_succeeded";
    public static final String SESSION_ASYNC_FAILED = "checkout.session.async_payment_failed";
    public static final String SESSION_EXPIRED = "checkout.session.expired";
    private static final Set<String> SUCCESS_TYPES = Set.of(SESSION_COMPLETED, SESSION_ASYNC_SUCCEEDED);
    private static final Set<String> FAILURE_TYPES = Set.of(SESSION_ASYNC_FAILED, SESSION_EXPIRED);
    private static final Logger LOG = LoggerFactory.getLogger(PaymentConfirmationService.class);

    private final ProcessedGatewayEventPort processedEvents;
    private final PaymentPort payments;
    private final WalletPort wallets;
    private final FinanceStudentPort students;
    private final MembershipPort memberships;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Autowired
    public PaymentConfirmationService(ProcessedGatewayEventPort processedEvents, PaymentPort payments,
                                      WalletPort wallets, FinanceStudentPort students, MembershipPort memberships,
                                      ApplicationEventPublisher events) {
        this(processedEvents, payments, wallets, students, memberships, events, Clock.systemDefaultZone());
    }

    PaymentConfirmationService(ProcessedGatewayEventPort processedEvents, PaymentPort payments, WalletPort wallets,
                               FinanceStudentPort students, MembershipPort memberships,
                               ApplicationEventPublisher events, Clock clock) {
        this.processedEvents = processedEvents;
        this.payments = payments;
        this.wallets = wallets;
        this.students = students;
        this.memberships = memberships;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public WebhookOutcome apply(GatewayEvent event) {
        if (processedEvents.exists(event.eventId())) {
            return WebhookOutcome.DUPLICADO;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        WebhookOutcome outcome;
        if (SUCCESS_TYPES.contains(event.type())) {
            outcome = confirm(event, now);
        } else if (FAILURE_TYPES.contains(event.type())) {
            outcome = fail(event);
        } else {
            outcome = WebhookOutcome.IGNORADO;
        }
        processedEvents.record(event.eventId(), event.type(), outcome.name(), now);
        return outcome;
    }

    private WebhookOutcome confirm(GatewayEvent event, LocalDateTime now) {
        if (!event.paid()) {
            // Metodo asincrono: el cobro se confirmara despues con checkout.session.async_payment_succeeded.
            return WebhookOutcome.IGNORADO;
        }
        Optional<Payment> pending = lockPending(event);
        if (pending.isEmpty()) {
            return WebhookOutcome.IGNORADO;
        }
        Payment payment = pending.get();
        if (!amountMatches(payment, event)) {
            LOG.error("Evento {}: el monto cobrado ({} {}) no coincide con el PAGO {} ({} {}); no se aplica",
                    event.eventId(), event.amountMinor(), event.currency(), payment.id(), payment.amount(),
                    payment.currency());
            return WebhookOutcome.IGNORADO;
        }
        Payment completed = payments.markCompleted(payment.id(), event.paymentIntentId(), now);
        Integer studentId = students.findStudentIdByUserId(completed.userId()).orElseThrow(
                () -> new IllegalStateException("El PAGO " + completed.id() + " no pertenece a un estudiante."));
        if (completed.membershipId() == null) {
            creditWallet(studentId, completed, now);
        } else {
            activateSubscription(studentId, completed);
        }
        return WebhookOutcome.PROCESADO;
    }

    private WebhookOutcome fail(GatewayEvent event) {
        Optional<Payment> pending = lockPending(event);
        pending.ifPresent(payment -> payments.markFailed(payment.id()));
        return pending.isPresent() ? WebhookOutcome.PROCESADO : WebhookOutcome.IGNORADO;
    }

    private Optional<Payment> lockPending(GatewayEvent event) {
        if (event.sessionId() == null) {
            return Optional.empty();
        }
        Optional<Payment> payment = payments.lockByGatewaySessionId(event.sessionId());
        if (payment.isEmpty()) {
            LOG.warn("Evento {}: no existe PAGO para la sesion {}", event.eventId(), event.sessionId());
        }
        return payment.filter(Payment::isPending);
    }

    private void creditWallet(Integer studentId, Payment payment, LocalDateTime now) {
        Wallet updated = wallets.lockWallet(studentId).credit(payment.amount());
        wallets.applyMovement(updated, MovementType.ABONO, payment.amount(), now, payment.id());
    }

    /** La suscripcion es el ultimo PAGO COMPLETADO con membresia: basta con avisar a los oyentes (fase 6). */
    private void activateSubscription(Integer studentId, Payment payment) {
        Membership membership = memberships.findById(payment.membershipId()).orElseThrow(
                () -> new IllegalStateException("No existe la membresia " + payment.membershipId()));
        Subscription subscription = Subscription.from(payment, membership);
        events.publishEvent(new SubscriptionActivated(studentId, membership.id(), membership.name(),
                subscription.startedAt(), subscription.expiresAt()));
    }

    private static boolean amountMatches(Payment payment, GatewayEvent event) {
        if (event.amountMinor() == null || event.currency() == null
                || !payment.currency().equalsIgnoreCase(event.currency())) {
            return false;
        }
        return payment.amount().movePointRight(2).compareTo(BigDecimal.valueOf(event.amountMinor())) == 0;
    }
}
