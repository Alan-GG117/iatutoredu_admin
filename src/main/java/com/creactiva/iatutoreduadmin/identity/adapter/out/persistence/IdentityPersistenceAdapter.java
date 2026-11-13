package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.TutorAccount;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class IdentityPersistenceAdapter implements IdentityPort {
    private static final String STUDENT_ROLE = "ESTUDIANTE";
    private static final String TUTOR_ROLE = "TUTOR";
    private final UserJpaRepository users;
    private final RoleJpaRepository roles;
    private final StudentJpaRepository students;
    private final TutorJpaRepository tutors;

    public IdentityPersistenceAdapter(UserJpaRepository users, RoleJpaRepository roles,
                                      StudentJpaRepository students, TutorJpaRepository tutors) {
        this.users = users;
        this.roles = roles;
        this.students = students;
        this.tutors = tutors;
    }

    @Override
    public boolean emailExists(String email) {
        return users.existsByEmail(email);
    }

    @Override
    @Transactional
    public Account createStudent(String name, String email, String passwordHash, String program) {
        RoleEntity role = roles.findByName(STUDENT_ROLE).orElseThrow(() ->
                new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "El rol ESTUDIANTE no esta configurado."));
        UserEntity user = users.save(new UserEntity(role, name, email, passwordHash));
        StudentEntity student = students.save(new StudentEntity(user, program));
        return toAccount(user, student.getStatus());
    }

    @Override
    @Transactional
    public TutorAccount createTutor(String name, String email, String passwordHash, String specialty) {
        RoleEntity role = roles.findByName(TUTOR_ROLE).orElseThrow(() ->
                new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "El rol TUTOR no esta configurado."));
        UserEntity user = users.save(new UserEntity(role, name, email, passwordHash));
        TutorEntity tutor = tutors.save(new TutorEntity(user, specialty));
        return new TutorAccount(toAccount(user, null), tutor.getId(), tutor.getSpecialty());
    }

    @Override
    public Optional<Account> findByEmail(String email) {
        return users.findByEmail(email).map(this::toAccount);
    }

    @Override
    public Optional<Account> findById(Integer id) {
        return users.findById(id).map(this::toAccount);
    }

    private Account toAccount(UserEntity user) {
        String status = STUDENT_ROLE.equals(user.getRole().getName())
                ? students.findByUser_Id(user.getId()).map(StudentEntity::getStatus).orElse(null)
                : null;
        return toAccount(user, status);
    }

    private Account toAccount(UserEntity user, String studentStatus) {
        return new Account(user.getId(), user.getName(), user.getEmail(), user.getPasswordHash(),
                user.getRole().getName(), studentStatus);
    }
}
