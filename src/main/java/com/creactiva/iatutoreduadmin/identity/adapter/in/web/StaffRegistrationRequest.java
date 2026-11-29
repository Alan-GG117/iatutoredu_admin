package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Alta de tutor o asesor academico por ADMIN. La contrasena la define el usuario con el enlace de Auth0. */
public record StaffRegistrationRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Email @Size(max = 150) String email) { }
