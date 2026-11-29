package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.StaffProvisioningService;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Alta de personal (tutores y asesores academicos) exclusiva de ADMIN, via Auth0 Management API. */
@RestController
@RequestMapping("/api/v1/users")
public class StaffController {
    private final StaffProvisioningService provisioning;

    public StaffController(StaffProvisioningService provisioning) {
        this.provisioning = provisioning;
    }

    @PostMapping("/tutors")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public StaffUserResponse registerTutor(@Valid @RequestBody StaffRegistrationRequest request) {
        return StaffUserResponse.from(provisioning.provision(StaffRole.TUTOR, request.name(), request.email()));
    }

    @PostMapping("/advisors")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public StaffUserResponse registerAdvisor(@Valid @RequestBody StaffRegistrationRequest request) {
        return StaffUserResponse.from(provisioning.provision(StaffRole.ASESOR_ACADEMICO, request.name(),
                request.email()));
    }
}
