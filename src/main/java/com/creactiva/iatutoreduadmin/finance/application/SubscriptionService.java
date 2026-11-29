package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.FinanceStudentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.MembershipPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.domain.Membership;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.finance.domain.Subscription;
import com.creactiva.iatutoreduadmin.finance.domain.SubscriptionActivated;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Suscripciones. No hay tabla propia: la suscripcion es el ultimo PAGO con membresia del estudiante,
 * vigente durante {@code MEMBRESIA.duracion_dias}. Comprar otra membresia la reemplaza desde ese momento,
 * sin prorrateo ni reembolso. El pago se descuenta del monedero.
 */
@Service
public class SubscriptionService {
    private final MembershipPort memberships;
    private final PaymentPort payments;
    private final FinanceStudentPort students;
    private final WalletService wallet;
    private final FinanceAccessPolicy access;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Autowired
    public SubscriptionService(MembershipPort memberships, PaymentPort payments, FinanceStudentPort students,
                               WalletService wallet, FinanceAccessPolicy access, ApplicationEventPublisher events) {
        this(memberships, payments, students, wallet, access, events, Clock.systemDefaultZone());
    }

    /** Para pruebas que no observan eventos. */
    SubscriptionService(MembershipPort memberships, PaymentPort payments, FinanceStudentPort students,
                        WalletService wallet, FinanceAccessPolicy access, Clock clock) {
        this(memberships, payments, students, wallet, access, event -> { }, clock);
    }

    SubscriptionService(MembershipPort memberships, PaymentPort payments, FinanceStudentPort students,
                        WalletService wallet, FinanceAccessPolicy access, ApplicationEventPublisher events,
                        Clock clock) {
        this.memberships = memberships;
        this.payments = payments;
        this.students = students;
        this.wallet = wallet;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SubscriptionStatus current(CurrentUser user, Integer studentId) {
        Integer userId = access.requireReadAccess(user, studentId);
        Subscription latest = latestSubscription(userId).orElse(null);
        boolean active = latest != null && latest.isActiveAt(LocalDateTime.now(clock));
        return new SubscriptionStatus(studentId, latest, active);
    }

    /** Suscripcion del estudiante autenticado (resuelto por su token, nunca por parametro). */
    @Transactional(readOnly = true)
    public SubscriptionStatus mine(CurrentUser user) {
        Integer studentId = access.currentStudentId(user);
        Subscription latest = latestSubscription(user.userId()).orElse(null);
        boolean active = latest != null && latest.isActiveAt(LocalDateTime.now(clock));
        return new SubscriptionStatus(studentId, latest, active);
    }

    @Transactional
    public SubscriptionStatus purchase(CurrentUser user, Integer studentId, Integer membershipId) {
        Integer userId = access.requireOwner(user, studentId);
        Membership membership = memberships.findById(membershipId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro la membresia."));
        wallet.charge(studentId, membership.price());
        Payment payment = payments.record(userId, membership.id(), membership.price(), PaymentMethod.MONEDERO,
                LocalDateTime.now(clock));
        Subscription subscription = Subscription.from(payment, membership);
        // Los oyentes reaccionan despues del commit (fase 6: evento SuscripcionActivada hacia el agente IA).
        events.publishEvent(new SubscriptionActivated(studentId, membership.id(), membership.name(),
                subscription.startedAt(), subscription.expiresAt()));
        return new SubscriptionStatus(studentId, subscription, true);
    }

    /** Suscripcion vigente del estudiante, para validar beneficios al agendar (fase 5). */
    @Transactional(readOnly = true)
    public Optional<Subscription> activeSubscription(Integer studentId) {
        LocalDateTime now = LocalDateTime.now(clock);
        return students.findUserIdByStudentId(studentId)
                .flatMap(this::latestSubscription)
                .filter(subscription -> subscription.isActiveAt(now));
    }

    private Optional<Subscription> latestSubscription(Integer userId) {
        return payments.findLatestMembershipPayment(userId).flatMap(payment ->
                memberships.findById(payment.membershipId()).map(membership -> Subscription.from(payment, membership)));
    }
}
