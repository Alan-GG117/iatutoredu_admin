package com.creactiva.iatutoreduadmin.identity.application.port.out;

import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.StaffAccount;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserPage;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;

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

    /**
     * Crea USUARIO + TUTOR o ASESOR_ACADEMICO ({@code profileValue} es la especialidad o la region asignada),
     * o solo USUARIO si el rol es ADMIN.
     */
    StaffAccount createStaff(StaffRole role, String auth0Sub, String name, String email, String profileValue);

    /** Filtros opcionales ({@code null} = sin filtro); {@code text} se busca literalmente en nombre y correo. */
    UserPage search(UserRole role, Boolean active, String text, int page, int size);

    Account updateProfile(Integer userId, String name, String email);

    Account updateActive(Integer userId, boolean active);

    /**
     * Cambia USUARIO.id_rol y crea el perfil del nuevo rol si no existe, con {@code pendingProfileValue} en su
     * columna obligatoria. Nunca elimina perfiles previos: de ellos cuelga el historial del usuario.
     */
    Account changeRole(Integer userId, UserRole role, String pendingProfileValue);
}
