package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.ActivityPort;
import com.creactiva.iatutoreduadmin.academic.domain.Activity;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ActivityService {
    private final ActivityPort activities;
    private final ProgressService progress;
    private final AcademicAccessPolicy access;

    public ActivityService(ActivityPort activities, ProgressService progress, AcademicAccessPolicy access) {
        this.activities = activities;
        this.progress = progress;
        this.access = access;
    }

    @Transactional
    public Activity assign(CurrentUser user, Integer studentId, String type) {
        access.requireAdvisorOrAdmin(user);
        access.requireStudentAccess(user, studentId);
        Activity activity = activities.save(Activity.pending(studentId, type.trim()));
        progress.recalculate(studentId);
        return activity;
    }

    @Transactional(readOnly = true)
    public List<Activity> list(CurrentUser user, Integer studentId) {
        access.requireStudentAccess(user, studentId);
        return activities.findActivitiesByStudentId(studentId);
    }

    /** Toda actividad completada actualiza el avance academico del estudiante. */
    @Transactional
    public Activity complete(CurrentUser user, Integer studentId, Integer activityId) {
        access.requireStudentAccess(user, studentId);
        Activity activity = activities.findActivity(activityId)
                .filter(found -> found.studentId().equals(studentId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro la actividad."));
        if (activity.isCompleted()) {
            throw new ApiException(HttpStatus.CONFLICT, "La actividad ya esta completada.");
        }
        Activity completed = activities.save(activity.complete());
        progress.recalculate(studentId);
        return completed;
    }
}
