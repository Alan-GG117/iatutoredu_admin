package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubjectJpaRepository extends JpaRepository<SubjectEntity, Integer> {
    List<SubjectEntity> findAllByOrderByNameAsc();
}
