package com.creactiva.iatutoreduadmin.integration.application.port.out;

import java.math.BigDecimal;

/** Acceso al modulo academico para aplicar el avance por materia reportado por el agente. */
public interface AcademicProgressGateway {
    /** Devuelve false si el estudiante no tiene plan o la materia no esta en el. */
    boolean applySubjectProgress(Integer studentId, Integer subjectId, BigDecimal percent);
}
