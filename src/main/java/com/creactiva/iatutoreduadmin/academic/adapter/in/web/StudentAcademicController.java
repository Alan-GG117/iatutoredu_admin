package com.creactiva.iatutoreduadmin.academic.adapter.in.web;

import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicRequests.ActivityRequest;
import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicRequests.EvaluationRequest;
import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicResponses.ActivityResponse;
import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicResponses.EvaluationResponse;
import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicResponses.ProgressResponse;
import com.creactiva.iatutoreduadmin.academic.application.ActivityService;
import com.creactiva.iatutoreduadmin.academic.application.EvaluationService;
import com.creactiva.iatutoreduadmin.academic.application.ProgressService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Avance, actividades y evaluaciones de un estudiante. */
@RestController
@RequestMapping("/api/v1/academic")
public class StudentAcademicController {
    private final ProgressService progressService;
    private final ActivityService activityService;
    private final EvaluationService evaluationService;

    public StudentAcademicController(ProgressService progressService, ActivityService activityService,
                                     EvaluationService evaluationService) {
        this.progressService = progressService;
        this.activityService = activityService;
        this.evaluationService = evaluationService;
    }

    @GetMapping("/progress/{studentId}")
    public ProgressResponse progress(@PathVariable Integer studentId, Authentication authentication) {
        return ProgressResponse.from(progressService.get(CurrentUser.from(authentication), studentId));
    }

    @GetMapping("/activities/{studentId}")
    public List<ActivityResponse> activities(@PathVariable Integer studentId, Authentication authentication) {
        return activityService.list(CurrentUser.from(authentication), studentId).stream()
                .map(ActivityResponse::from).toList();
    }

    @PostMapping("/activities/{studentId}")
    @ResponseStatus(HttpStatus.CREATED)
    public ActivityResponse assignActivity(@PathVariable Integer studentId,
                                           @Valid @RequestBody ActivityRequest request,
                                           Authentication authentication) {
        return ActivityResponse.from(activityService.assign(CurrentUser.from(authentication), studentId,
                request.type()));
    }

    @PatchMapping("/activities/{studentId}/{activityId}/complete")
    public ActivityResponse completeActivity(@PathVariable Integer studentId, @PathVariable Integer activityId,
                                             Authentication authentication) {
        return ActivityResponse.from(activityService.complete(CurrentUser.from(authentication), studentId,
                activityId));
    }

    @GetMapping("/evaluations/{studentId}")
    public List<EvaluationResponse> evaluations(@PathVariable Integer studentId, Authentication authentication) {
        return evaluationService.list(CurrentUser.from(authentication), studentId).stream()
                .map(EvaluationResponse::from).toList();
    }

    @PostMapping("/evaluations/{studentId}")
    @ResponseStatus(HttpStatus.CREATED)
    public EvaluationResponse recordEvaluation(@PathVariable Integer studentId,
                                               @Valid @RequestBody EvaluationRequest request,
                                               Authentication authentication) {
        return EvaluationResponse.from(evaluationService.record(CurrentUser.from(authentication), studentId,
                request.score(), request.feedback()));
    }
}
