package com.creactiva.iatutoreduadmin.operations.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OperationsDomainTest {
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 20, 16, 0);

    // --- Horarios ---

    @Test
    void slotsOverlapOnlyWhenTheyShareTime() {
        TimeSlot base = TimeSlot.of(T0, 60);

        assertThat(base.overlaps(TimeSlot.of(T0.plusMinutes(30), 60))).isTrue();
        assertThat(base.overlaps(TimeSlot.of(T0.minusMinutes(30), 45))).isTrue();
        assertThat(base.overlaps(TimeSlot.of(T0.plusMinutes(15), 15))).isTrue();
        // Intervalos semiabiertos: terminar justo cuando empieza otra sesion no es traslape.
        assertThat(base.overlaps(TimeSlot.of(T0.plusMinutes(60), 30))).isFalse();
        assertThat(base.overlaps(TimeSlot.of(T0.minusMinutes(30), 30))).isFalse();
    }

    @Test
    void slotRequiresEndAfterStart() {
        assertThatThrownBy(() -> new TimeSlot(T0, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TimeSlot(T0, T0.minusMinutes(1))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onDemandAmountIsPricePerMinuteTimesReservedMinutes() {
        assertThat(TutoringRules.onDemandAmount(new BigDecimal("2.50"), 45)).isEqualByComparingTo("112.50");
        assertThat(TutoringRules.onDemandAmount(new BigDecimal("3"), 15)).isEqualByComparingTo("45.00");
    }

    // --- Tickets y SLA ---

    @Test
    void ticketLifecycleRecordsSlaTimestamps() {
        SupportTicket opened = SupportTicket.open(7, "No entiendo derivadas", T0);
        assertThat(opened.status()).isEqualTo(TicketStatus.ABIERTO);
        assertThat(opened.priority()).isEqualTo(TicketPriority.MEDIA);

        SupportTicket assigned = opened.assign(3, TicketPriority.ALTA, T0.plusHours(1));
        SupportTicket reassigned = assigned.assign(4, null, T0.plusHours(2));
        assertThat(reassigned.advisorId()).isEqualTo(4);
        assertThat(reassigned.priority()).isEqualTo(TicketPriority.ALTA);
        assertThat(reassigned.assignedAt()).isEqualTo(T0.plusHours(1));

        SupportTicket answered = reassigned.respond("Revisa la regla de la cadena", T0.plusHours(3))
                .respond("Agrego un ejemplo", T0.plusHours(4));
        assertThat(answered.status()).isEqualTo(TicketStatus.EN_REVISION);
        assertThat(answered.firstResponseAt()).isEqualTo(T0.plusHours(3));
        assertThat(answered.response()).isEqualTo("Agrego un ejemplo");

        SupportTicket closed = answered.close(T0.plusHours(5));
        assertThat(closed.isClosed()).isTrue();
        assertThat(closed.elapsed(T0.plusDays(10)).toHours()).isEqualTo(5);
        assertThat(closed.withinSla(T0.plusDays(10))).isTrue();
    }

    @Test
    void ticketRulesRejectInvalidTransitions() {
        SupportTicket opened = SupportTicket.open(7, "Duda", T0);
        assertThatThrownBy(() -> opened.respond("Hola", T0)).isInstanceOf(IllegalStateException.class);
        SupportTicket assigned = opened.assign(3, null, T0);
        assertThatThrownBy(() -> assigned.close(T0)).isInstanceOf(IllegalStateException.class);

        SupportTicket closed = assigned.respond("Listo", T0).close(T0.plusHours(1));
        assertThatThrownBy(() -> closed.assign(4, null, T0)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> closed.respond("Otra", T0)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> closed.close(T0)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void slaTargetIsStrictlyLessThanTwentyFourHours() {
        SupportTicket opened = SupportTicket.open(7, "Duda", T0);
        assertThat(opened.withinSla(T0.plusHours(23).plusMinutes(59))).isTrue();
        assertThat(opened.withinSla(T0.plusHours(24))).isFalse();
    }

    @Test
    void slaReportSummarizesClosedAndOverdueTickets() {
        LocalDateTime now = T0.plusDays(3);
        SupportTicket fast = closedTicket(T0, 2);
        SupportTicket slow = closedTicket(T0, 30);
        SupportTicket openOverdue = SupportTicket.open(7, "Pendiente", T0);
        SupportTicket openRecent = SupportTicket.open(7, "Reciente", now.minusHours(1));

        SlaReport report = SlaReport.of(List.of(fast, slow, openOverdue, openRecent), now);

        assertThat(report.total()).isEqualTo(4);
        assertThat(report.closed()).isEqualTo(2);
        assertThat(report.closedWithinSla()).isEqualTo(1);
        assertThat(report.closedOutsideSla()).isEqualTo(1);
        assertThat(report.open()).isEqualTo(2);
        assertThat(report.openOverdue()).isEqualTo(1);
        assertThat(report.averageResolutionHours()).isEqualByComparingTo("16.00");
        assertThat(report.compliancePercent()).isEqualByComparingTo("50.00");
    }

    @Test
    void slaReportWithoutClosedTicketsHasNoAverages() {
        SlaReport report = SlaReport.of(List.of(SupportTicket.open(7, "Duda", T0)), T0.plusHours(1));
        assertThat(report.averageResolutionHours()).isNull();
        assertThat(report.compliancePercent()).isNull();
        assertThat(SlaReport.of(List.of(), T0).total()).isZero();
    }

    private static SupportTicket closedTicket(LocalDateTime createdAt, int hoursToClose) {
        return SupportTicket.open(7, "Duda", createdAt)
                .assign(3, null, createdAt)
                .respond("Respuesta", createdAt.plusHours(1))
                .close(createdAt.plusHours(hoursToClose));
    }
}
