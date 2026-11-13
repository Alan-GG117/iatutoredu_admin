package com.creactiva.iatutoreduadmin.operations.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Sesion de tutoria junto con los datos de la reserva que la origino (RESERVA_HORA_TUTOR + SESION).
 * {@code amount} es 0 cuando la cubre la membresia.
 */
public record TutoringSession(Integer id, Integer bookingId, Integer studentId, Integer tutorId, Integer subjectId,
                              LocalDateTime startAt, LocalDateTime endAt, int durationMinutes,
                              SessionStatus status, BookingStatus bookingStatus, String link,
                              BillingMode billingMode, BigDecimal amount, LocalDateTime bookedAt) {

    public TimeSlot slot() {
        return new TimeSlot(startAt, endAt);
    }
}
