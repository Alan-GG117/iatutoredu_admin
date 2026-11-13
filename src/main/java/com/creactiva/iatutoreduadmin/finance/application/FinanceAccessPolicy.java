package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.FinanceStudentPort;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Reglas de acceso de finanzas: ADMIN gestiona el catalogo; ASESOR y ADMIN consultan la informacion
 * financiera de cualquier estudiante; solo el propio ESTUDIANTE recarga su monedero y compra membresias.
 */
@Component
public class FinanceAccessPolicy {
    private final FinanceStudentPort students;

    public FinanceAccessPolicy(FinanceStudentPort students) {
        this.students = students;
    }

    public void requireAdmin(CurrentUser user) {
        if (!user.isAdmin()) {
            throw forbidden();
        }
    }

    /** Permite consultar al personal o al propio estudiante; devuelve el id de USUARIO del estudiante. */
    public Integer requireReadAccess(CurrentUser user, Integer studentId) {
        Optional<Integer> ownerUserId = students.findUserIdByStudentId(studentId);
        if (user.isAdvisorOrAdmin()) {
            return ownerUserId.orElseThrow(
                    () -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro el estudiante."));
        }
        return requireOwner(user, ownerUserId);
    }

    /** Solo el propio estudiante opera su dinero; devuelve su id de USUARIO. */
    public Integer requireOwner(CurrentUser user, Integer studentId) {
        return requireOwner(user, students.findUserIdByStudentId(studentId));
    }

    /** Id de ESTUDIANTE del usuario autenticado, que debe tener rol ESTUDIANTE. */
    public Integer currentStudentId(CurrentUser user) {
        if (!user.hasRole(CurrentUser.STUDENT)) {
            throw forbidden();
        }
        return students.findStudentIdByUserId(user.userId()).orElseThrow(this::forbidden);
    }

    private Integer requireOwner(CurrentUser user, Optional<Integer> ownerUserId) {
        if (!user.hasRole(CurrentUser.STUDENT) || ownerUserId.filter(user.userId()::equals).isEmpty()) {
            throw forbidden();
        }
        return user.userId();
    }

    private ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "No tiene permiso para esta operacion.");
    }
}
