package com.creactiva.iatutoreduadmin.operations.application.port.out;

import com.creactiva.iatutoreduadmin.operations.domain.BillingMode;
import com.creactiva.iatutoreduadmin.operations.domain.ClosureReport;
import com.creactiva.iatutoreduadmin.operations.domain.TimeSlot;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringSession;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TutoringPort {
    boolean tutorHasOverlap(Integer tutorId, TimeSlot slot);
    boolean studentHasOverlap(Integer studentId, TimeSlot slot);

    /** Registra la reserva CONFIRMADA y su SESION PROGRAMADA. */
    TutoringSession book(Integer studentId, Integer tutorId, Integer subjectId, TimeSlot slot, int durationMinutes,
                         BillingMode billingMode, BigDecimal amount, String link, LocalDateTime bookedAt);

    Optional<TutoringSession> findSession(Integer sessionId);
    List<TutoringSession> findByStudent(Integer studentId);
    List<TutoringSession> findByTutor(Integer tutorId);

    /** Horarios ocupados del tutor que se cruzan con el rango indicado. */
    List<TimeSlot> findTutorBusySlots(Integer tutorId, TimeSlot range);

    /** Marca la sesion FINALIZADA y su reserva COMPLETA. */
    void finish(Integer sessionId);

    ClosureReport saveReport(ClosureReport report);
    Optional<ClosureReport> findReport(Integer sessionId);
}
