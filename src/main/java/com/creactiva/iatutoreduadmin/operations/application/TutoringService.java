package com.creactiva.iatutoreduadmin.operations.application;

import com.creactiva.iatutoreduadmin.operations.application.port.out.OperationsDirectoryPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.SessionLinkPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.TutoringBillingPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.TutoringPort;
import com.creactiva.iatutoreduadmin.operations.domain.BillingMode;
import com.creactiva.iatutoreduadmin.operations.domain.TimeSlot;
import com.creactiva.iatutoreduadmin.operations.domain.TutorSummary;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringRules;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringSession;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Agenda de tutorias con tutores humanos (RF-25, RF-26, RF-27). No hay disponibilidad declarada por el
 * tutor: el estudiante consulta los horarios ocupados y cualquier horario futuro sin traslape es valido.
 * Con suscripcion vigente la sesion queda cubierta por la membresia; si no, se retiene del monedero
 * precio por minuto x minutos reservados. No hay cancelaciones en esta fase.
 */
@Service
public class TutoringService {
    /** Rango maximo que se puede consultar de la agenda de un tutor. */
    static final Duration MAX_AGENDA_RANGE = Duration.ofDays(31);
    private static final Duration DEFAULT_AGENDA_RANGE = Duration.ofDays(30);

    private final TutoringPort tutoring;
    private final OperationsDirectoryPort directory;
    private final TutoringBillingPort billing;
    private final SessionLinkPort links;
    private final OperationsAccessPolicy access;
    private final TutoringSettings settings;
    private final Clock clock;

    @Autowired
    public TutoringService(TutoringPort tutoring, OperationsDirectoryPort directory, TutoringBillingPort billing,
                           SessionLinkPort links, OperationsAccessPolicy access, TutoringSettings settings) {
        this(tutoring, directory, billing, links, access, settings, Clock.systemDefaultZone());
    }

    TutoringService(TutoringPort tutoring, OperationsDirectoryPort directory, TutoringBillingPort billing,
                    SessionLinkPort links, OperationsAccessPolicy access, TutoringSettings settings, Clock clock) {
        this.tutoring = tutoring;
        this.directory = directory;
        this.billing = billing;
        this.links = links;
        this.access = access;
        this.settings = settings;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<TutorSummary> tutors() {
        return directory.findTutors();
    }

    /** Horarios ocupados del tutor en [from, to); por omision, los proximos 30 dias. */
    @Transactional(readOnly = true)
    public List<TimeSlot> tutorAgenda(Integer tutorId, LocalDateTime from, LocalDateTime to) {
        if (!directory.tutorExists(tutorId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el tutor.");
        }
        LocalDateTime start = from != null ? from : LocalDateTime.now(clock);
        LocalDateTime end = to != null ? to : start.plus(DEFAULT_AGENDA_RANGE);
        if (!end.isAfter(start) || Duration.between(start, end).compareTo(MAX_AGENDA_RANGE) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El rango de consulta debe ser positivo y de a lo mas 31 dias.");
        }
        return tutoring.findTutorBusySlots(tutorId, new TimeSlot(start, end));
    }

    @Transactional
    public TutoringSession book(CurrentUser user, BookingCommand command) {
        Integer studentId = access.currentStudentId(user);
        LocalDateTime now = LocalDateTime.now(clock);
        validateSchedule(command, now);
        if (!directory.subjectExists(command.subjectId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro la materia.");
        }
        // Bloqueos en orden fijo (tutor y luego estudiante) para serializar reservas concurrentes con el mismo
        // tutor o del mismo estudiante antes de revisar traslapes, sin riesgo de interbloqueo entre reservas.
        if (!directory.lockTutor(command.tutorId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el tutor.");
        }
        directory.lockStudent(studentId);
        TimeSlot slot = TimeSlot.of(command.startAt(), command.durationMinutes());
        if (tutoring.tutorHasOverlap(command.tutorId(), slot)) {
            throw new ApiException(HttpStatus.CONFLICT, "El tutor ya tiene una sesion en ese horario.");
        }
        if (tutoring.studentHasOverlap(studentId, slot)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ya tiene una sesion programada en ese horario.");
        }

        BillingMode mode;
        BigDecimal amount;
        if (billing.hasActiveSubscription(studentId)) {
            mode = BillingMode.MEMBRESIA;
            amount = BigDecimal.ZERO.setScale(2);
        } else {
            mode = BillingMode.MONEDERO;
            amount = TutoringRules.onDemandAmount(settings.pricePerMinute(), command.durationMinutes());
            billing.chargeWallet(studentId, amount);
        }
        return tutoring.book(studentId, command.tutorId(), command.subjectId(), slot, command.durationMinutes(),
                mode, amount, links.newLink(), now);
    }

    @Transactional(readOnly = true)
    public List<TutoringSession> studentSessions(CurrentUser user, Integer studentId) {
        access.requireStudentRead(user, studentId);
        return tutoring.findByStudent(studentId);
    }

    @Transactional(readOnly = true)
    public List<TutoringSession> mySessionsAsTutor(CurrentUser user) {
        return tutoring.findByTutor(access.currentTutorId(user));
    }

    @Transactional(readOnly = true)
    public TutoringSession session(CurrentUser user, Integer sessionId) {
        TutoringSession session = findSession(sessionId);
        access.requireSessionRead(user, session);
        return session;
    }

    TutoringSession findSession(Integer sessionId) {
        return tutoring.findSession(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro la sesion."));
    }

    private void validateSchedule(BookingCommand command, LocalDateTime now) {
        int minutes = command.durationMinutes();
        if (minutes < TutoringRules.MIN_DURATION_MINUTES || minutes > settings.maxDurationMinutes()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La duracion debe estar entre %d y %d minutos."
                    .formatted(TutoringRules.MIN_DURATION_MINUTES, settings.maxDurationMinutes()));
        }
        LocalDateTime start = command.startAt();
        if (start.getSecond() != 0 || start.getNano() != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El inicio debe indicarse en minutos exactos.");
        }
        if (!start.isAfter(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El inicio de la sesion debe ser futuro.");
        }
    }

    public record BookingCommand(Integer tutorId, Integer subjectId, LocalDateTime startAt, int durationMinutes) { }
}
