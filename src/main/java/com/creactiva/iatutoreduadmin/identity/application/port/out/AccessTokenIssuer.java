package com.creactiva.iatutoreduadmin.identity.application.port.out;

import com.creactiva.iatutoreduadmin.identity.domain.Account;

public interface AccessTokenIssuer {
    IssuedToken issue(Account account);

    record IssuedToken(String value, long expiresInSeconds) { }
}
