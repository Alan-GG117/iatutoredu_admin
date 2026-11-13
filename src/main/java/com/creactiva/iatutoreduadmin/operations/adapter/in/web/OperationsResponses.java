package com.creactiva.iatutoreduadmin.operations.adapter.in.web;

import com.creactiva.iatutoreduadmin.operations.application.SupportTicketService;
import com.creactiva.iatutoreduadmin.operations.domain.BillingMode;
import com.creactiva.iatutoreduadmin.operations.domain.BookingStatus;
import com.creactiva.iatutoreduadmin.operations.domain.ClosureReport;
import com.creactiva.iatutoreduadmin.operations.domain.SessionStatus;
import com.creactiva.iatutoreduadmin.operations.domain.SlaReport;
import com.creactiva.iatutoreduadmin.operations.domain.SupportTicket;
import com.creactiva.iatutoreduadmin.operations.domain.TicketPriority;
import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;
import com.creactiva.iatutoreduadmin.operations.domain.TimeSlot;
import com.creactiva.iatutoreduadmin.operations.domain.TutorSummary;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringSession;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class OperationsResponses {
    private OperationsResponses() { }

    public record TutorItemResponse(Integer tutorId, String name, String specialty) {
        static TutorItemResponse from(TutorSummary tutor) {
            return new TutorItemResponse(tutor.tutorId(), tutor.name(), tutor.specialty());
        }
    }

    public record BusySlotResponse(LocalDateTime startAt, LocalDateTime endAt) {
        static BusySlotResponse from(TimeSlot slot) {
            return new BusySlotResponse(slot.start(), slot.end());
        }
    }

    public record SessionResponse(Integer sessionId, Integer bookingId, Integer studentId, Integer tutorId,
                                  Integer subjectId, LocalDateTime startAt, LocalDateTime endAt,
                                  int durationMinutes, SessionStatus status, BookingStatus bookingStatus,
                                  String link, BillingMode billingMode, BigDecimal amount,
                                  LocalDateTime bookedAt) {
        static SessionResponse from(TutoringSession session) {
            return new SessionResponse(session.id(), session.bookingId(), session.studentId(), session.tutorId(),
                    session.subjectId(), session.startAt(), session.endAt(), session.durationMinutes(),
                    session.status(), session.bookingStatus(), session.link(), session.billingMode(),
                    session.amount(), session.bookedAt());
        }
    }

    public record ClosureReportResponse(Integer id, Integer sessionId, Integer authorUserId, String topics,
                                        String obstacles, String suggestedActivities, String comprehension,
                                        boolean continuityRequired, LocalDateTime recordedAt) {
        static ClosureReportResponse from(ClosureReport report) {
            return new ClosureReportResponse(report.id(), report.sessionId(), report.authorUserId(), report.topics(),
                    report.obstacles(), report.suggestedActivities(), report.comprehension(),
                    report.continuityRequired(), report.recordedAt());
        }
    }

    /** Ticket con su tiempo de atencion (hasta el cierre o hasta la consulta) y si cumple el SLA de 24 h. */
    public record TicketResponse(Integer id, Integer studentId, Integer advisorId, TicketStatus status,
                                 TicketPriority priority, String description, String response,
                                 LocalDateTime createdAt, LocalDateTime assignedAt, LocalDateTime firstResponseAt,
                                 LocalDateTime closedAt, long elapsedMinutes, boolean withinSla) {
        static TicketResponse from(SupportTicket ticket, LocalDateTime now) {
            return new TicketResponse(ticket.id(), ticket.studentId(), ticket.advisorId(), ticket.status(),
                    ticket.priority(), ticket.description(), ticket.response(), ticket.createdAt(),
                    ticket.assignedAt(), ticket.firstResponseAt(), ticket.closedAt(),
                    ticket.elapsed(now).toMinutes(), ticket.withinSla(now));
        }
    }

    public record SlaResponse(long targetHours, LocalDateTime from, LocalDateTime to, int total, int closed,
                              int closedWithinSla, int closedOutsideSla, int open, int openOverdue,
                              BigDecimal averageResolutionHours, BigDecimal compliancePercent) {
        static SlaResponse from(SupportTicketService.SlaResult result) {
            SlaReport report = result.report();
            return new SlaResponse(SupportTicket.SLA_TARGET.toHours(), result.from(), result.to(), report.total(),
                    report.closed(),
                    report.closedWithinSla(), report.closedOutsideSla(), report.open(), report.openOverdue(),
                    report.averageResolutionHours(), report.compliancePercent());
        }
    }
}
