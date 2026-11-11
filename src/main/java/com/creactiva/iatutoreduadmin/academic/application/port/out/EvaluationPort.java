package com.creactiva.iatutoreduadmin.academic.application.port.out;

import com.creactiva.iatutoreduadmin.academic.domain.Evaluation;

import java.util.List;

public interface EvaluationPort {
    Evaluation save(Evaluation evaluation);
    List<Evaluation> findEvaluations(Integer studentId);
}
