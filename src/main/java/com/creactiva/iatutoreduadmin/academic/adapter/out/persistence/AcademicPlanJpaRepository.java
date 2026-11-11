package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AcademicPlanJpaRepository extends JpaRepository<AcademicPlanEntity, Integer> {
    Optional<AcademicPlanEntity> findFirstByStudentIdOrderByIdAsc(Integer studentId);
}
