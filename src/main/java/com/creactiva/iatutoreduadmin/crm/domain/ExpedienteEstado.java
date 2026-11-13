package com.creactiva.iatutoreduadmin.crm.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Estados CRM definidos en el Plan Maestro y transiciones permitidas para el prototipo. */
public enum ExpedienteEstado {
    NUEVO,
    EN_REVISION,
    DOCUMENTACION_PENDIENTE,
    ENTREVISTA,
    APROBADO,
    ACTIVO,
    INACTIVO,
    EGRESADO;

    private static final Map<ExpedienteEstado, Set<ExpedienteEstado>> TRANSITIONS = Map.of(
            NUEVO, EnumSet.of(EN_REVISION),
            EN_REVISION, EnumSet.of(DOCUMENTACION_PENDIENTE, ENTREVISTA, APROBADO),
            DOCUMENTACION_PENDIENTE, EnumSet.of(EN_REVISION),
            ENTREVISTA, EnumSet.of(EN_REVISION, APROBADO),
            APROBADO, EnumSet.of(ACTIVO),
            ACTIVO, EnumSet.of(INACTIVO, EGRESADO),
            INACTIVO, EnumSet.of(ACTIVO, EGRESADO),
            EGRESADO, EnumSet.noneOf(ExpedienteEstado.class));

    public boolean canTransitionTo(ExpedienteEstado next) {
        return TRANSITIONS.get(this).contains(next);
    }
}
