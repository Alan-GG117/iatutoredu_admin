package com.creactiva.iatutoreduadmin.crm.adapter.in.web;

import com.creactiva.iatutoreduadmin.crm.adapter.in.web.CrmRequests.AdvisorRequest;
import com.creactiva.iatutoreduadmin.crm.adapter.in.web.CrmRequests.DocumentRequest;
import com.creactiva.iatutoreduadmin.crm.adapter.in.web.CrmRequests.DocumentReviewRequest;
import com.creactiva.iatutoreduadmin.crm.adapter.in.web.CrmRequests.StatusRequest;
import com.creactiva.iatutoreduadmin.crm.adapter.in.web.CrmResponses.DocumentResponse;
import com.creactiva.iatutoreduadmin.crm.adapter.in.web.CrmResponses.ExpedienteResponse;
import com.creactiva.iatutoreduadmin.crm.adapter.in.web.CrmResponses.TransitionResponse;
import com.creactiva.iatutoreduadmin.crm.application.CrmService;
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

@RestController
@RequestMapping("/api/v1/crm")
public class CrmController {
    private final CrmService crm;

    public CrmController(CrmService crm) {
        this.crm = crm;
    }

    @GetMapping("/students/{studentId}")
    public ExpedienteResponse expediente(@PathVariable Integer studentId, Authentication authentication) {
        return ExpedienteResponse.from(crm.expediente(CurrentUser.from(authentication), studentId));
    }

    @PatchMapping("/students/{studentId}/status")
    public ExpedienteResponse changeStatus(@PathVariable Integer studentId,
                                          @Valid @RequestBody StatusRequest request,
                                          Authentication authentication) {
        return ExpedienteResponse.from(crm.changeStatus(CurrentUser.from(authentication), studentId,
                request.status(), request.note()));
    }

    @GetMapping("/students/{studentId}/transitions")
    public List<TransitionResponse> transitions(@PathVariable Integer studentId, Authentication authentication) {
        return crm.transitions(CurrentUser.from(authentication), studentId).stream()
                .map(TransitionResponse::from).toList();
    }

    @PatchMapping("/students/{studentId}/advisor")
    public ExpedienteResponse assignAdvisor(@PathVariable Integer studentId,
                                            @Valid @RequestBody AdvisorRequest request,
                                            Authentication authentication) {
        return ExpedienteResponse.from(crm.assignAdvisor(CurrentUser.from(authentication), studentId,
                request.advisorId()));
    }

    @GetMapping("/students/{studentId}/documents")
    public List<DocumentResponse> documents(@PathVariable Integer studentId, Authentication authentication) {
        return crm.documents(CurrentUser.from(authentication), studentId).stream()
                .map(DocumentResponse::from).toList();
    }

    @PostMapping("/students/{studentId}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse addDocument(@PathVariable Integer studentId,
                                        @Valid @RequestBody DocumentRequest request,
                                        Authentication authentication) {
        return DocumentResponse.from(crm.addDocument(CurrentUser.from(authentication), studentId,
                request.name(), request.type()));
    }

    @PatchMapping("/students/{studentId}/documents/{documentId}/verification")
    public DocumentResponse verifyDocument(@PathVariable Integer studentId, @PathVariable Integer documentId,
                                          @Valid @RequestBody DocumentReviewRequest request,
                                          Authentication authentication) {
        return DocumentResponse.from(crm.verifyDocument(CurrentUser.from(authentication), studentId, documentId,
                request.status(), request.note()));
    }
}
