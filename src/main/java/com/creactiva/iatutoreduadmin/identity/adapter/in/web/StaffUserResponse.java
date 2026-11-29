package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.StaffProvisioningService;
import com.creactiva.iatutoreduadmin.identity.domain.StaffAccount;

/**
 * Usuario de personal creado. {@code profileId} es el id de TUTOR o de ASESOR_ACADEMICO segun {@code role};
 * {@code passwordSetupUrl} es el ticket de Auth0 para que el usuario defina su contrasena.
 */
public record StaffUserResponse(Integer userId, Integer profileId, String name, String email, String role,
                                String passwordSetupUrl) {
    public static StaffUserResponse from(StaffProvisioningService.ProvisioningResult result) {
        StaffAccount staff = result.account();
        return new StaffUserResponse(staff.account().id(), staff.profileId(), staff.account().name(),
                staff.account().email(), staff.role().name(), result.passwordSetupUrl());
    }
}
