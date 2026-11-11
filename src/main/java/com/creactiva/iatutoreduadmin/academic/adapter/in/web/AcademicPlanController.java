package com.creactiva.iatutoreduadmin.academic.adapter.in.web;

import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicRequests.PlanRequest;
import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicRequests.PlanSubjectStatusRequest;
import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicResponses.PlanResponse;
import com.creactiva.iatutoreduadmin.academic.application.AcademicPlanService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/academic/plans/{studentId}")
public class AcademicPlanController {
    private final AcademicPlanService planService;

    public AcademicPlanController(AcademicPlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    public PlanResponse get(@PathVariable Integer studentId, Authentication authentication) {
        return PlanResponse.from(planService.get(CurrentUser.from(authentication), studentId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlanResponse create(@PathVariable Integer studentId, @Valid @RequestBody PlanRequest request,
                               Authentication authentication) {
        return PlanResponse.from(planService.create(CurrentUser.from(authentication), studentId,
                request.objective(), request.subjectIds()));
    }

    @PutMapping
    public PlanResponse restructure(@PathVariable Integer studentId, @Valid @RequestBody PlanRequest request,
                                    Authentication authentication) {
        return PlanResponse.from(planService.restructure(CurrentUser.from(authentication), studentId,
                request.objective(), request.subjectIds()));
    }

    @PatchMapping("/subjects/{subjectId}")
    public PlanResponse updateSubjectStatus(@PathVariable Integer studentId, @PathVariable Integer subjectId,
                                            @Valid @RequestBody PlanSubjectStatusRequest request,
                                            Authentication authentication) {
        return PlanResponse.from(planService.updateSubjectStatus(CurrentUser.from(authentication), studentId,
                subjectId, request.status()));
    }
}
