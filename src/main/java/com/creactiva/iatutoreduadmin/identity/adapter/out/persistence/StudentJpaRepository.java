package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudentJpaRepository extends JpaRepository<StudentEntity, Integer> {
    Optional<StudentEntity> findByUser_Id(Integer userId);
}
