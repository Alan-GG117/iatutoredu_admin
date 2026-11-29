package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.UserSyncService;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Respuesta de {@code POST /api/v1/users/me/sync}. Contrato con Angular: {@code isNewStudent} es verdadero
 * solo cuando esta llamada creo al estudiante (el frontend decide /diagnostico vs /dashboard).
 */
public record SyncUserResponse(@JsonProperty("isNewStudent") boolean isNewStudent,
                               Integer userId, String name, String email, String role) {
    public static SyncUserResponse from(UserSyncService.SyncResult result) {
        return new SyncUserResponse(result.newStudent(), result.account().id(), result.account().name(),
                result.account().email(), result.account().role());
    }
}
