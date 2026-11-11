package com.creactiva.iatutoreduadmin.academic.application.port.out;

import com.creactiva.iatutoreduadmin.academic.domain.Activity;
import com.creactiva.iatutoreduadmin.academic.domain.ActivityStatus;

import java.util.List;
import java.util.Optional;

public interface ActivityPort {
    Activity save(Activity activity);
    Optional<Activity> findActivity(Integer id);
    List<Activity> findActivitiesByStudentId(Integer studentId);
    long countByStudentId(Integer studentId);
    long countByStudentIdAndStatus(Integer studentId, ActivityStatus status);
}
