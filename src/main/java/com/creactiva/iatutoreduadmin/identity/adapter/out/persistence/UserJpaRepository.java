package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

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
}
