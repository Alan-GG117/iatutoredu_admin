package com.creactiva.iatutoreduadmin.crm.application.port.out;

import com.creactiva.iatutoreduadmin.crm.domain.EstadoDocumento;
import com.creactiva.iatutoreduadmin.crm.domain.ExpedienteEstado;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CrmPort {
    boolean studentExists(Integer studentId);
    Optional<Integer> studentUserId(Integer studentId);
    Optional<Integer> advisorIdForUser(Integer userId);
    boolean advisorExists(Integer advisorId);
    Optional<Expediente> findExpediente(Integer studentId);
    Expediente ensureExpediente(Integer studentId);
    Expediente assignAdvisor(Integer studentId, Integer advisorId);
    Expediente changeStatus(Integer studentId, ExpedienteEstado status, Integer actorUserId, String note);
    List<Transicion> findTransitions(Integer studentId);
    Documento addDocument(Integer studentId, String name, String type);
    List<Documento> findDocuments(Integer studentId);
    Documento verifyDocument(Integer studentId, Integer documentId, EstadoDocumento status,
                              Integer reviewerUserId, String note);

    record Expediente(Integer id, Integer studentId, ExpedienteEstado status, Integer advisorId,
                      LocalDateTime createdAt, LocalDateTime updatedAt) { }
    record Documento(Integer id, Integer studentId, String name, String type, EstadoDocumento status,
                     Integer reviewerUserId, String reviewNote, LocalDateTime createdAt,
                     LocalDateTime reviewedAt) { }
    record Transicion(Integer id, ExpedienteEstado previousStatus, ExpedienteEstado newStatus,
                      Integer actorUserId, String note, LocalDateTime createdAt) { }
}
