package com.creactiva.iatutoreduadmin.identity.application;

import java.util.Locale;

/** Normalizacion y limites de texto compartidos por los casos de uso de identidad (columnas de USUARIO). */
final class IdentityText {
    /**
     * Valor provisional para columnas NOT NULL de perfil que Auth0 no aporta (ESTUDIANTE.programa_academico,
     * TUTOR.especialidad, ASESOR_ACADEMICO.region_asignada). Se completa despues por los flujos del dominio.
     */
    static final String PENDING_PROFILE_VALUE = "POR_DEFINIR";
    static final int MAX_NAME = 120;
    static final int MAX_EMAIL = 150;
    static final int MAX_SUBJECT = 128;

    private IdentityText() { }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
