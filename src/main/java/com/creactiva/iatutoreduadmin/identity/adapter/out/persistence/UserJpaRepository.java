package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserJpaRepository extends JpaRepository<UserEntity, Integer> {
    boolean existsByEmail(String email);
    Optional<UserEntity> findByEmail(String email);
    Optional<UserEntity> findByAuth0Sub(String auth0Sub);

    @Query("select u.id from UserEntity u where u.auth0Sub = :auth0Sub")
    Optional<Integer> findIdByAuth0Sub(@Param("auth0Sub") String auth0Sub);

    /** {@code pattern} es un patron LIKE en minusculas con {@code !} como caracter de escape. */
    @EntityGraph(attributePaths = "role")
    @Query("""
            select u from UserEntity u
            where (:role is null or u.role.name = :role)
              and (:active is null or u.active = :active)
              and (:pattern is null or lower(u.name) like :pattern escape '!'
                   or lower(u.email) like :pattern escape '!')""")
    Page<UserEntity> search(@Param("role") String role, @Param("active") Boolean active,
                            @Param("pattern") String pattern, Pageable pageable);
}
