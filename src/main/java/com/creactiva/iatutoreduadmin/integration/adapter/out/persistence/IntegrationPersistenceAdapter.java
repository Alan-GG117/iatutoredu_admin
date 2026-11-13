package com.creactiva.iatutoreduadmin.integration.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.integration.application.InternalQueryService.StudentProfile;
import com.creactiva.iatutoreduadmin.integration.application.port.out.ProcessedEventPort;
import com.creactiva.iatutoreduadmin.integration.application.port.out.StudentReadPort;
import com.creactiva.iatutoreduadmin.integration.domain.EventOutcome;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEventType;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class IntegrationPersistenceAdapter implements ProcessedEventPort, StudentReadPort {
    private final EntityManager entityManager;
    private final ProcessedEventJpaRepository events;

    public IntegrationPersistenceAdapter(EntityManager entityManager, ProcessedEventJpaRepository events) {
        this.entityManager = entityManager;
        this.events = events;
    }

    @Override
    public boolean exists(UUID eventId) {
        return events.existsById(eventId.toString());
    }

    @Override
    @Transactional
    public void record(UUID eventId, IntegrationEventType type, EventOutcome outcome, LocalDateTime receivedAt) {
        events.saveAndFlush(new ProcessedEventEntity(eventId.toString(), type.wireName(), outcome, receivedAt));
    }

    // --- Estudiantes (consulta directa: integracion no depende de las entidades de identity) ---

    @Override
    public boolean studentExists(Integer studentId) {
        return !entityManager.createNativeQuery("SELECT id_estudiante FROM ESTUDIANTE WHERE id_estudiante = :id")
                .setParameter("id", studentId).getResultList().isEmpty();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<StudentProfile> findProfile(Integer studentId) {
        List<Object[]> rows = entityManager.createNativeQuery(
                        "SELECT e.id_estudiante, u.nombre, e.programa_academico, e.estatus "
                                + "FROM ESTUDIANTE e JOIN USUARIO u ON u.id_usuario = e.id_usuario "
                                + "WHERE e.id_estudiante = :id")
                .setParameter("id", studentId).getResultList();
        return rows.stream().findFirst().map(row -> new StudentProfile(((Number) row[0]).intValue(),
                (String) row[1], (String) row[2], (String) row[3]));
    }
}
