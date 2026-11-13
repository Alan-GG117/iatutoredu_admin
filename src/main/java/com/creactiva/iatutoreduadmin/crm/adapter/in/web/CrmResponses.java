package com.creactiva.iatutoreduadmin.crm.adapter.in.web;

import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort.Documento;
import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort.Expediente;
import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort.Transicion;
import com.creactiva.iatutoreduadmin.crm.domain.EstadoDocumento;
import com.creactiva.iatutoreduadmin.crm.domain.ExpedienteEstado;

import java.time.LocalDateTime;

public final class CrmResponses {
    private CrmResponses() { }

    public record ExpedienteResponse(Integer id, Integer studentId, ExpedienteEstado status,
                                     Integer advisorId, LocalDateTime createdAt, LocalDateTime updatedAt) {
        public static ExpedienteResponse from(Expediente expediente) {
            return new ExpedienteResponse(expediente.id(), expediente.studentId(), expediente.status(),
                    expediente.advisorId(), expediente.createdAt(), expediente.updatedAt());
        }
    }
    public record DocumentResponse(Integer id, Integer studentId, String name, String type,
                                    EstadoDocumento status, Integer reviewerUserId, String reviewNote,
                                    LocalDateTime createdAt, LocalDateTime reviewedAt) {
        public static DocumentResponse from(Documento document) {
            return new DocumentResponse(document.id(), document.studentId(), document.name(), document.type(),
                    document.status(), document.reviewerUserId(), document.reviewNote(), document.createdAt(),
                    document.reviewedAt());
        }
    }
    public record TransitionResponse(Integer id, ExpedienteEstado previousStatus, ExpedienteEstado newStatus,
                                     Integer actorUserId, String note, LocalDateTime createdAt) {
        public static TransitionResponse from(Transicion transition) {
            return new TransitionResponse(transition.id(), transition.previousStatus(), transition.newStatus(),
                    transition.actorUserId(), transition.note(), transition.createdAt());
        }
    }
}
