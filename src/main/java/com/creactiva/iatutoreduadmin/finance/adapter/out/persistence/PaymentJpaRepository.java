package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, Integer> {
    boolean existsByMembershipId(Integer membershipId);
    List<PaymentEntity> findByUserIdOrderByPaidAtDescIdDesc(Integer userId);
    Optional<PaymentEntity> findFirstByUserIdAndMembershipIdIsNotNullOrderByPaidAtDescIdDesc(Integer userId);
}
