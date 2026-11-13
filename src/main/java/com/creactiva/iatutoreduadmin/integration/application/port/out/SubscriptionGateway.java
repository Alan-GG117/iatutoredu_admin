package com.creactiva.iatutoreduadmin.integration.application.port.out;

import com.creactiva.iatutoreduadmin.integration.application.InternalQueryService.StudentSubscription;

import java.util.Optional;

/** Acceso al modulo de finanzas para consultar la suscripcion vigente. */
public interface SubscriptionGateway {
    Optional<StudentSubscription> findActiveSubscription(Integer studentId);
}
