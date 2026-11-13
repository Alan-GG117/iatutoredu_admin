package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ClosureReportJpaRepository extends JpaRepository<ClosureReportEntity, Integer> {
    Optional<ClosureReportEntity> findBySessionId(Integer sessionId);
}
