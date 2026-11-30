package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TutorJpaRepository extends JpaRepository<TutorEntity, Integer> {
    Optional<TutorEntity> findByUser_Id(Integer userId);
}
