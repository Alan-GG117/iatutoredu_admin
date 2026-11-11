package com.creactiva.iatutoreduadmin.academic.adapter.in.web;

import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicRequests.SubjectRequest;
import com.creactiva.iatutoreduadmin.academic.adapter.in.web.AcademicResponses.SubjectResponse;
import com.creactiva.iatutoreduadmin.academic.application.SubjectService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/academic/subjects")
public class SubjectController {
    private final SubjectService subjectService;

    public SubjectController(SubjectService subjectService) {
        this.subjectService = subjectService;
    }

    @GetMapping
    public List<SubjectResponse> list() {
        return subjectService.list().stream().map(SubjectResponse::from).toList();
    }

    @GetMapping("/{id}")
    public SubjectResponse get(@PathVariable Integer id) {
        return SubjectResponse.from(subjectService.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubjectResponse create(@Valid @RequestBody SubjectRequest request, Authentication authentication) {
        return SubjectResponse.from(subjectService.create(CurrentUser.from(authentication),
                request.name(), request.educationLevel()));
    }

    @PutMapping("/{id}")
    public SubjectResponse update(@PathVariable Integer id, @Valid @RequestBody SubjectRequest request,
                                  Authentication authentication) {
        return SubjectResponse.from(subjectService.update(CurrentUser.from(authentication), id,
                request.name(), request.educationLevel()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Integer id, Authentication authentication) {
        subjectService.delete(CurrentUser.from(authentication), id);
    }
}
