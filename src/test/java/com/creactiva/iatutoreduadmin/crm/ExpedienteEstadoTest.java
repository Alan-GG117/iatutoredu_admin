package com.creactiva.iatutoreduadmin.crm;

import com.creactiva.iatutoreduadmin.crm.domain.ExpedienteEstado;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpedienteEstadoTest {
    @Test
    void enRevisionCanRequestDocumentsOrApproveButNuevoCannotSkipReview() {
        assertTrue(ExpedienteEstado.EN_REVISION.canTransitionTo(ExpedienteEstado.DOCUMENTACION_PENDIENTE));
        assertTrue(ExpedienteEstado.EN_REVISION.canTransitionTo(ExpedienteEstado.APROBADO));
        assertFalse(ExpedienteEstado.NUEVO.canTransitionTo(ExpedienteEstado.APROBADO));
    }

    @Test
    void egresadoIsTerminal() {
        assertFalse(ExpedienteEstado.EGRESADO.canTransitionTo(ExpedienteEstado.ACTIVO));
    }
}
