package com.creactiva.iatutoreduadmin.integration.application.port.out;

import com.creactiva.iatutoreduadmin.integration.application.InternalQueryService.StudentProfile;

import java.util.Optional;

/** Lecturas rapidas de estudiantes para la integracion con el agente IA. */
public interface StudentReadPort {
    boolean studentExists(Integer studentId);
    Optional<StudentProfile> findProfile(Integer studentId);
}
