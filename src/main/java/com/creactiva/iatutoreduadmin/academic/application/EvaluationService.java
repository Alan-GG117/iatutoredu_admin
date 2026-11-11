package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.EvaluationPort;
import com.creactiva.iatutoreduadmin.academic.domain.Evaluation;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Registra resultados de evaluaciones; su generacion corresponde al agente IA. */
@Service
public class EvaluationService {
    private static final BigDecimal MAX_SCORE = BigDecimal.valueOf(100);

    private final EvaluationPort evaluations;
    private final AcademicAccessPolicy access;

    public EvaluationService(EvaluationPort evaluations, AcademicAccessPolicy access) {
        this.evaluations = evaluations;
        this.access = access;
    }

    @Transactional
    public Evaluation record(CurrentUser user, Integer studentId, BigDecimal score, String feedback) {
        access.requireAdvisorOrAdmin(user);
        access.requireStudentAccess(user, studentId);
        if (score.signum() < 0 || score.compareTo(MAX_SCORE) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El puntaje debe estar entre 0 y 100.");
        }
        String normalizedFeedback = feedback == null || feedback.isBlank() ? null : feedback.trim();
        return evaluations.save(new Evaluation(null, studentId, score, normalizedFeedback));
    }

    @Transactional(readOnly = true)
    public List<Evaluation> list(CurrentUser user, Integer studentId) {
        access.requireStudentAccess(user, studentId);
        return evaluations.findEvaluations(studentId);
    }
}
