package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WalletMovementJpaRepository extends JpaRepository<WalletMovementEntity, Integer> {
    List<WalletMovementEntity> findByWalletIdOrderByIdDesc(Integer walletId);
}
