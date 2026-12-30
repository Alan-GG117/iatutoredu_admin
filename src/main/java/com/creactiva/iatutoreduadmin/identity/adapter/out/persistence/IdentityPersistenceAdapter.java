package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.identity.application.port.out.IdentityPort;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import com.creactiva.iatutoreduadmin.identity.domain.StaffAccount;
import com.creactiva.iatutoreduadmin.identity.domain.StaffRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserPage;
import com.creactiva.iatutoreduadmin.identity.domain.UserRole;
import com.creactiva.iatutoreduadmin.identity.domain.UserSummary;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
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
        UserEntity user = user(userId);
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
            case ADMIN -> null;
        };
        return new StaffAccount(toAccount(user), staffRole, profileId);
    }

    @Override
    @Transactional(readOnly = true)
    public UserPage search(UserRole role, Boolean active, String text, int page, int size) {
        Page<UserEntity> found = users.search(role == null ? null : role.name(), active, likePattern(text),
                PageRequest.of(page, size, Sort.by("id")));
        return new UserPage(found.map(user -> new UserSummary(user.getId(), user.getName(), user.getEmail(),
                user.getRole().getName(), user.isActive())).getContent(),
                page, size, found.getTotalElements(), found.getTotalPages());
    }

    @Override
    @Transactional
    public Account updateProfile(Integer userId, String name, String email) {
        UserEntity user = user(userId);
        user.updateProfile(name, email);
        return toAccount(users.saveAndFlush(user));
    }

    @Override
    @Transactional
    public Account updateActive(Integer userId, boolean active) {
        UserEntity user = user(userId);
        user.changeActive(active);
        return toAccount(users.saveAndFlush(user));
    }

    @Override
    @Transactional
    public Account changeRole(Integer userId, UserRole newRole, String pendingProfileValue) {
        UserEntity user = user(userId);
        user.changeRole(role(newRole.name()));
        users.saveAndFlush(user);
        switch (newRole) {
            case ESTUDIANTE -> {
                if (students.findByUser_Id(userId).isEmpty()) {
                    students.saveAndFlush(new StudentEntity(user, pendingProfileValue));
                }
            }
            case TUTOR -> {
                if (tutors.findByUser_Id(userId).isEmpty()) {
                    tutors.saveAndFlush(new TutorEntity(user, pendingProfileValue));
                }
            }
            case ASESOR_ACADEMICO -> {
                if (advisors.findByUser_Id(userId).isEmpty()) {
                    advisors.saveAndFlush(new AcademicAdvisorEntity(user, pendingProfileValue));
                }
            }
            case ADMIN -> { /* Sin perfil especializado. */ }
        }
        return toAccount(user);
    }

    /** Busqueda literal: escapa los comodines de LIKE con {@code !}. */
    private static String likePattern(String text) {
        if (text == null) return null;
        String literal = text.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + literal + "%";
    }

    private UserEntity user(Integer id) {
        return users.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "No se encontro el usuario."));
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
                advisor.map(AcademicAdvisorEntity::getId).orElse(null), user.isActive());
    }
}
