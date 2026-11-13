package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.academic.application.port.out.AcademicPlanPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.ActivityPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.EvaluationPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.ProgressPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.SubjectPort;
import com.creactiva.iatutoreduadmin.academic.domain.AcademicPlan;
import com.creactiva.iatutoreduadmin.academic.domain.Activity;
import com.creactiva.iatutoreduadmin.academic.domain.ActivityStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Evaluation;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubject;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubjectStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Subject;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class AcademicPersistenceAdapter
        implements SubjectPort, AcademicPlanPort, ActivityPort, ProgressPort, EvaluationPort {
    private final SubjectJpaRepository subjects;
    private final AcademicPlanJpaRepository plans;
    private final PlanDetailJpaRepository planDetails;
    private final ActivityJpaRepository activities;
    private final ProgressJpaRepository progress;
    private final EvaluationJpaRepository evaluations;

    public AcademicPersistenceAdapter(SubjectJpaRepository subjects, AcademicPlanJpaRepository plans,
                                      PlanDetailJpaRepository planDetails, ActivityJpaRepository activities,
                                      ProgressJpaRepository progress, EvaluationJpaRepository evaluations) {
        this.subjects = subjects;
        this.plans = plans;
        this.planDetails = planDetails;
        this.activities = activities;
        this.progress = progress;
        this.evaluations = evaluations;
    }

    @Override
    public List<Subject> findAll() {
        return subjects.findAllByOrderByNameAsc().stream().map(this::toSubject).toList();
    }

    @Override
    public Optional<Subject> findById(Integer id) {
        return subjects.findById(id).map(this::toSubject);
    }

    @Override
    public List<Subject> findAllById(Collection<Integer> ids) {
        return subjects.findAllById(ids).stream().map(this::toSubject).toList();
    }

    @Override
    @Transactional
    public Subject save(Subject subject) {
        SubjectEntity entity = subject.id() == null
                ? new SubjectEntity(subject.name(), subject.educationLevel())
                : subjects.findById(subject.id()).orElseThrow(this::missing);
        entity.update(subject.name(), subject.educationLevel());
        return toSubject(subjects.save(entity));
    }

    @Override
    public void deleteById(Integer id) {
        subjects.deleteById(id);
    }

    @Override
    public Optional<AcademicPlan> findPlanByStudentId(Integer studentId) {
        return plans.findFirstByStudentIdOrderByIdAsc(studentId).map(this::toPlan);
    }

    /** Sincroniza las filas de DETALLE_PLAN con las materias del plan de dominio. */
    @Override
    @Transactional
    public AcademicPlan save(AcademicPlan plan) {
        AcademicPlanEntity entity = plan.id() == null
                ? new AcademicPlanEntity(plan.studentId())
                : plans.findById(plan.id()).orElseThrow(this::missing);
        entity.setObjective(plan.objective());

        Map<Integer, PlanSubject> desired = new LinkedHashMap<>();
        plan.subjects().forEach(subject -> desired.put(subject.subjectId(), subject));
        entity.getDetails().removeIf(detail -> !desired.containsKey(detail.getSubject().getId()));
        for (PlanDetailEntity detail : entity.getDetails()) {
            PlanSubject subject = desired.remove(detail.getSubject().getId());
            detail.setStatus(subject.status().name());
            detail.setProgressPercent(subject.progressPercent());
        }
        desired.values().forEach(subject -> entity.getDetails().add(new PlanDetailEntity(entity,
                subjects.getReferenceById(subject.subjectId()), subject.status().name(),
                subject.progressPercent())));
        return toPlan(plans.save(entity));
    }

    @Override
    public boolean isSubjectInUse(Integer subjectId) {
        return planDetails.existsBySubject_Id(subjectId);
    }

    @Override
    @Transactional
    public Activity save(Activity activity) {
        ActivityEntity entity = activity.id() == null
                ? new ActivityEntity(activity.studentId(), activity.type(), activity.status().name())
                : activities.findById(activity.id()).orElseThrow(this::missing);
        entity.setStatus(activity.status().name());
        return toActivity(activities.save(entity));
    }

    @Override
    public Optional<Activity> findActivity(Integer id) {
        return activities.findById(id).map(this::toActivity);
    }

    @Override
    public List<Activity> findActivitiesByStudentId(Integer studentId) {
        return activities.findByStudentIdOrderByIdAsc(studentId).stream().map(this::toActivity).toList();
    }

    @Override
    public long countByStudentId(Integer studentId) {
        return activities.countByStudentId(studentId);
    }

    @Override
    public long countByStudentIdAndStatus(Integer studentId, ActivityStatus status) {
        return activities.countByStudentIdAndStatus(studentId, status.name());
    }

    @Override
    public Optional<BigDecimal> findPercentage(Integer studentId) {
        return progress.findFirstByStudentIdOrderByIdAsc(studentId).map(ProgressEntity::getPercentage);
    }

    @Override
    @Transactional
    public void savePercentage(Integer studentId, BigDecimal percentage) {
        ProgressEntity entity = progress.findFirstByStudentIdOrderByIdAsc(studentId)
                .orElseGet(() -> new ProgressEntity(studentId));
        entity.setPercentage(percentage);
        progress.save(entity);
    }

    @Override
    public Evaluation save(Evaluation evaluation) {
        return toEvaluation(evaluations.save(
                new EvaluationEntity(evaluation.studentId(), evaluation.score(), evaluation.feedback())));
    }

    @Override
    public List<Evaluation> findEvaluations(Integer studentId) {
        return evaluations.findByStudentIdOrderByIdAsc(studentId).stream().map(this::toEvaluation).toList();
    }

    private ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "No se encontro el registro a actualizar.");
    }

    private Subject toSubject(SubjectEntity entity) {
        return new Subject(entity.getId(), entity.getName(), entity.getEducationLevel());
    }

    private AcademicPlan toPlan(AcademicPlanEntity entity) {
        List<PlanSubject> planSubjects = entity.getDetails().stream()
                .map(detail -> new PlanSubject(detail.getSubject().getId(), detail.getSubject().getName(),
                        PlanSubjectStatus.valueOf(detail.getStatus()), detail.getProgressPercent()))
                .toList();
        return new AcademicPlan(entity.getId(), entity.getStudentId(), entity.getObjective(), planSubjects);
    }

    private Activity toActivity(ActivityEntity entity) {
        return new Activity(entity.getId(), entity.getStudentId(), entity.getType(),
                ActivityStatus.valueOf(entity.getStatus()));
    }

    private Evaluation toEvaluation(EvaluationEntity entity) {
        return new Evaluation(entity.getId(), entity.getStudentId(), entity.getScore(), entity.getFeedback());
    }
}
