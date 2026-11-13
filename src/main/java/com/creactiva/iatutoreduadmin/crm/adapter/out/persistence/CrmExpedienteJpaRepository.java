package com.creactiva.iatutoreduadmin.crm.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CrmExpedienteJpaRepository extends JpaRepository<CrmExpedienteEntity, Integer> {
    Optional<CrmExpedienteEntity> findByStudentId(Integer studentId);
}
