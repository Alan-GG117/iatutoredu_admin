package com.creactiva.iatutoreduadmin.academic.adapter.in.web;

import com.creactiva.iatutoreduadmin.academic.domain.AcademicPlan;
import com.creactiva.iatutoreduadmin.academic.domain.AcademicProgress;
import com.creactiva.iatutoreduadmin.academic.domain.Activity;
import com.creactiva.iatutoreduadmin.academic.domain.ActivityStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Evaluation;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubject;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubjectStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Subject;

import java.math.BigDecimal;
import java.util.List;

/** Respuestas del modulo academico. */
public final class AcademicResponses {
    private AcademicResponses() { }

    public record SubjectResponse(Integer id, String name, String educationLevel) {
        static SubjectResponse from(Subject subject) {
            return new SubjectResponse(subject.id(), subject.name(), subject.educationLevel());
        }
    }

    /** {@code progressPercent} es el avance por materia reportado por el agente IA. */
    public record PlanSubjectResponse(Integer subjectId, String name, PlanSubjectStatus status,
                                      BigDecimal progressPercent) {
        static PlanSubjectResponse from(PlanSubject subject) {
            return new PlanSubjectResponse(subject.subjectId(), subject.subjectName(), subject.status(),
                    subject.progressPercent());
        }

        static List<PlanSubjectResponse> from(List<PlanSubject> subjects) {
            return subjects.stream().map(PlanSubjectResponse::from).toList();
        }
    }

    public record PlanResponse(Integer planId, Integer studentId, String objective,
                               List<PlanSubjectResponse> subjects) {
        static PlanResponse from(AcademicPlan plan) {
            return new PlanResponse(plan.id(), plan.studentId(), plan.objective(),
                    PlanSubjectResponse.from(plan.subjects()));
        }
    }

    public record ProgressResponse(Integer studentId, BigDecimal globalPercentage, long completedActivities,
                                   long totalActivities, List<PlanSubjectResponse> subjects) {
        static ProgressResponse from(AcademicProgress progress) {
            return new ProgressResponse(progress.studentId(), progress.globalPercentage(),
                    progress.completedActivities(), progress.totalActivities(),
                    PlanSubjectResponse.from(progress.subjects()));
        }
    }

    public record ActivityResponse(Integer id, Integer studentId, String type, ActivityStatus status) {
        static ActivityResponse from(Activity activity) {
            return new ActivityResponse(activity.id(), activity.studentId(), activity.type(), activity.status());
        }
    }

    public record EvaluationResponse(Integer id, Integer studentId, BigDecimal score, String feedback) {
        static EvaluationResponse from(Evaluation evaluation) {
            return new EvaluationResponse(evaluation.id(), evaluation.studentId(), evaluation.score(),
                    evaluation.feedback());
        }
    }
}
