package com.creactiva.iatutoreduadmin.identity.application.port.out;

import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.StaffAccount;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;

import java.util.Optional;

/** Persistencia local de identidades (USUARIO y sus perfiles). */
public interface IdentityPort {
    boolean emailExists(String email);
    Optional<Account> findById(Integer id);
    Optional<Account> findByAuth0Sub(String auth0Sub);
    Optional<Account> findByEmail(String email);

    /** Vincula una cuenta previa (sin auth0_sub) con su identidad de Auth0. */
    Account linkAuth0Sub(Integer userId, String auth0Sub);

    /** Crea USUARIO + ESTUDIANTE. */
    Account createStudent(String auth0Sub, String name, String email, String academicProgram);

    /** Crea USUARIO con rol ADMIN (cuenta pre-creada en Auth0, sin perfil especializado). */
    Account createAdmin(String auth0Sub, String name, String email);

    /** Crea USUARIO + TUTOR o ASESOR_ACADEMICO. {@code profileValue} es la especialidad o la region asignada. */
    StaffAccount createStaff(StaffRole role, String auth0Sub, String name, String email, String profileValue);
}
