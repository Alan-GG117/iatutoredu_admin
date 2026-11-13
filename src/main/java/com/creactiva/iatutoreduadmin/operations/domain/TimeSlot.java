package com.creactiva.iatutoreduadmin.operations.domain;

import java.time.LocalDateTime;

/** Intervalo semiabierto [start, end) de una sesion. */
public record TimeSlot(LocalDateTime start, LocalDateTime end) {
    public TimeSlot {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException("El fin del horario debe ser posterior al inicio.");
        }
    }

    public static TimeSlot of(LocalDateTime start, int minutes) {
        return new TimeSlot(start, start.plusMinutes(minutes));
    }

    public boolean overlaps(TimeSlot other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }
}
