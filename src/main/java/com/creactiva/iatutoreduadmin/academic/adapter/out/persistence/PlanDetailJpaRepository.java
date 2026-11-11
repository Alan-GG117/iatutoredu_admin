package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanDetailJpaRepository extends JpaRepository<PlanDetailEntity, Integer> {
    boolean existsBySubject_Id(Integer subjectId);
}
