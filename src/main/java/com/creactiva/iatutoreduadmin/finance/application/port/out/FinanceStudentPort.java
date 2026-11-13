package com.creactiva.iatutoreduadmin.finance.application.port.out;

import java.util.Optional;

/** Consultas minimas sobre estudiantes que necesita el modulo de finanzas. */
public interface FinanceStudentPort {
    Optional<Integer> findUserIdByStudentId(Integer studentId);
    Optional<Integer> findStudentIdByUserId(Integer userId);
}
