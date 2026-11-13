package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.domain.Subscription;

/** Ultima suscripcion del estudiante ({@code null} si nunca compro) y si sigue vigente. */
public record SubscriptionStatus(Integer studentId, Subscription subscription, boolean active) {
}
