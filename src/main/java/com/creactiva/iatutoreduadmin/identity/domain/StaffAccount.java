package com.creactiva.iatutoreduadmin.identity.domain;

/**
 * Cuenta de personal y su perfil especializado: {@code profileId} es TUTOR.id_tutor o
 * ASESOR_ACADEMICO.id_asesor segun el rol.
 */
public record StaffAccount(Account account, StaffRole role, Integer profileId) {
}
