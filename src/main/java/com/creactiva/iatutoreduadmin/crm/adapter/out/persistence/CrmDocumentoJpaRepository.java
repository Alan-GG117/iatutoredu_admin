package com.creactiva.iatutoreduadmin.crm.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CrmDocumentoJpaRepository extends JpaRepository<CrmDocumentoEntity, Integer> {
    List<CrmDocumentoEntity> findByStudentIdOrderByIdAsc(Integer studentId);
    Optional<CrmDocumentoEntity> findByIdAndStudentId(Integer id, Integer studentId);
}
