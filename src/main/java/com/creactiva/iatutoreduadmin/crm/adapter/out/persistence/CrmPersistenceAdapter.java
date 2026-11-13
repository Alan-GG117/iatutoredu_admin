package com.creactiva.iatutoreduadmin.crm.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort;
import com.creactiva.iatutoreduadmin.crm.domain.EstadoDocumento;
import com.creactiva.iatutoreduadmin.crm.domain.ExpedienteEstado;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public class CrmPersistenceAdapter implements CrmPort {
    private final EntityManager entityManager;
    private final CrmExpedienteJpaRepository expedientes;
    private final CrmTransicionJpaRepository transiciones;
    private final CrmDocumentoJpaRepository documentos;

    public CrmPersistenceAdapter(EntityManager entityManager, CrmExpedienteJpaRepository expedientes,
                                 CrmTransicionJpaRepository transiciones, CrmDocumentoJpaRepository documentos) {
        this.entityManager = entityManager;
        this.expedientes = expedientes;
        this.transiciones = transiciones;
        this.documentos = documentos;
    }

    @Override
    public boolean studentExists(Integer studentId) {
        return exists("SELECT 1 FROM ESTUDIANTE WHERE id_estudiante = :id", studentId);
    }

    @Override
    public Optional<Integer> studentUserId(Integer studentId) {
        return scalar("SELECT id_usuario FROM ESTUDIANTE WHERE id_estudiante = :id", studentId);
    }

    @Override
    public Optional<Integer> advisorIdForUser(Integer userId) {
        return scalar("SELECT id_asesor FROM ASESOR_ACADEMICO WHERE id_usuario = :id", userId);
    }

    @Override
    public boolean advisorExists(Integer advisorId) {
        return exists("SELECT 1 FROM ASESOR_ACADEMICO WHERE id_asesor = :id", advisorId);
    }

    @Override
    public Optional<Expediente> findExpediente(Integer studentId) {
        return expedientes.findByStudentId(studentId).map(this::toExpediente);
    }

    @Override
    @Transactional
    public Expediente ensureExpediente(Integer studentId) {
        return expedientes.findByStudentId(studentId).map(this::toExpediente).orElseGet(() -> {
            CrmExpedienteEntity saved = expedientes.saveAndFlush(new CrmExpedienteEntity(studentId));
            transiciones.save(new CrmTransicionEntity(saved.getId(), null, ExpedienteEstado.NUEVO, null,
                    "Expediente creado"));
            return toExpediente(saved);
        });
    }

    @Override
    @Transactional
    public Expediente assignAdvisor(Integer studentId, Integer advisorId) {
        CrmExpedienteEntity entity = getOrCreateEntity(studentId);
        entity.setAdvisorId(advisorId);
        return toExpediente(expedientes.save(entity));
    }

    @Override
    @Transactional
    public Expediente changeStatus(Integer studentId, ExpedienteEstado status, Integer actorUserId, String note) {
        CrmExpedienteEntity entity = getOrCreateEntity(studentId);
        ExpedienteEstado previous = entity.getStatus();
        entity.setStatus(status);
        CrmExpedienteEntity saved = expedientes.save(entity);
        transiciones.save(new CrmTransicionEntity(saved.getId(), previous, status, actorUserId, note));
        return toExpediente(saved);
    }

    @Override
    public List<Transicion> findTransitions(Integer studentId) {
        return expedientes.findByStudentId(studentId).stream()
                .flatMap(expediente -> transiciones.findByExpedienteIdOrderByIdAsc(expediente.getId()).stream())
                .map(entity -> new Transicion(entity.getId(), entity.getPreviousStatus(), entity.getNewStatus(),
                        entity.getActorUserId(), entity.getNote(), entity.getCreatedAt()))
                .toList();
    }

    @Override
    @Transactional
    public Documento addDocument(Integer studentId, String name, String type) {
        return toDocumento(documentos.save(new CrmDocumentoEntity(studentId, name, type)));
    }

    @Override
    public List<Documento> findDocuments(Integer studentId) {
        return documentos.findByStudentIdOrderByIdAsc(studentId).stream().map(this::toDocumento).toList();
    }

    @Override
    @Transactional
    public Documento verifyDocument(Integer studentId, Integer documentId, EstadoDocumento status,
                                    Integer reviewerUserId, String note) {
        CrmDocumentoEntity entity = documentos.findByIdAndStudentId(documentId, studentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro el documento."));
        entity.review(status, reviewerUserId, note);
        return toDocumento(documentos.save(entity));
    }

    private CrmExpedienteEntity getOrCreateEntity(Integer studentId) {
        return expedientes.findByStudentId(studentId).orElseGet(() -> {
            CrmExpedienteEntity saved = expedientes.saveAndFlush(new CrmExpedienteEntity(studentId));
            transiciones.save(new CrmTransicionEntity(saved.getId(), null, ExpedienteEstado.NUEVO, null,
                    "Expediente creado"));
            return saved;
        });
    }

    private boolean exists(String query, Integer id) {
        return !entityManager.createNativeQuery(query).setParameter("id", id).getResultList().isEmpty();
    }

    private Optional<Integer> scalar(String query, Integer id) {
        return entityManager.createNativeQuery(query).setParameter("id", id).getResultStream()
                .map(value -> ((Number) value).intValue()).findFirst();
    }

    private Expediente toExpediente(CrmExpedienteEntity entity) {
        return new Expediente(entity.getId(), entity.getStudentId(), entity.getStatus(), entity.getAdvisorId(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private Documento toDocumento(CrmDocumentoEntity entity) {
        return new Documento(entity.getId(), entity.getStudentId(), entity.getName(), entity.getType(),
                entity.getStatus(), entity.getReviewerUserId(), entity.getReviewNote(), entity.getCreatedAt(),
                entity.getReviewedAt());
    }
}
