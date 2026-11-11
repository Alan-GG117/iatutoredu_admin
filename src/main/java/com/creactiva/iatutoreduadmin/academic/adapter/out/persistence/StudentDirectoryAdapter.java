package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.academic.application.port.out.StudentDirectoryPort;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Lee ESTUDIANTE directamente para no acoplar el modulo academico a las entidades de identity. */
@Repository
public class StudentDirectoryAdapter implements StudentDirectoryPort {
    private final EntityManager entityManager;

    public StudentDirectoryAdapter(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<Integer> findUserIdByStudentId(Integer studentId) {
        return entityManager.createNativeQuery(
                        "SELECT id_usuario FROM ESTUDIANTE WHERE id_estudiante = :studentId", Integer.class)
                .setParameter("studentId", studentId)
                .getResultStream()
                .findFirst()
                .map(Integer.class::cast);
    }
}
