package com.creactiva.iatutoreduadmin.crm.application;

import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort;
import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort.Documento;
import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort.Expediente;
import com.creactiva.iatutoreduadmin.crm.application.port.out.CrmPort.Transicion;
import com.creactiva.iatutoreduadmin.crm.domain.EstadoDocumento;
import com.creactiva.iatutoreduadmin.crm.domain.ExpedienteEstado;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CrmService {
    private final CrmPort crm;

    public CrmService(CrmPort crm) {
        this.crm = crm;
    }

    @Transactional
    public Expediente expediente(CurrentUser user, Integer studentId) {
        requireStudentOrAssignedStaff(user, studentId);
        return crm.ensureExpediente(studentId);
    }

    @Transactional
    public Expediente assignAdvisor(CurrentUser user, Integer studentId, Integer advisorId) {
        requireAdmin(user);
        requireStudent(studentId);
        if (!crm.advisorExists(advisorId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el asesor academico.");
        }
        return crm.assignAdvisor(studentId, advisorId);
    }

    @Transactional
    public Expediente changeStatus(CurrentUser user, Integer studentId, ExpedienteEstado next, String note) {
        requireAssignedStaff(user, studentId);
        Expediente current = crm.ensureExpediente(studentId);
        if (!current.status().canTransitionTo(next)) {
            throw new ApiException(HttpStatus.CONFLICT, "La transicion de estado del expediente no esta permitida.");
        }
        if (next == ExpedienteEstado.APROBADO) {
            List<Documento> documents = crm.findDocuments(studentId);
            if (documents.isEmpty() || documents.stream().anyMatch(document -> document.status() != EstadoDocumento.VERIFICADO)) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Para aprobar el expediente debe existir documentacion y todos los documentos deben estar verificados.");
            }
        }
        return crm.changeStatus(studentId, next, user.userId(), note);
    }

    @Transactional
    public Documento addDocument(CurrentUser user, Integer studentId, String name, String type) {
        requireStudent(studentId);
        requireOwner(user, studentId);
        crm.ensureExpediente(studentId);
        return crm.addDocument(studentId, name.trim(), type.trim());
    }

    @Transactional(readOnly = true)
    public List<Documento> documents(CurrentUser user, Integer studentId) {
        requireStudentOrAssignedStaff(user, studentId);
        return crm.findDocuments(studentId);
    }

    @Transactional(readOnly = true)
    public List<Transicion> transitions(CurrentUser user, Integer studentId) {
        requireStudentOrAssignedStaff(user, studentId);
        return crm.findTransitions(studentId);
    }

    @Transactional
    public Documento verifyDocument(CurrentUser user, Integer studentId, Integer documentId,
                                    EstadoDocumento status, String note) {
        requireAssignedStaff(user, studentId);
        if (status == EstadoDocumento.PENDIENTE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La verificacion debe ser VERIFICADO o RECHAZADO.");
        }
        return crm.verifyDocument(studentId, documentId, status, user.userId(), note);
    }

    private void requireStudentOrAssignedStaff(CurrentUser user, Integer studentId) {
        requireStudent(studentId);
        if (user.hasRole(CurrentUser.ADMIN)) return;
        if (user.hasRole(CurrentUser.ADVISOR) && isAssignedAdvisor(user, studentId)) return;
        requireOwner(user, studentId);
    }

    private void requireAssignedStaff(CurrentUser user, Integer studentId) {
        requireStudent(studentId);
        if (user.hasRole(CurrentUser.ADMIN)) return;
        if (user.hasRole(CurrentUser.ADVISOR) && isAssignedAdvisor(user, studentId)) return;
        throw forbidden();
    }

    private boolean isAssignedAdvisor(CurrentUser user, Integer studentId) {
        Integer advisorId = crm.advisorIdForUser(user.userId()).orElse(null);
        return advisorId != null && crm.findExpediente(studentId)
                .map(expediente -> advisorId.equals(expediente.advisorId())).orElse(false);
    }

    private void requireOwner(CurrentUser user, Integer studentId) {
        if (!user.hasRole(CurrentUser.STUDENT)
                || crm.studentUserId(studentId).filter(user.userId()::equals).isEmpty()) {
            throw forbidden();
        }
    }

    private void requireAdmin(CurrentUser user) {
        if (!user.isAdmin()) throw forbidden();
    }

    private void requireStudent(Integer studentId) {
        if (!crm.studentExists(studentId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el estudiante.");
        }
    }

    private ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "No tiene permiso para esta operacion.");
    }
}
