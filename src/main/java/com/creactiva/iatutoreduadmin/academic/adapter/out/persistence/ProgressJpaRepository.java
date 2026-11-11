package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProgressJpaRepository extends JpaRepository<ProgressEntity, Integer> {
    Optional<ProgressEntity> findFirstByStudentIdOrderByIdAsc(Integer studentId);
}
