package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface WalletJpaRepository extends JpaRepository<WalletEntity, Integer> {
    Optional<WalletEntity> findByStudentId(Integer studentId);

    /** SELECT ... FOR UPDATE: serializa las variaciones de saldo del mismo monedero. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM WalletEntity w WHERE w.studentId = :studentId")
    Optional<WalletEntity> findForUpdateByStudentId(@Param("studentId") Integer studentId);
}
