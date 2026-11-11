package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.StudentDirectoryPort;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Reglas de acceso del modulo academico: ADMIN gestiona el catalogo, ASESOR/ADMIN gestionan
 * planes, actividades y evaluaciones, y el ESTUDIANTE solo accede a su propia informacion.
 */
@Component
public class AcademicAccessPolicy {
    private final StudentDirectoryPort students;

    public AcademicAccessPolicy(StudentDirectoryPort students) {
        this.students = students;
    }

    public void requireAdmin(CurrentUser user) {
        if (!user.isAdmin()) {
            throw forbidden();
        }
    }

    public void requireAdvisorOrAdmin(CurrentUser user) {
        if (!user.isAdvisorOrAdmin()) {
            throw forbidden();
        }
    }

    /** Permite el acceso al personal (ASESOR/ADMIN) o al propio estudiante. */
    public void requireStudentAccess(CurrentUser user, Integer studentId) {
        Optional<Integer> ownerUserId = students.findUserIdByStudentId(studentId);
        if (user.isAdvisorOrAdmin()) {
            if (ownerUserId.isEmpty()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el estudiante.");
            }
            return;
        }
        boolean isOwner = user.hasRole(CurrentUser.STUDENT)
                && ownerUserId.filter(user.userId()::equals).isPresent();
        if (!isOwner) {
            throw forbidden();
        }
    }

    private ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "No tiene permiso para esta operacion.");
    }
}
