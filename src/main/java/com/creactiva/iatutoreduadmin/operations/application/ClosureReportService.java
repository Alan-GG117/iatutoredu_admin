package com.creactiva.iatutoreduadmin.operations.application;

import com.creactiva.iatutoreduadmin.operations.application.port.out.TutoringPort;
import com.creactiva.iatutoreduadmin.operations.domain.ClosureReport;
import com.creactiva.iatutoreduadmin.operations.domain.SessionStatus;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringSession;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Informe obligatorio de cierre (RF-24). Registrarlo es la unica forma de cerrar la sesion: la marca
 * FINALIZADA y su reserva COMPLETA. Solo lo registra el tutor de la sesion o ADMIN, una vez iniciada.
 */
@Service
public class ClosureReportService {
    private final TutoringPort tutoring;
    private final TutoringService sessions;
    private final OperationsAccessPolicy access;
    private final Clock clock;

    @Autowired
    public ClosureReportService(TutoringPort tutoring, TutoringService sessions, OperationsAccessPolicy access) {
        this(tutoring, sessions, access, Clock.systemDefaultZone());
    }

    ClosureReportService(TutoringPort tutoring, TutoringService sessions, OperationsAccessPolicy access,
                         Clock clock) {
        this.tutoring = tutoring;
        this.sessions = sessions;
        this.access = access;
        this.clock = clock;
    }

    @Transactional
    public ClosureReport register(CurrentUser user, Integer sessionId, ClosureCommand command) {
        TutoringSession session = sessions.findSession(sessionId);
        access.requireSessionTutorOrAdmin(user, session);
        if (session.status() == SessionStatus.FINALIZADA || tutoring.findReport(sessionId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "La sesion ya tiene informe de cierre.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (now.isBefore(session.startAt())) {
            throw new ApiException(HttpStatus.CONFLICT, "La sesion aun no ha iniciado.");
        }
        ClosureReport report = tutoring.saveReport(new ClosureReport(null, sessionId, user.userId(),
                command.topics().trim(), command.obstacles().trim(), command.suggestedActivities().trim(),
                command.comprehension().trim(), command.continuityRequired(), now));
        tutoring.finish(sessionId);
        return report;
    }

    @Transactional(readOnly = true)
    public ClosureReport report(CurrentUser user, Integer sessionId) {
        access.requireSessionRead(user, sessions.findSession(sessionId));
        return tutoring.findReport(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "La sesion no tiene informe de cierre."));
    }

    public record ClosureCommand(String topics, String obstacles, String suggestedActivities, String comprehension,
                                 boolean continuityRequired) { }
}
