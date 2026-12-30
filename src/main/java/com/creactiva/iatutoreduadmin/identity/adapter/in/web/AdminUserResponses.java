package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.StaffProvisioningService;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.UserPage;
import com.creactiva.iatutoreduadmin.identity.domain.UserSummary;

import java.util.List;

/** Respuestas de {@code /api/v1/admin/users}. */
public final class AdminUserResponses {
    private AdminUserResponses() { }

    public record UserSummaryResponse(Integer userId, String name, String email, String role, boolean active) {
        static UserSummaryResponse from(UserSummary user) {
            return new UserSummaryResponse(user.id(), user.name(), user.email(), user.role(), user.active());
        }
    }

    public record UserPageResponse(List<UserSummaryResponse> content, int page, int size, long totalElements,
                                   int totalPages) {
        static UserPageResponse from(UserPage result) {
            return new UserPageResponse(result.users().stream().map(UserSummaryResponse::from).toList(),
                    result.page(), result.size(), result.totalElements(), result.totalPages());
        }
    }

    /** Incluye todos los perfiles que conserva el usuario, no solo el del rol vigente. */
    public record UserDetailResponse(Integer userId, String name, String email, String role, boolean active,
                                     Integer studentId, Integer tutorId, Integer advisorId) {
        static UserDetailResponse from(Account account) {
            return new UserDetailResponse(account.id(), account.name(), account.email(), account.role(),
                    account.active(), account.studentId(), account.tutorId(), account.advisorId());
        }
    }

    public record CreatedUserResponse(UserDetailResponse user, String passwordSetupUrl) {
        static CreatedUserResponse from(StaffProvisioningService.ProvisioningResult result) {
            return new CreatedUserResponse(UserDetailResponse.from(result.account().account()),
                    result.passwordSetupUrl());
        }
    }

    public record PasswordResetResponse(String passwordResetUrl) { }
}
