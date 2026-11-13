package com.creactiva.iatutoreduadmin.operations.application;

import com.creactiva.iatutoreduadmin.operations.application.port.out.OperationsDirectoryPort;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringSession;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Reglas de acceso de agenda y soporte. El estudiante opera lo suyo; el tutor ve sus sesiones y registra
 * su cierre; ASESOR y ADMIN consultan todo; el asesor asignado atiende los tickets.
 */
@Component
public class OperationsAccessPolicy {
    private final OperationsDirectoryPort directory;

    public OperationsAccessPolicy(OperationsDirectoryPort directory) {
        this.directory = directory;
    }

    public void requireStaff(CurrentUser user) {
        if (!user.isAdvisorOrAdmin()) {
            throw forbidden();
        }
    }

    /** Id de ESTUDIANTE del usuario autenticado, que debe tener rol ESTUDIANTE. */
    public Integer currentStudentId(CurrentUser user) {
        if (!user.hasRole(CurrentUser.STUDENT)) {
            throw forbidden();
        }
        return directory.findStudentIdByUserId(user.userId()).orElseThrow(this::forbidden);
    }

    /** Id de TUTOR del usuario autenticado, que debe tener rol TUTOR. */
    public Integer currentTutorId(CurrentUser user) {
        if (!user.hasRole(CurrentUser.TUTOR)) {
            throw forbidden();
        }
        return directory.findTutorIdByUserId(user.userId()).orElseThrow(this::forbidden);
    }

    /** Id de ASESOR_ACADEMICO del usuario autenticado, si es asesor y tiene perfil. */
    public Integer currentAdvisorIdOrNull(CurrentUser user) {
        if (!user.hasRole(CurrentUser.ADVISOR)) {
            return null;
        }
        return directory.findAdvisorIdByUserId(user.userId()).orElse(null);
    }

    /** El personal consulta a cualquier estudiante existente; el estudiante, solo a si mismo. */
    public void requireStudentRead(CurrentUser user, Integer studentId) {
        if (user.isAdvisorOrAdmin()) {
            if (directory.findUserIdByStudentId(studentId).isEmpty()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el estudiante.");
            }
            return;
        }
        if (!studentId.equals(currentStudentId(user))) {
            throw forbidden();
        }
    }

    /** Pueden ver la sesion su estudiante, su tutor, ASESOR y ADMIN. */
    public void requireSessionRead(CurrentUser user, TutoringSession session) {
        if (user.isAdvisorOrAdmin() || isSessionStudent(user, session) || isSessionTutor(user, session)) {
            return;
        }
        throw forbidden();
    }

    /** Solo el tutor de la sesion o ADMIN registran el informe de cierre. */
    public void requireSessionTutorOrAdmin(CurrentUser user, TutoringSession session) {
        if (!user.isAdmin() && !isSessionTutor(user, session)) {
            throw forbidden();
        }
    }

    private boolean isSessionStudent(CurrentUser user, TutoringSession session) {
        return user.hasRole(CurrentUser.STUDENT) && directory.findStudentIdByUserId(user.userId())
                .filter(session.studentId()::equals).isPresent();
    }

    private boolean isSessionTutor(CurrentUser user, TutoringSession session) {
        return user.hasRole(CurrentUser.TUTOR) && directory.findTutorIdByUserId(user.userId())
                .filter(session.tutorId()::equals).isPresent();
    }

    public ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "No tiene permiso para esta operacion.");
    }
}
