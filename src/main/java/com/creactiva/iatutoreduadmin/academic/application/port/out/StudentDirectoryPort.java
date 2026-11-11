package com.creactiva.iatutoreduadmin.academic.application.port.out;

import java.util.Optional;

/** Consulta minima sobre estudiantes que necesita el modulo academico. */
public interface StudentDirectoryPort {
    Optional<Integer> findUserIdByStudentId(Integer studentId);
}
