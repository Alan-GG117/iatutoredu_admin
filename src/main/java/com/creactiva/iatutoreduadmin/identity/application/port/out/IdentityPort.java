package com.creactiva.iatutoreduadmin.identity.application.port.out;

import com.creactiva.iatutoreduadmin.identity.domain.Account;

import java.util.Optional;

public interface IdentityPort {
    boolean emailExists(String email);
    Account createStudent(String name, String email, String passwordHash, String program);
    Optional<Account> findByEmail(String email);
    Optional<Account> findById(Integer id);
}
