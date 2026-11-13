package com.creactiva.iatutoreduadmin.operations.adapter.in.web;

import com.creactiva.iatutoreduadmin.operations.domain.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class OperationsRequests {
    private OperationsRequests() { }

    /** Reserva de tutoria. La duracion se valida contra el minimo (15) y el maximo configurado. */
    public record BookingRequest(@NotNull Integer tutorId, @NotNull Integer subjectId,
                                 @NotNull LocalDateTime startAt, @NotNull Integer durationMinutes) { }

    /** Informe de cierre (RF-24): todos los campos son obligatorios. */
    public record ClosureReportRequest(
            @NotBlank @Size(max = 2000) String topics,
            @NotBlank @Size(max = 2000) String obstacles,
            @NotBlank @Size(max = 2000) String suggestedActivities,
            @NotBlank @Size(max = 500) String comprehension,
            @NotNull Boolean continuityRequired) { }

    public record TicketRequest(@NotBlank @Size(max = 2000) String description) { }

    /** Prioridad opcional: si se omite se conserva la actual. */
    public record AssignmentRequest(@NotNull Integer advisorId, TicketPriority priority) { }

    public record TicketAnswerRequest(@NotBlank @Size(max = 2000) String response) { }
}
