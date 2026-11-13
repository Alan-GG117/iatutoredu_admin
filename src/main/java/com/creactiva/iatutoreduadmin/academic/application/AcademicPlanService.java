package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.AcademicPlanPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.SubjectPort;
import com.creactiva.iatutoreduadmin.academic.domain.AcademicPlan;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubjectStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Subject;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Un estudiante tiene un unico plan academico; ASESOR/ADMIN lo crean y reestructuran (RF-23). */
@Service
public class AcademicPlanService {
    private final AcademicPlanPort plans;
    private final SubjectPort subjects;
    private final AcademicAccessPolicy access;

    public AcademicPlanService(AcademicPlanPort plans, SubjectPort subjects, AcademicAccessPolicy access) {
        this.plans = plans;
        this.subjects = subjects;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public AcademicPlan get(CurrentUser user, Integer studentId) {
        access.requireStudentAccess(user, studentId);
        return findPlan(studentId);
    }

    @Transactional
    public AcademicPlan create(CurrentUser user, Integer studentId, String objective, List<Integer> subjectIds) {
        access.requireAdvisorOrAdmin(user);
        access.requireStudentAccess(user, studentId);
        if (plans.findPlanByStudentId(studentId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "El estudiante ya tiene un plan academico.");
        }
        return plans.save(AcademicPlan.create(studentId, objective.trim(), resolveSubjects(subjectIds)));
    }

    @Transactional
    public AcademicPlan restructure(CurrentUser user, Integer studentId, String objective, List<Integer> subjectIds) {
        access.requireAdvisorOrAdmin(user);
        access.requireStudentAccess(user, studentId);
        AcademicPlan plan = findPlan(studentId);
        return plans.save(plan.restructure(objective.trim(), resolveSubjects(subjectIds)));
    }

    @Transactional
    public AcademicPlan updateSubjectStatus(CurrentUser user, Integer studentId, Integer subjectId,
                                            PlanSubjectStatus status) {
        access.requireAdvisorOrAdmin(user);
        access.requireStudentAccess(user, studentId);
        AcademicPlan plan = findPlan(studentId);
        if (!plan.includesSubject(subjectId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "La materia no forma parte del plan academico.");
        }
        return plans.save(plan.withSubjectStatus(subjectId, status));
    }

    /**
     * Aplica el avance por materia reportado por el agente IA (fase 6). Caso de uso interno sin permisos de
     * usuario: lo invoca la integracion, que ya autentico al servicio. Devuelve false si el estudiante no
     * tiene plan o la materia no forma parte de el (el evento se ignora).
     */
    @Transactional
    public boolean applyAgentProgress(Integer studentId, Integer subjectId, BigDecimal percent) {
        return plans.findPlanByStudentId(studentId)
                .filter(plan -> plan.includesSubject(subjectId))
                .map(plan -> plans.save(plan.withSubjectProgress(subjectId, percent)))
                .isPresent();
    }

    private AcademicPlan findPlan(Integer studentId) {
        return plans.findPlanByStudentId(studentId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "El estudiante no tiene un plan academico."));
    }

    private List<Subject> resolveSubjects(List<Integer> subjectIds) {
        if (new HashSet<>(subjectIds).size() != subjectIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El plan contiene materias repetidas.");
        }
        Map<Integer, Subject> found = subjects.findAllById(subjectIds).stream()
                .collect(Collectors.toMap(Subject::id, Function.identity()));
        if (found.size() != subjectIds.size()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Una o mas materias no existen.");
        }
        return subjectIds.stream().map(found::get).toList();
    }
}
