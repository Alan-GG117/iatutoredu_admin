package com.creactiva.iatutoreduadmin.integration.adapter.out.finance;

import com.creactiva.iatutoreduadmin.finance.application.SubscriptionService;
import com.creactiva.iatutoreduadmin.integration.application.InternalQueryService.StudentSubscription;
import com.creactiva.iatutoreduadmin.integration.application.port.out.SubscriptionGateway;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Conecta la integracion con la consulta de suscripcion vigente del modulo de finanzas. */
@Component
public class FinanceSubscriptionAdapter implements SubscriptionGateway {
    private final SubscriptionService subscriptions;

    public FinanceSubscriptionAdapter(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public Optional<StudentSubscription> findActiveSubscription(Integer studentId) {
        return subscriptions.activeSubscription(studentId).map(subscription -> new StudentSubscription(studentId,
                true, subscription.membership().id(), subscription.membership().name(), subscription.startedAt(),
                subscription.expiresAt()));
    }
}
