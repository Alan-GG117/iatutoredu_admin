package com.creactiva.iatutoreduadmin.operations.domain;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Ticket de soporte atendido por un asesor (RF-28). El SLA se mide desde la creacion hasta el cierre;
 * mientras siga abierto se mide hasta el instante de consulta (RF-29). Es inmutable: cada transicion
 * devuelve un nuevo estado.
 */
public record SupportTicket(Integer id, Integer studentId, Integer advisorId, TicketStatus status,
                            TicketPriority priority, String description, String response,
                            LocalDateTime createdAt, LocalDateTime assignedAt, LocalDateTime firstResponseAt,
                            LocalDateTime closedAt) {
    /** Meta documentada: atencion en menos de 24 horas. */
    public static final Duration SLA_TARGET = Duration.ofHours(24);

    public static SupportTicket open(Integer studentId, String description, LocalDateTime now) {
        return open(studentId, description, TicketPriority.MEDIA, now);
    }

    public static SupportTicket open(Integer studentId, String description, TicketPriority priority,
                                     LocalDateTime now) {
        return new SupportTicket(null, studentId, null, TicketStatus.ABIERTO, priority, description,
                null, now, null, null, null);
    }

    public boolean isClosed() {
        return status == TicketStatus.CERRADO;
    }

    /** Asigna o reasigna al asesor. La fecha de asignacion conserva la primera asignacion. */
    public SupportTicket assign(Integer newAdvisorId, TicketPriority newPriority, LocalDateTime now) {
        requireOpen();
        return new SupportTicket(id, studentId, newAdvisorId, status,
                newPriority == null ? priority : newPriority, description, response, createdAt,
                assignedAt == null ? now : assignedAt, firstResponseAt, closedAt);
    }

    /** Registra la respuesta del asesor. La primera respuesta fija su hora y pasa el ticket a EN_REVISION. */
    public SupportTicket respond(String text, LocalDateTime now) {
        requireOpen();
        if (advisorId == null) {
            throw new IllegalStateException("El ticket no tiene asesor asignado.");
        }
        return new SupportTicket(id, studentId, advisorId, TicketStatus.EN_REVISION, priority, description, text,
                createdAt, assignedAt, firstResponseAt == null ? now : firstResponseAt, closedAt);
    }

    public SupportTicket close(LocalDateTime now) {
        requireOpen();
        if (response == null) {
            throw new IllegalStateException("El ticket debe tener una respuesta antes de cerrarse.");
        }
        return new SupportTicket(id, studentId, advisorId, TicketStatus.CERRADO, priority, description, response,
                createdAt, assignedAt, firstResponseAt, now);
    }

    /** Tiempo de atencion: hasta el cierre o, si sigue abierto, hasta {@code now}. */
    public Duration elapsed(LocalDateTime now) {
        return Duration.between(createdAt, closedAt != null ? closedAt : now);
    }

    /** Cumple el SLA si el tiempo de atencion es estrictamente menor a 24 horas. */
    public boolean withinSla(LocalDateTime now) {
        return elapsed(now).compareTo(SLA_TARGET) < 0;
    }

    private void requireOpen() {
        if (isClosed()) {
            throw new IllegalStateException("El ticket ya esta cerrado.");
        }
    }
}
