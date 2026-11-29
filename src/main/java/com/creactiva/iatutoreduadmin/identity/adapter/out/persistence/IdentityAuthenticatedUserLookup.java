package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.shared.security.AuthenticatedUserLookup;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Resuelve el id de USUARIO a partir del {@code auth0_sub} para el contexto de seguridad. */
@Component
public class IdentityAuthenticatedUserLookup implements AuthenticatedUserLookup {
    private final UserJpaRepository users;

    public IdentityAuthenticatedUserLookup(UserJpaRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Integer> findUserIdBySubject(String subject) {
        return users.findIdByAuth0Sub(subject);
    }
}
