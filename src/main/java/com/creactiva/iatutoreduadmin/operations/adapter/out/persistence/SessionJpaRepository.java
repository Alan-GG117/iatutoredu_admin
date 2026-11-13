package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface SessionJpaRepository extends JpaRepository<SessionEntity, Integer> {
    /** Existe una sesion del tutor que se cruza con [start, end). */
    boolean existsByTutorIdAndStartAtBeforeAndEndAtAfter(Integer tutorId, LocalDateTime end, LocalDateTime start);
    boolean existsByStudentIdAndStartAtBeforeAndEndAtAfter(Integer studentId, LocalDateTime end, LocalDateTime start);
    List<SessionEntity> findByTutorIdAndStartAtBeforeAndEndAtAfterOrderByStartAtAsc(Integer tutorId,
                                                                                 LocalDateTime end,
                                                                                 LocalDateTime start);
    List<SessionEntity> findByStudentIdOrderByStartAtDesc(Integer studentId);
    List<SessionEntity> findByTutorIdOrderByStartAtDesc(Integer tutorId);
}
