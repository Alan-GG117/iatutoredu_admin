package com.creactiva.iatutoreduadmin.operations.application;

import com.creactiva.iatutoreduadmin.operations.application.port.out.OperationsDirectoryPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.SupportTicketPort;
import com.creactiva.iatutoreduadmin.operations.domain.SlaReport;
import com.creactiva.iatutoreduadmin.operations.domain.SupportTicket;
import com.creactiva.iatutoreduadmin.operations.domain.TicketPriority;
import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Mesa de ayuda asincrona (RF-28) con medicion de SLA (RF-29). El estudiante abre el ticket; ADMIN lo
 * asigna a cualquier asesor y un asesor puede asignarselo a si mismo; el asesor asignado (o ADMIN)
 * responde y cierra. El SLA va de la creacion al cierre, con meta menor a 24 horas.
 */
@Service
public class SupportTicketService {
    private static final Duration DEFAULT_SLA_RANGE = Duration.ofDays(30);

    private final SupportTicketPort tickets;
    private final OperationsDirectoryPort directory;
    private final OperationsAccessPolicy access;
    private final Clock clock;

    @Autowired
    public SupportTicketService(SupportTicketPort tickets, OperationsDirectoryPort directory,
                                OperationsAccessPolicy access) {
        this(tickets, directory, access, Clock.systemDefaultZone());
    }

    SupportTicketService(SupportTicketPort tickets, OperationsDirectoryPort directory, OperationsAccessPolicy access,
                         Clock clock) {
        this.tickets = tickets;
        this.directory = directory;
        this.access = access;
        this.clock = clock;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    @Transactional
    public SupportTicket open(CurrentUser user, String description) {
        Integer studentId = access.currentStudentId(user);
        return tickets.save(SupportTicket.open(studentId, description.trim(), now()));
    }

    /**
     * Ticket derivado por el agente IA (RF-28, evento TutorHumanoSolicitado): prioridad MEDIA, sin asignar.
     * Caso de uso interno sin permisos de usuario; la integracion ya autentico al servicio.
     */
    @Transactional
    public SupportTicket openFromAgent(Integer studentId, String description) {
        requireStudent(studentId);
        return tickets.save(SupportTicket.open(studentId, description, now()));
    }

    /**
     * Alerta de riesgo de abandono (evento RiesgoAbandonoDetectado): ticket de prioridad ALTA asignado al
     * asesor del expediente CRM si tiene uno; si no, queda sin asignar para que ADMIN lo reparta.
     */
    @Transactional
    public SupportTicket openDropoutAlert(Integer studentId, String description) {
        requireStudent(studentId);
        LocalDateTime now = now();
        SupportTicket ticket = SupportTicket.open(studentId, description, TicketPriority.ALTA, now);
        return tickets.save(directory.findCrmAdvisorId(studentId)
                .map(advisorId -> ticket.assign(advisorId, null, now))
                .orElse(ticket));
    }

    private void requireStudent(Integer studentId) {
        if (directory.findUserIdByStudentId(studentId).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el estudiante.");
        }
    }

    /** El estudiante ve sus tickets; ASESOR y ADMIN ven todos. */
    @Transactional(readOnly = true)
    public List<SupportTicket> list(CurrentUser user, TicketStatus status) {
        if (user.isAdvisorOrAdmin()) {
            return tickets.findAll(status);
        }
        return tickets.findByStudent(access.currentStudentId(user), status);
    }

    @Transactional(readOnly = true)
    public SupportTicket ticket(CurrentUser user, Integer ticketId) {
        SupportTicket ticket = find(ticketId);
        if (!user.isAdvisorOrAdmin() && !ticket.studentId().equals(access.currentStudentId(user))) {
            throw access.forbidden();
        }
        return ticket;
    }

    @Transactional
    public SupportTicket assign(CurrentUser user, Integer ticketId, Integer advisorId, TicketPriority priority) {
        if (!user.isAdmin()) {
            Integer ownAdvisorId = access.currentAdvisorIdOrNull(user);
            if (ownAdvisorId == null || !ownAdvisorId.equals(advisorId)) {
                throw access.forbidden();
            }
        }
        if (!directory.advisorExists(advisorId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el asesor.");
        }
        return transition(ticketId, ticket -> ticket.assign(advisorId, priority, now()));
    }

    @Transactional
    public SupportTicket respond(CurrentUser user, Integer ticketId, String response) {
        return transition(ticketId, ticket -> {
            requireAssignedAdvisorOrAdmin(user, ticket);
            return ticket.respond(response.trim(), now());
        });
    }

    @Transactional
    public SupportTicket close(CurrentUser user, Integer ticketId) {
        return transition(ticketId, ticket -> {
            requireAssignedAdvisorOrAdmin(user, ticket);
            return ticket.close(now());
        });
    }

    /** Indicadores de los tickets creados en [from, to); por omision, los ultimos 30 dias. */
    @Transactional(readOnly = true)
    public SlaResult sla(CurrentUser user, LocalDateTime from, LocalDateTime to) {
        access.requireStaff(user);
        LocalDateTime now = now();
        LocalDateTime end = to != null ? to : now;
        LocalDateTime start = from != null ? from : end.minus(DEFAULT_SLA_RANGE);
        if (!end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El rango de consulta debe ser positivo.");
        }
        return new SlaResult(start, end, SlaReport.of(tickets.findCreatedBetween(start, end), now));
    }

    public record SlaResult(LocalDateTime from, LocalDateTime to, SlaReport report) { }

    private void requireAssignedAdvisorOrAdmin(CurrentUser user, SupportTicket ticket) {
        if (user.isAdmin()) {
            return;
        }
        Integer ownAdvisorId = access.currentAdvisorIdOrNull(user);
        if (ownAdvisorId == null || !ownAdvisorId.equals(ticket.advisorId())) {
            throw access.forbidden();
        }
    }

    /** Aplica la transicion sobre el ticket bloqueado; las reglas de estado violadas responden 409. */
    private SupportTicket transition(Integer ticketId, UnaryOperator<SupportTicket> change) {
        SupportTicket current = tickets.lockById(ticketId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro el ticket."));
        try {
            return tickets.save(change.apply(current));
        } catch (IllegalStateException exception) {
            throw new ApiException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }

    private SupportTicket find(Integer ticketId) {
        return tickets.findById(ticketId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro el ticket."));
    }
}
