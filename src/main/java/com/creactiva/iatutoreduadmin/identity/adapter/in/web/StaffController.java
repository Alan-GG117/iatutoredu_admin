package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.AuthService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Alta de personal. En esta fase solo se registran tutores (ADMIN). */
@RestController
@RequestMapping("/api/v1/users")
public class StaffController {
    private final AuthService authService;

    public StaffController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/tutors")
    @ResponseStatus(HttpStatus.CREATED)
    public TutorResponse registerTutor(@Valid @RequestBody TutorRegistrationRequest request,
                                       Authentication authentication) {
        return TutorResponse.from(authService.registerTutor(CurrentUser.from(authentication), request.name(),
                request.email(), request.password(), request.specialty()));
    }
}
