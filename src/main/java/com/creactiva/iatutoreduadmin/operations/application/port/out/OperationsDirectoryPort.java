package com.creactiva.iatutoreduadmin.operations.application.port.out;

import com.creactiva.iatutoreduadmin.operations.domain.TutorSummary;

import java.util.List;
import java.util.Optional;

/** Consultas sobre perfiles y catalogos de otros modulos que necesita operaciones. */
public interface OperationsDirectoryPort {
    Optional<Integer> findStudentIdByUserId(Integer userId);
    Optional<Integer> findUserIdByStudentId(Integer studentId);
    Optional<Integer> findTutorIdByUserId(Integer userId);
    Optional<Integer> findAdvisorIdByUserId(Integer userId);
    boolean advisorExists(Integer advisorId);

    /** Asesor asignado al expediente CRM del estudiante, si tiene uno. */
    Optional<Integer> findCrmAdvisorId(Integer studentId);
    boolean tutorExists(Integer tutorId);
    boolean subjectExists(Integer subjectId);
    List<TutorSummary> findTutors();

    /**
     * Bloquea la fila del tutor hasta el fin de la transaccion para serializar reservas concurrentes con
     * el mismo tutor. Devuelve false si el tutor no existe.
     */
    boolean lockTutor(Integer tutorId);

    /** Bloquea la fila del estudiante (siempre despues del tutor) para serializar sus reservas concurrentes. */
    void lockStudent(Integer studentId);
}
