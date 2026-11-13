package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MembershipJpaRepository extends JpaRepository<MembershipEntity, Integer> {
    List<MembershipEntity> findAllByOrderByIdAsc();
}
