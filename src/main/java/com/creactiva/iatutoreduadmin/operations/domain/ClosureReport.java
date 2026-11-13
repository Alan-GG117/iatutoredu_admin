package com.creactiva.iatutoreduadmin.operations.domain;

import java.time.LocalDateTime;

/** Informe obligatorio de cierre de una sesion (RF-24). */
public record ClosureReport(Integer id, Integer sessionId, Integer authorUserId, String topics, String obstacles,
                            String suggestedActivities, String comprehension, boolean continuityRequired,
                            LocalDateTime recordedAt) {
}
