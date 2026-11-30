package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.StaffAccount;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class IdentityPersistenceAdapter implements IdentityPort {
    private final UserJpaRepository users;
    private final RoleJpaRepository roles;
    private final StudentJpaRepository students;
    private final TutorJpaRepository tutors;
    private final AcademicAdvisorJpaRepository advisors;

    public IdentityPersistenceAdapter(UserJpaRepository users, RoleJpaRepository roles,
                                      StudentJpaRepository students, TutorJpaRepository tutors,
                                      AcademicAdvisorJpaRepository advisors) {
        this.users = users;
        this.roles = roles;
        this.students = students;
        this.tutors = tutors;
        this.advisors = advisors;
    }

    @Override
    public boolean emailExists(String email) {
        return users.existsByEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findById(Integer id) {
        return users.findById(id).map(this::toAccount);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findByAuth0Sub(String auth0Sub) {
        return users.findByAuth0Sub(auth0Sub).map(this::toAccount);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findByEmail(String email) {
        return users.findByEmail(email).map(this::toAccount);
    }

    @Override
    @Transactional
    public Account linkAuth0Sub(Integer userId, String auth0Sub) {
        UserEntity user = users.findById(userId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "No se encontro el usuario."));
        user.linkAuth0Sub(auth0Sub);
        return toAccount(users.saveAndFlush(user));
    }

    @Override
    @Transactional
    public Account createStudent(String auth0Sub, String name, String email, String academicProgram) {
        UserEntity user = users.saveAndFlush(new UserEntity(role(CurrentUser.STUDENT), auth0Sub, name, email));
        students.saveAndFlush(new StudentEntity(user, academicProgram));
        return toAccount(user);
    }

    @Override
    @Transactional
    public Account createAdmin(String auth0Sub, String name, String email) {
        return toAccount(users.saveAndFlush(new UserEntity(role(CurrentUser.ADMIN), auth0Sub, name, email)));
    }

    @Override
    @Transactional
    public StaffAccount createStaff(StaffRole staffRole, String auth0Sub, String name, String email,
                                    String profileValue) {
        UserEntity user = users.saveAndFlush(new UserEntity(role(staffRole.name()), auth0Sub, name, email));
        Integer profileId = switch (staffRole) {
            case TUTOR -> tutors.saveAndFlush(new TutorEntity(user, profileValue)).getId();
            case ASESOR_ACADEMICO -> advisors.saveAndFlush(new AcademicAdvisorEntity(user, profileValue)).getId();
        };
        return new StaffAccount(toAccount(user), staffRole, profileId);
    }

    private RoleEntity role(String name) {
        return roles.findByName(name).orElseThrow(() ->
                new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "El rol " + name + " no esta configurado."));
    }

    private Account toAccount(UserEntity user) {
        Optional<StudentEntity> student = students.findByUser_Id(user.getId());
        Optional<TutorEntity> tutor = tutors.findByUser_Id(user.getId());
        Optional<AcademicAdvisorEntity> advisor = advisors.findByUser_Id(user.getId());
        return new Account(user.getId(), user.getAuth0Sub(), user.getName(), user.getEmail(),
                user.getRole().getName(), student.map(StudentEntity::getStatus).orElse(null),
                student.map(StudentEntity::getId).orElse(null), tutor.map(TutorEntity::getId).orElse(null),
                advisor.map(AcademicAdvisorEntity::getId).orElse(null));
    }
}
