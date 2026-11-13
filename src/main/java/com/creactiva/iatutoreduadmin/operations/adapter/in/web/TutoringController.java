package com.creactiva.iatutoreduadmin.operations.adapter.in.web;

import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsRequests.BookingRequest;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsRequests.ClosureReportRequest;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsResponses.BusySlotResponse;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsResponses.ClosureReportResponse;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsResponses.SessionResponse;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsResponses.TutorItemResponse;
import com.creactiva.iatutoreduadmin.operations.application.ClosureReportService;
import com.creactiva.iatutoreduadmin.operations.application.ClosureReportService.ClosureCommand;
import com.creactiva.iatutoreduadmin.operations.application.TutoringService;
import com.creactiva.iatutoreduadmin.operations.application.TutoringService.BookingCommand;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Agenda de tutorias y cierre de sesiones. {@code studentId} es ESTUDIANTE.id_estudiante. */
@RestController
@RequestMapping("/api/v1/tutoring")
public class TutoringController {
    private final TutoringService tutoring;
    private final ClosureReportService closures;

    public TutoringController(TutoringService tutoring, ClosureReportService closures) {
        this.tutoring = tutoring;
        this.closures = closures;
    }

    @GetMapping("/tutors")
    public List<TutorItemResponse> tutors() {
        return tutoring.tutors().stream().map(TutorItemResponse::from).toList();
    }

    /** Horarios ocupados del tutor; cualquier otro horario futuro esta libre. */
    @GetMapping("/tutors/{tutorId}/agenda")
    public List<BusySlotResponse> agenda(@PathVariable Integer tutorId,
                                         @RequestParam(required = false) String from,
                                         @RequestParam(required = false) String to) {
        return tutoring.tutorAgenda(tutorId, QueryParams.dateTime("from", from), QueryParams.dateTime("to", to))
                .stream().map(BusySlotResponse::from).toList();
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionResponse book(@Valid @RequestBody BookingRequest request, Authentication authentication) {
        return SessionResponse.from(tutoring.book(CurrentUser.from(authentication), new BookingCommand(
                request.tutorId(), request.subjectId(), request.startAt(), request.durationMinutes())));
    }

    @GetMapping("/students/{studentId}/sessions")
    public List<SessionResponse> studentSessions(@PathVariable Integer studentId, Authentication authentication) {
        return tutoring.studentSessions(CurrentUser.from(authentication), studentId).stream()
                .map(SessionResponse::from).toList();
    }

    /** Sesiones del tutor autenticado. */
    @GetMapping("/tutor/sessions")
    public List<SessionResponse> mySessions(Authentication authentication) {
        return tutoring.mySessionsAsTutor(CurrentUser.from(authentication)).stream()
                .map(SessionResponse::from).toList();
    }

    @GetMapping("/sessions/{sessionId}")
    public SessionResponse session(@PathVariable Integer sessionId, Authentication authentication) {
        return SessionResponse.from(tutoring.session(CurrentUser.from(authentication), sessionId));
    }

    /** Registra el informe obligatorio y cierra la sesion. */
    @PostMapping("/sessions/{sessionId}/closure-report")
    @ResponseStatus(HttpStatus.CREATED)
    public ClosureReportResponse close(@PathVariable Integer sessionId,
                                       @Valid @RequestBody ClosureReportRequest request,
                                       Authentication authentication) {
        return ClosureReportResponse.from(closures.register(CurrentUser.from(authentication), sessionId,
                new ClosureCommand(request.topics(), request.obstacles(), request.suggestedActivities(),
                        request.comprehension(), request.continuityRequired())));
    }

    @GetMapping("/sessions/{sessionId}/closure-report")
    public ClosureReportResponse closureReport(@PathVariable Integer sessionId, Authentication authentication) {
        return ClosureReportResponse.from(closures.report(CurrentUser.from(authentication), sessionId));
    }
}
