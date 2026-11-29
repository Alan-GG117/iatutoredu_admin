package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.finance.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, Integer> {
    boolean existsByMembershipId(Integer membershipId);
    List<PaymentEntity> findByUserIdOrderByPaidAtDescIdDesc(Integer userId);
    Optional<PaymentEntity> findFirstByUserIdAndMembershipIdIsNotNullAndStatusOrderByPaidAtDescIdDesc(
            Integer userId, PaymentStatus status);

    /** SELECT ... FOR UPDATE: serializa los webhooks concurrentes de la misma sesion de Checkout. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentEntity p WHERE p.stripeSessionId = :sessionId")
    Optional<PaymentEntity> findForUpdateByStripeSessionId(@Param("sessionId") String sessionId);
}
