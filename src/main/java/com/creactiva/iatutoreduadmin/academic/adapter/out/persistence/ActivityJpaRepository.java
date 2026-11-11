package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActivityJpaRepository extends JpaRepository<ActivityEntity, Integer> {
    List<ActivityEntity> findByStudentIdOrderByIdAsc(Integer studentId);
    long countByStudentId(Integer studentId);
    long countByStudentIdAndStatus(Integer studentId, String status);
}
