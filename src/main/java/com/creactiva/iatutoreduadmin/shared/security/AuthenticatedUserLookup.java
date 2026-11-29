package com.creactiva.iatutoreduadmin.shared.security;

import java.util.Optional;

/**
 * Puerto para traducir el {@code sub} del JWT de Auth0 al id interno de USUARIO.
 * Lo implementa el modulo de identidad; {@code shared} no conoce la persistencia.
 */
public interface AuthenticatedUserLookup {
    Optional<Integer> findUserIdBySubject(String subject);
}
