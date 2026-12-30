package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserRequests.ChangeRoleRequest;
import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserRequests.ChangeStatusRequest;
import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserRequests.CreateUserRequest;
import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserRequests.UpdateUserRequest;
import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserResponses.CreatedUserResponse;
import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserResponses.PasswordResetResponse;
import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserResponses.UserDetailResponse;
import com.creactiva.iatutoreduadmin.identity.adapter.in.web.AdminUserResponses.UserPageResponse;
import com.creactiva.iatutoreduadmin.identity.application.AdminUserService;
import com.creactiva.iatutoreduadmin.identity.application.StaffProvisioningService;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;

/** Gestion de usuarios exclusiva de ADMIN, sincronizada con Auth0. No hay borrado fisico: se bloquea la cuenta. */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {
    private final AdminUserService users;
    private final StaffProvisioningService provisioning;

    public AdminUserController(AdminUserService users, StaffProvisioningService provisioning) {
        this.users = users;
        this.provisioning = provisioning;
    }

    @GetMapping
    public UserPageResponse list(@RequestParam(required = false) UserRole role,
                                 @RequestParam(required = false) Boolean active,
                                 @RequestParam(required = false) String q,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return UserPageResponse.from(users.search(role, active, q, page, size));
    }

    @GetMapping("/{id}")
    public UserDetailResponse detail(@PathVariable Integer id) {
        return UserDetailResponse.from(users.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedUserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return CreatedUserResponse.from(provisioning.provision(request.role(), request.name(), request.email()));
    }

    @PatchMapping("/{id}")
    public UserDetailResponse update(@PathVariable Integer id, @Valid @RequestBody UpdateUserRequest request) {
        return UserDetailResponse.from(users.updateProfile(id, request.name(), request.email()));
    }

    @PatchMapping("/{id}/status")
    public UserDetailResponse changeStatus(@PathVariable Integer id, @Valid @RequestBody ChangeStatusRequest request,
                                           Authentication authentication) {
        return UserDetailResponse.from(
                users.changeStatus(CurrentUser.from(authentication), id, request.active()));
    }

    @PatchMapping("/{id}/role")
    public UserDetailResponse changeRole(@PathVariable Integer id, @Valid @RequestBody ChangeRoleRequest request,
                                         Authentication authentication) {
        return UserDetailResponse.from(users.changeRole(CurrentUser.from(authentication), id, request.role()));
    }

    @PostMapping("/{id}/password-reset")
    public PasswordResetResponse resetPassword(@PathVariable Integer id) {
        return new PasswordResetResponse(users.createPasswordReset(id));
    }

    /** Filtros, paginacion o id con formato invalido: 400 en lugar del 500 generico. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleInvalidParameter(MethodArgumentTypeMismatchException exception, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "El parametro " + exception.getName() + " no es valido.");
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }
}
