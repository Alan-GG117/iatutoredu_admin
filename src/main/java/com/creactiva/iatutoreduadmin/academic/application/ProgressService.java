package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.AcademicPlanPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.ActivityPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.ProgressPort;
import com.creactiva.iatutoreduadmin.academic.domain.AcademicPlan;
import com.creactiva.iatutoreduadmin.academic.domain.AcademicProgress;
import com.creactiva.iatutoreduadmin.academic.domain.ActivityStatus;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ProgressService {
    private final ProgressPort progress;
    private final ActivityPort activities;
    private final AcademicPlanPort plans;
    private final AcademicAccessPolicy access;

    public ProgressService(ProgressPort progress, ActivityPort activities, AcademicPlanPort plans,
                           AcademicAccessPolicy access) {
        this.progress = progress;
        this.activities = activities;
        this.plans = plans;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public AcademicProgress get(CurrentUser user, Integer studentId) {
        access.requireStudentAccess(user, studentId);
        long completed = activities.countByStudentIdAndStatus(studentId, ActivityStatus.COMPLETADA);
        long total = activities.countByStudentId(studentId);
        BigDecimal percentage = progress.findPercentage(studentId)
                .orElseGet(() -> AcademicProgress.percentageOf(completed, total));
        return new AcademicProgress(studentId, percentage, completed, total,
                plans.findPlanByStudentId(studentId).map(AcademicPlan::subjects).orElse(List.of()));
    }

    /** Recalcula y persiste el porcentaje global; se invoca cuando cambian las actividades. */
    @Transactional
    public BigDecimal recalculate(Integer studentId) {
        BigDecimal percentage = AcademicProgress.percentageOf(
                activities.countByStudentIdAndStatus(studentId, ActivityStatus.COMPLETADA),
                activities.countByStudentId(studentId));
        progress.savePercentage(studentId, percentage);
        return percentage;
    }
}
