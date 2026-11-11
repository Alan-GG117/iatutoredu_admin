package com.creactiva.iatutoreduadmin.academic.application.port.out;

import com.creactiva.iatutoreduadmin.academic.domain.AcademicPlan;

import java.util.Optional;

public interface AcademicPlanPort {
    Optional<AcademicPlan> findPlanByStudentId(Integer studentId);
    AcademicPlan save(AcademicPlan plan);
    boolean isSubjectInUse(Integer subjectId);
}
