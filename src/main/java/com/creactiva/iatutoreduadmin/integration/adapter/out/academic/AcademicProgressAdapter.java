package com.creactiva.iatutoreduadmin.integration.adapter.out.academic;

import com.creactiva.iatutoreduadmin.academic.application.AcademicPlanService;
import com.creactiva.iatutoreduadmin.integration.application.port.out.AcademicProgressGateway;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Conecta la integracion con el caso de uso interno del modulo academico. */
@Component
public class AcademicProgressAdapter implements AcademicProgressGateway {
    private final AcademicPlanService plans;

    public AcademicProgressAdapter(AcademicPlanService plans) {
        this.plans = plans;
    }

    @Override
    public boolean applySubjectProgress(Integer studentId, Integer subjectId, BigDecimal percent) {
        return plans.applyAgentProgress(studentId, subjectId, percent);
    }
}
