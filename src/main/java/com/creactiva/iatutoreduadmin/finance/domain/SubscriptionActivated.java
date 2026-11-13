package com.creactiva.iatutoreduadmin.finance.domain;

import java.time.LocalDateTime;

/**
 * Hecho de dominio interno: un estudiante compro una membresia y su suscripcion quedo vigente. Otros modulos
 * (integracion con el agente IA) lo escuchan una vez confirmada la transaccion.
 */
public record SubscriptionActivated(Integer studentId, Integer membershipId, String membershipName,
                                    LocalDateTime startedAt, LocalDateTime expiresAt) {
}
