package com.creactiva.iatutoreduadmin.identity.domain;

/** Cuenta con rol TUTOR y su perfil especializado (TUTOR.id_tutor). */
public record TutorAccount(Account account, Integer tutorId, String specialty) {
}
