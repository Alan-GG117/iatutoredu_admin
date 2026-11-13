package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.operations.application.port.out.OperationsDirectoryPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.SupportTicketPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.TutoringPort;
import com.creactiva.iatutoreduadmin.operations.domain.BillingMode;
import com.creactiva.iatutoreduadmin.operations.domain.BookingStatus;
import com.creactiva.iatutoreduadmin.operations.domain.ClosureReport;
import com.creactiva.iatutoreduadmin.operations.domain.SessionStatus;
import com.creactiva.iatutoreduadmin.operations.domain.SupportTicket;
import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;
import com.creactiva.iatutoreduadmin.operations.domain.TimeSlot;
import com.creactiva.iatutoreduadmin.operations.domain.TutorSummary;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringSession;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class OperationsPersistenceAdapter implements OperationsDirectoryPort, TutoringPort, SupportTicketPort {
    private final EntityManager entityManager;
    private final BookingJpaRepository bookings;
    private final SessionJpaRepository sessions;
    private final ClosureReportJpaRepository reports;
    private final SupportTicketJpaRepository tickets;

    public OperationsPersistenceAdapter(EntityManager entityManager, BookingJpaRepository bookings,
                                        SessionJpaRepository sessions, ClosureReportJpaRepository reports,
                                        SupportTicketJpaRepository tickets) {
        this.entityManager = entityManager;
        this.bookings = bookings;
        this.sessions = sessions;
        this.reports = reports;
        this.tickets = tickets;
    }

    // --- Directorio (consulta directa: operaciones no depende de las entidades de otros modulos) ---

    @Override
    public Optional<Integer> findStudentIdByUserId(Integer userId) {
        return scalar("SELECT id_estudiante FROM ESTUDIANTE WHERE id_usuario = :id", userId);
    }

    @Override
    public Optional<Integer> findUserIdByStudentId(Integer studentId) {
        return scalar("SELECT id_usuario FROM ESTUDIANTE WHERE id_estudiante = :id", studentId);
    }

    @Override
    public Optional<Integer> findTutorIdByUserId(Integer userId) {
        return scalar("SELECT id_tutor FROM TUTOR WHERE id_usuario = :id", userId);
    }

    @Override
    public Optional<Integer> findAdvisorIdByUserId(Integer userId) {
        return scalar("SELECT id_asesor FROM ASESOR_ACADEMICO WHERE id_usuario = :id", userId);
    }

    @Override
    public boolean advisorExists(Integer advisorId) {
        return scalar("SELECT id_asesor FROM ASESOR_ACADEMICO WHERE id_asesor = :id", advisorId).isPresent();
    }

    @Override
    public Optional<Integer> findCrmAdvisorId(Integer studentId) {
        return scalar("SELECT id_asesor FROM CRM_EXPEDIENTE WHERE id_estudiante = :id AND id_asesor IS NOT NULL",
                studentId);
    }

    @Override
    public boolean tutorExists(Integer tutorId) {
        return scalar("SELECT id_tutor FROM TUTOR WHERE id_tutor = :id", tutorId).isPresent();
    }

    @Override
    public boolean subjectExists(Integer subjectId) {
        return scalar("SELECT id_materia FROM MATERIA WHERE id_materia = :id", subjectId).isPresent();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<TutorSummary> findTutors() {
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT t.id_tutor, u.nombre, t.especialidad
                FROM TUTOR t JOIN USUARIO u ON u.id_usuario = t.id_usuario
                ORDER BY u.nombre, t.id_tutor""").getResultList();
        return rows.stream()
                .map(row -> new TutorSummary(((Number) row[0]).intValue(), (String) row[1], (String) row[2]))
                .toList();
    }

    @Override
    @Transactional
    public boolean lockTutor(Integer tutorId) {
        return scalar("SELECT id_tutor FROM TUTOR WHERE id_tutor = :id FOR UPDATE", tutorId).isPresent();
    }

    @Override
    @Transactional
    public void lockStudent(Integer studentId) {
        scalar("SELECT id_estudiante FROM ESTUDIANTE WHERE id_estudiante = :id FOR UPDATE", studentId);
    }

    // --- Reservas y sesiones ---

    @Override
    public boolean tutorHasOverlap(Integer tutorId, TimeSlot slot) {
        return sessions.existsByTutorIdAndStartAtBeforeAndEndAtAfter(tutorId, slot.end(), slot.start());
    }

    @Override
    public boolean studentHasOverlap(Integer studentId, TimeSlot slot) {
        return sessions.existsByStudentIdAndStartAtBeforeAndEndAtAfter(studentId, slot.end(), slot.start());
    }

    @Override
    @Transactional
    public TutoringSession book(Integer studentId, Integer tutorId, Integer subjectId, TimeSlot slot,
                                int durationMinutes, BillingMode billingMode, BigDecimal amount, String link,
                                LocalDateTime bookedAt) {
        BookingEntity booking = bookings.save(new BookingEntity(studentId, tutorId, subjectId, slot.start(),
                durationMinutes, billingMode, amount, bookedAt));
        return toSession(sessions.save(new SessionEntity(booking, slot.end(), link)));
    }

    @Override
    public Optional<TutoringSession> findSession(Integer sessionId) {
        return sessions.findById(sessionId).map(this::toSession);
    }

    @Override
    public List<TutoringSession> findByStudent(Integer studentId) {
        return sessions.findByStudentIdOrderByStartAtDesc(studentId).stream().map(this::toSession).toList();
    }

    @Override
    public List<TutoringSession> findByTutor(Integer tutorId) {
        return sessions.findByTutorIdOrderByStartAtDesc(tutorId).stream().map(this::toSession).toList();
    }

    @Override
    public List<TimeSlot> findTutorBusySlots(Integer tutorId, TimeSlot range) {
        return sessions.findByTutorIdAndStartAtBeforeAndEndAtAfterOrderByStartAtAsc(tutorId, range.end(),
                        range.start()).stream()
                .map(session -> new TimeSlot(session.getStartAt(), session.getEndAt()))
                .toList();
    }

    @Override
    @Transactional
    public void finish(Integer sessionId) {
        SessionEntity session = sessions.findById(sessionId)
                .orElseThrow(() -> new IllegalStateException("Sesion inexistente: " + sessionId));
        session.setStatus(SessionStatus.FINALIZADA);
        if (session.getBooking() != null) {
            session.getBooking().setStatus(BookingStatus.COMPLETA);
            bookings.save(session.getBooking());
        }
        sessions.save(session);
    }

    @Override
    @Transactional
    public ClosureReport saveReport(ClosureReport report) {
        return toReport(reports.saveAndFlush(new ClosureReportEntity(report.sessionId(), report.authorUserId(),
                report.topics(), report.obstacles(), report.suggestedActivities(), report.comprehension(),
                report.continuityRequired(), report.recordedAt())));
    }

    @Override
    public Optional<ClosureReport> findReport(Integer sessionId) {
        return reports.findBySessionId(sessionId).map(this::toReport);
    }

    // --- Soporte ---

    @Override
    @Transactional
    public SupportTicket save(SupportTicket ticket) {
        SupportTicketEntity entity = ticket.id() == null
                ? new SupportTicketEntity(ticket.studentId(), ticket.description(), ticket.createdAt())
                : tickets.findById(ticket.id())
                    .orElseThrow(() -> new IllegalStateException("Ticket inexistente: " + ticket.id()));
        entity.apply(ticket.status(), ticket.priority(), ticket.advisorId(), ticket.response(), ticket.assignedAt(),
                ticket.firstResponseAt(), ticket.closedAt());
        return toTicket(tickets.save(entity));
    }

    @Override
    public Optional<SupportTicket> findById(Integer id) {
        return tickets.findById(id).map(this::toTicket);
    }

    @Override
    @Transactional
    public Optional<SupportTicket> lockById(Integer id) {
        return tickets.findForUpdateById(id).map(this::toTicket);
    }

    @Override
    public List<SupportTicket> findAll(TicketStatus status) {
        return tickets.findAllByStatus(status).stream().map(this::toTicket).toList();
    }

    @Override
    public List<SupportTicket> findByStudent(Integer studentId, TicketStatus status) {
        return tickets.findByStudent(studentId, status).stream().map(this::toTicket).toList();
    }

    @Override
    public List<SupportTicket> findCreatedBetween(LocalDateTime from, LocalDateTime to) {
        return tickets.findByCreatedAtGreaterThanEqualAndCreatedAtBeforeOrderByCreatedAtAsc(from, to).stream()
                .map(this::toTicket).toList();
    }

    private Optional<Integer> scalar(String query, Integer id) {
        return entityManager.createNativeQuery(query).setParameter("id", id).getResultStream()
                .map(value -> ((Number) value).intValue()).findFirst();
    }

    private TutoringSession toSession(SessionEntity session) {
        BookingEntity booking = session.getBooking();
        if (booking == null) {
            // Sesiones anteriores a la fase 5 o cuya reserva se elimino: sin datos de cobro ni materia.
            int minutes = (int) Duration.between(session.getStartAt(), session.getEndAt()).toMinutes();
            return new TutoringSession(session.getId(), null, session.getStudentId(), session.getTutorId(), null,
                    session.getStartAt(), session.getEndAt(), minutes, session.getStatus(), null, session.getLink(),
                    null, null, null);
        }
        return new TutoringSession(session.getId(), booking.getId(), session.getStudentId(), session.getTutorId(),
                booking.getSubjectId(), session.getStartAt(), session.getEndAt(), booking.getDurationMinutes(),
                session.getStatus(), booking.getStatus(), session.getLink(), booking.getBillingMode(),
                booking.getAmount(), booking.getCreatedAt());
    }

    private ClosureReport toReport(ClosureReportEntity entity) {
        return new ClosureReport(entity.getId(), entity.getSessionId(), entity.getAuthorUserId(), entity.getTopics(),
                entity.getObstacles(), entity.getSuggestedActivities(), entity.getComprehension(),
                entity.getContinuityRequired(), entity.getRecordedAt());
    }

    private SupportTicket toTicket(SupportTicketEntity entity) {
        return new SupportTicket(entity.getId(), entity.getStudentId(), entity.getAdvisorId(), entity.getStatus(),
                entity.getPriority(), entity.getDescription(), entity.getResponse(), entity.getCreatedAt(),
                entity.getAssignedAt(), entity.getFirstResponseAt(), entity.getClosedAt());
    }
}
