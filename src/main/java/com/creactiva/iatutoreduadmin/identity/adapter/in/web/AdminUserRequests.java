package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cuerpos de solicitud de {@code /api/v1/admin/users}. */
public final class AdminUserRequests {
    private AdminUserRequests() { }

    /** {@code role}: TUTOR, ASESOR_ACADEMICO o ADMIN (los estudiantes se registran por su cuenta). */
    public record CreateUserRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 150) String email,
            @NotNull StaffRole role) { }

    /** Edicion parcial: los campos ausentes no cambian. */
    public record UpdateUserRequest(
            @Size(max = 120) @Pattern(regexp = "(?s).*\\S.*", message = "no debe estar vacio") String name,
            @Email @Size(min = 1, max = 150) String email) { }

    public record ChangeStatusRequest(@NotNull Boolean active) { }

    public record ChangeRoleRequest(@NotNull UserRole role) { }
}
