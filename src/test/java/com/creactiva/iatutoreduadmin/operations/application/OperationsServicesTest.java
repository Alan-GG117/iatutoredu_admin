package com.creactiva.iatutoreduadmin.operations.application;

import com.creactiva.iatutoreduadmin.operations.application.ClosureReportService.ClosureCommand;
import com.creactiva.iatutoreduadmin.operations.application.TutoringService.BookingCommand;
import com.creactiva.iatutoreduadmin.operations.application.port.out.OperationsDirectoryPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.SessionLinkPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.SupportTicketPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.TutoringBillingPort;
import com.creactiva.iatutoreduadmin.operations.application.port.out.TutoringPort;
import com.creactiva.iatutoreduadmin.operations.domain.BillingMode;
import com.creactiva.iatutoreduadmin.operations.domain.BookingStatus;
import com.creactiva.iatutoreduadmin.operations.domain.ClosureReport;
import com.creactiva.iatutoreduadmin.operations.domain.SessionStatus;
import com.creactiva.iatutoreduadmin.operations.domain.SupportTicket;
import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;
import com.creactiva.iatutoreduadmin.operations.domain.TimeSlot;
import com.creactiva.iatutoreduadmin.operations.domain.TutoringSession;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationsServicesTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-13T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    private static final LocalDateTime TOMORROW = NOW.plusDays(1).withHour(16);
    private static final int STUDENT_ID = 7;
    private static final int STUDENT_USER = 100;
    private static final int TUTOR_ID = 3;
    private static final int TUTOR_USER = 300;
    private static final int OTHER_TUTOR_USER = 301;
    private static final int ADVISOR_ID = 5;
    private static final int ADVISOR_USER = 500;
    private static final int SUBJECT_ID = 11;

    private final CurrentUser student = user(STUDENT_USER, CurrentUser.STUDENT);
    private final CurrentUser tutor = user(TUTOR_USER, CurrentUser.TUTOR);
    private final CurrentUser otherTutor = user(OTHER_TUTOR_USER, CurrentUser.TUTOR);
    private final CurrentUser advisor = user(ADVISOR_USER, CurrentUser.ADVISOR);
    private final CurrentUser admin = user(900, CurrentUser.ADMIN);

    @Mock TutoringPort tutoring;
    @Mock OperationsDirectoryPort directory;
    @Mock TutoringBillingPort billing;
    @Mock SessionLinkPort links;
    @Mock SupportTicketPort tickets;

    private TutoringService tutoringService;
    private ClosureReportService closureService;
    private SupportTicketService ticketService;

    @BeforeEach
    void setUp() {
        OperationsAccessPolicy access = new OperationsAccessPolicy(directory);
        TutoringSettings settings = new TutoringSettings(new BigDecimal("2.50"), 240);
        tutoringService = new TutoringService(tutoring, directory, billing, links, access, settings, CLOCK);
        closureService = new ClosureReportService(tutoring, tutoringService, access, CLOCK);
        ticketService = new SupportTicketService(tickets, directory, access, CLOCK);
        lenient().when(directory.findStudentIdByUserId(STUDENT_USER)).thenReturn(Optional.of(STUDENT_ID));
        lenient().when(directory.findTutorIdByUserId(TUTOR_USER)).thenReturn(Optional.of(TUTOR_ID));
        lenient().when(directory.findTutorIdByUserId(OTHER_TUTOR_USER)).thenReturn(Optional.of(99));
        lenient().when(directory.findAdvisorIdByUserId(ADVISOR_USER)).thenReturn(Optional.of(ADVISOR_ID));
        lenient().when(directory.subjectExists(SUBJECT_ID)).thenReturn(true);
        lenient().when(directory.lockTutor(TUTOR_ID)).thenReturn(true);
        lenient().when(links.newLink()).thenReturn("https://aula.test/abc");
        lenient().when(tickets.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // --- Reservas ---

    @Test
    void bookingWithoutSubscriptionChargesWalletPricePerMinute() {
        when(billing.hasActiveSubscription(STUDENT_ID)).thenReturn(false);
        stubBooking();

        TutoringSession session = tutoringService.book(student, command(TOMORROW, 45));

        verify(directory).lockStudent(STUDENT_ID);
        verify(billing).chargeWallet(STUDENT_ID, new BigDecimal("112.50"));
        verify(tutoring).book(STUDENT_ID, TUTOR_ID, SUBJECT_ID, TimeSlot.of(TOMORROW, 45), 45,
                BillingMode.MONEDERO, new BigDecimal("112.50"), "https://aula.test/abc", NOW);
        assertThat(session.billingMode()).isEqualTo(BillingMode.MONEDERO);
    }

    @Test
    void bookingWithActiveSubscriptionIsCoveredWithoutCharge() {
        when(billing.hasActiveSubscription(STUDENT_ID)).thenReturn(true);
        stubBooking();

        TutoringSession session = tutoringService.book(student, command(TOMORROW, 60));

        verify(billing, never()).chargeWallet(any(), any());
        assertThat(session.billingMode()).isEqualTo(BillingMode.MEMBRESIA);
        assertThat(session.amount()).isEqualByComparingTo("0");
    }

    @Test
    void insufficientBalanceAbortsBooking() {
        when(billing.hasActiveSubscription(STUDENT_ID)).thenReturn(false);
        doThrow(new ApiException(HttpStatus.CONFLICT, "Saldo insuficiente en el monedero."))
                .when(billing).chargeWallet(eq(STUDENT_ID), any());

        assertStatus(() -> tutoringService.book(student, command(TOMORROW, 30)), HttpStatus.CONFLICT);
        verify(tutoring, never()).book(any(), any(), any(), any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void overlappingBookingsAreRejected() {
        when(tutoring.tutorHasOverlap(eq(TUTOR_ID), any())).thenReturn(true);
        assertStatus(() -> tutoringService.book(student, command(TOMORROW, 30)), HttpStatus.CONFLICT);

        when(tutoring.tutorHasOverlap(eq(TUTOR_ID), any())).thenReturn(false);
        when(tutoring.studentHasOverlap(eq(STUDENT_ID), any())).thenReturn(true);
        assertStatus(() -> tutoringService.book(student, command(TOMORROW, 30)), HttpStatus.CONFLICT);
        verify(billing, never()).chargeWallet(any(), any());
    }

    @Test
    void bookingScheduleIsValidated() {
        assertStatus(() -> tutoringService.book(student, command(TOMORROW, 14)), HttpStatus.BAD_REQUEST);
        assertStatus(() -> tutoringService.book(student, command(TOMORROW, 241)), HttpStatus.BAD_REQUEST);
        assertStatus(() -> tutoringService.book(student, command(NOW.minusMinutes(1), 30)), HttpStatus.BAD_REQUEST);
        assertStatus(() -> tutoringService.book(student, command(NOW, 30)), HttpStatus.BAD_REQUEST);
        assertStatus(() -> tutoringService.book(student, command(TOMORROW.withSecond(30), 30)),
                HttpStatus.BAD_REQUEST);
        verify(directory, never()).lockTutor(any());
    }

    @Test
    void bookingRequiresExistingSubjectAndTutorAndStudentRole() {
        when(directory.subjectExists(SUBJECT_ID)).thenReturn(false);
        assertStatus(() -> tutoringService.book(student, command(TOMORROW, 30)), HttpStatus.NOT_FOUND);

        when(directory.subjectExists(SUBJECT_ID)).thenReturn(true);
        when(directory.lockTutor(TUTOR_ID)).thenReturn(false);
        assertStatus(() -> tutoringService.book(student, command(TOMORROW, 30)), HttpStatus.NOT_FOUND);

        assertStatus(() -> tutoringService.book(admin, command(TOMORROW, 30)), HttpStatus.FORBIDDEN);
        assertStatus(() -> tutoringService.book(tutor, command(TOMORROW, 30)), HttpStatus.FORBIDDEN);
    }

    @Test
    void agendaRangeIsLimited() {
        when(directory.tutorExists(TUTOR_ID)).thenReturn(true);
        assertStatus(() -> tutoringService.tutorAgenda(TUTOR_ID, NOW, NOW.plusDays(32)), HttpStatus.BAD_REQUEST);
        assertStatus(() -> tutoringService.tutorAgenda(TUTOR_ID, NOW, NOW), HttpStatus.BAD_REQUEST);
        when(directory.tutorExists(99)).thenReturn(false);
        assertStatus(() -> tutoringService.tutorAgenda(99, null, null), HttpStatus.NOT_FOUND);
    }

    // --- Informe de cierre ---

    @Test
    void sessionTutorRegistersClosureAndFinishesSession() {
        when(tutoring.findSession(1)).thenReturn(Optional.of(session(NOW.minusMinutes(30), SessionStatus.PROGRAMADA)));
        when(tutoring.findReport(1)).thenReturn(Optional.empty());
        when(tutoring.saveReport(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ClosureReport report = closureService.register(tutor, 1, closure());

        assertThat(report.authorUserId()).isEqualTo(TUTOR_USER);
        assertThat(report.topics()).isEqualTo("Derivadas");
        assertThat(report.recordedAt()).isEqualTo(NOW);
        verify(tutoring).finish(1);
    }

    @Test
    void onlySessionTutorOrAdminCanClose() {
        when(tutoring.findSession(1)).thenReturn(Optional.of(session(NOW.minusMinutes(30), SessionStatus.PROGRAMADA)));

        assertStatus(() -> closureService.register(otherTutor, 1, closure()), HttpStatus.FORBIDDEN);
        assertStatus(() -> closureService.register(advisor, 1, closure()), HttpStatus.FORBIDDEN);
        assertStatus(() -> closureService.register(student, 1, closure()), HttpStatus.FORBIDDEN);
        verify(tutoring, never()).finish(any());
    }

    @Test
    void closureRequiresStartedAndOpenSession() {
        when(tutoring.findSession(1)).thenReturn(Optional.of(session(NOW.plusMinutes(5), SessionStatus.PROGRAMADA)));
        when(tutoring.findReport(1)).thenReturn(Optional.empty());
        assertStatus(() -> closureService.register(admin, 1, closure()), HttpStatus.CONFLICT);

        when(tutoring.findSession(2)).thenReturn(Optional.of(session(NOW.minusHours(2), SessionStatus.FINALIZADA)));
        assertStatus(() -> closureService.register(admin, 2, closure()), HttpStatus.CONFLICT);

        when(tutoring.findSession(404)).thenReturn(Optional.empty());
        assertStatus(() -> closureService.register(admin, 404, closure()), HttpStatus.NOT_FOUND);
        verify(tutoring, never()).saveReport(any());
    }

    // --- Tickets ---

    @Test
    void advisorCanOnlyAssignTicketToThemself() {
        when(directory.advisorExists(ADVISOR_ID)).thenReturn(true);
        when(tickets.lockById(1)).thenReturn(Optional.of(SupportTicket.open(STUDENT_ID, "Duda", NOW)));

        SupportTicket assigned = ticketService.assign(advisor, 1, ADVISOR_ID, null);
        assertThat(assigned.advisorId()).isEqualTo(ADVISOR_ID);
        assertThat(assigned.assignedAt()).isEqualTo(NOW);

        assertStatus(() -> ticketService.assign(advisor, 1, 6, null), HttpStatus.FORBIDDEN);
        assertStatus(() -> ticketService.assign(student, 1, ADVISOR_ID, null), HttpStatus.FORBIDDEN);
    }

    @Test
    void onlyAssignedAdvisorRespondsAndInvalidTransitionsConflict() {
        SupportTicket unassigned = SupportTicket.open(STUDENT_ID, "Duda", NOW.minusHours(1));
        when(tickets.lockById(1)).thenReturn(Optional.of(unassigned));
        assertStatus(() -> ticketService.respond(admin, 1, "Hola"), HttpStatus.CONFLICT);
        assertStatus(() -> ticketService.respond(advisor, 1, "Hola"), HttpStatus.FORBIDDEN);

        SupportTicket assigned = unassigned.assign(ADVISOR_ID, null, NOW);
        when(tickets.lockById(2)).thenReturn(Optional.of(assigned));
        assertStatus(() -> ticketService.close(advisor, 2), HttpStatus.CONFLICT);
        SupportTicket answered = ticketService.respond(advisor, 2, "  Revisa el tema 3  ");
        assertThat(answered.response()).isEqualTo("Revisa el tema 3");
        assertThat(answered.status()).isEqualTo(TicketStatus.EN_REVISION);

        when(tickets.lockById(3)).thenReturn(Optional.of(answered));
        assertThat(ticketService.close(advisor, 3).closedAt()).isEqualTo(NOW);
    }

    @Test
    void studentOnlySeesOwnTickets() {
        when(tickets.findById(1)).thenReturn(Optional.of(SupportTicket.open(42, "Ajena", NOW)));
        assertStatus(() -> ticketService.ticket(student, 1), HttpStatus.FORBIDDEN);
        assertThat(ticketService.ticket(advisor, 1).studentId()).isEqualTo(42);

        ticketService.list(student, TicketStatus.ABIERTO);
        verify(tickets).findByStudent(STUDENT_ID, TicketStatus.ABIERTO);
        assertStatus(() -> ticketService.sla(student, null, null), HttpStatus.FORBIDDEN);
    }

    private void stubBooking() {
        when(tutoring.book(any(), any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    TimeSlot slot = invocation.getArgument(3);
                    return new TutoringSession(1, 1, invocation.getArgument(0), invocation.getArgument(1),
                            invocation.getArgument(2), slot.start(), slot.end(), invocation.getArgument(4),
                            SessionStatus.PROGRAMADA, BookingStatus.CONFIRMADA, invocation.getArgument(7),
                            invocation.getArgument(5), invocation.getArgument(6), invocation.getArgument(8));
                });
    }

    private static BookingCommand command(LocalDateTime start, int minutes) {
        return new BookingCommand(TUTOR_ID, SUBJECT_ID, start, minutes);
    }

    private static ClosureCommand closure() {
        return new ClosureCommand(" Derivadas ", "Regla de la cadena", "Ejercicios 1-10", "Media", true);
    }

    private static TutoringSession session(LocalDateTime start, SessionStatus status) {
        return new TutoringSession(1, 1, STUDENT_ID, TUTOR_ID, SUBJECT_ID, start, start.plusMinutes(60), 60, status,
                BookingStatus.CONFIRMADA, "https://aula.test/abc", BillingMode.MEMBRESIA, BigDecimal.ZERO, NOW);
    }

    private static CurrentUser user(int userId, String role) {
        return new CurrentUser(userId, Set.of(role));
    }

    private static void assertStatus(ThrowingCallable call, HttpStatus status) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.getStatus()).isEqualTo(status));
    }
}
