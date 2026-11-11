package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvaluationJpaRepository extends JpaRepository<EvaluationEntity, Integer> {
    List<EvaluationEntity> findByStudentIdOrderByIdAsc(Integer studentId);
}
