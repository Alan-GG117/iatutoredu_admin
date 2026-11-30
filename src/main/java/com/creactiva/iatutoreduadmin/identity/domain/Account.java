package com.creactiva.iatutoreduadmin.identity.domain;

/** Cuenta local (USUARIO). {@code auth0Sub} es nulo solo en cuentas previas aun no vinculadas a Auth0. */
public record Account(Integer id, String auth0Sub, String name, String email,
                      String role, String studentStatus, Integer studentId,
                      Integer tutorId, Integer advisorId) {
}
