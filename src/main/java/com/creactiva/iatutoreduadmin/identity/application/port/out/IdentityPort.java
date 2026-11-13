package com.creactiva.iatutoreduadmin.identity.application.port.out;

import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.TutorAccount;

import java.util.Optional;

public interface IdentityPort {
    boolean emailExists(String email);
    Account createStudent(String name, String email, String passwordHash, String program);
    TutorAccount createTutor(String name, String email, String passwordHash, String specialty);
    Optional<Account> findByEmail(String email);
    Optional<Account> findById(Integer id);
}
