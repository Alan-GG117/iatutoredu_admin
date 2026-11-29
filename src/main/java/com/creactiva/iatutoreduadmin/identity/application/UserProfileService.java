package com.creactiva.iatutoreduadmin.identity.application;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta de perfil: el propio usuario o un ADMIN. */
@Service
public class UserProfileService {
    private final IdentityPort identities;

    public UserProfileService(IdentityPort identities) {
        this.identities = identities;
    }

    @Transactional(readOnly = true)
    public Account getProfile(CurrentUser requester, Integer id) {
        if (!requester.isAdmin() && !requester.userId().equals(id)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "No se puede consultar el perfil de otro usuario.");
        }
        return identities.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "No se encontro el usuario."));
    }
}
