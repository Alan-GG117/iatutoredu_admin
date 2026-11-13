package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SupportTicketJpaRepository extends JpaRepository<SupportTicketEntity, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM SupportTicketEntity t WHERE t.id = :id")
    Optional<SupportTicketEntity> findForUpdateById(@Param("id") Integer id);

    @Query("""
            SELECT t FROM SupportTicketEntity t
            WHERE (:status IS NULL OR t.status = :status)
            ORDER BY t.createdAt DESC, t.id DESC""")
    List<SupportTicketEntity> findAllByStatus(@Param("status") TicketStatus status);

    @Query("""
            SELECT t FROM SupportTicketEntity t
            WHERE t.studentId = :studentId AND (:status IS NULL OR t.status = :status)
            ORDER BY t.createdAt DESC, t.id DESC""")
    List<SupportTicketEntity> findByStudent(@Param("studentId") Integer studentId,
                                            @Param("status") TicketStatus status);

    List<SupportTicketEntity> findByCreatedAtGreaterThanEqualAndCreatedAtBeforeOrderByCreatedAtAsc(
            LocalDateTime from, LocalDateTime to);
}
