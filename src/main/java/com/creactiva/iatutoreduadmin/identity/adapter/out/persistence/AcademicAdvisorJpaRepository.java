package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AcademicAdvisorJpaRepository extends JpaRepository<AcademicAdvisorEntity, Integer> {
    Optional<AcademicAdvisorEntity> findByUser_Id(Integer userId);
}
