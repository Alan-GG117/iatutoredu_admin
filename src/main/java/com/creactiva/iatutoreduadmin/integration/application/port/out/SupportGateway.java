package com.creactiva.iatutoreduadmin.integration.application.port.out;

/** Acceso a la mesa de ayuda para los tickets que generan los eventos del agente. */
public interface SupportGateway {
    /** Ticket de derivacion a atencion humana; devuelve el id del ticket. */
    Integer openHumanTutorRequest(Integer studentId, String description);

    /** Ticket de prioridad ALTA por riesgo de abandono; devuelve el id del ticket. */
    Integer openDropoutAlert(Integer studentId, String description);
}
