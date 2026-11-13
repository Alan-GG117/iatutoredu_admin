package com.creactiva.iatutoreduadmin.crm.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CrmTransicionJpaRepository extends JpaRepository<CrmTransicionEntity, Integer> {
    List<CrmTransicionEntity> findByExpedienteIdOrderByIdAsc(Integer expedienteId);
}
