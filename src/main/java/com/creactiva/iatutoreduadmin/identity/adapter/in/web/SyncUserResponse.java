package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.UserSyncService;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Respuesta de {@code POST /api/v1/users/me/sync}. Contrato con Angular: {@code isNewStudent} es verdadero
 * solo cuando esta llamada creo al estudiante (el frontend decide /diagnostico vs /dashboard).
 */
public record SyncUserResponse(@JsonProperty("isNewStudent") boolean isNewStudent,
                               Long userId, String name, String email, String role,
                               Long studentId, Long tutorId, Long advisorId) {
    public static SyncUserResponse from(UserSyncService.SyncResult result) {
        var account = result.account();
        return new SyncUserResponse(result.newStudent(), asLong(account.id()), account.name(), account.email(),
                account.role(), asLong(account.studentId()), asLong(account.tutorId()), asLong(account.advisorId()));
    }

    private static Long asLong(Integer id) {
        return id == null ? null : id.longValue();
    }
}
