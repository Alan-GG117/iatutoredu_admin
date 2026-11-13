package com.creactiva.iatutoreduadmin.operations.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Indicadores de SLA de un conjunto de tickets (RF-29). El promedio de resolucion y el porcentaje de
 * cumplimiento solo consideran tickets cerrados; son nulos si no hay ninguno.
 */
public record SlaReport(int total, int closed, int closedWithinSla, int closedOutsideSla, int open,
                        int openOverdue, BigDecimal averageResolutionHours, BigDecimal compliancePercent) {
    private static final long SECONDS_PER_HOUR = 3600;

    public static SlaReport of(List<SupportTicket> tickets, LocalDateTime now) {
        List<SupportTicket> closedTickets = tickets.stream().filter(SupportTicket::isClosed).toList();
        int within = (int) closedTickets.stream().filter(ticket -> ticket.withinSla(now)).count();
        int openOverdue = (int) tickets.stream()
                .filter(ticket -> !ticket.isClosed() && !ticket.withinSla(now)).count();
        BigDecimal average = null;
        BigDecimal compliance = null;
        if (!closedTickets.isEmpty()) {
            long totalSeconds = closedTickets.stream().mapToLong(ticket -> ticket.elapsed(now).toSeconds()).sum();
            average = BigDecimal.valueOf(totalSeconds)
                    .divide(BigDecimal.valueOf(closedTickets.size() * SECONDS_PER_HOUR), 2, RoundingMode.HALF_UP);
            compliance = BigDecimal.valueOf(within * 100L)
                    .divide(BigDecimal.valueOf(closedTickets.size()), 2, RoundingMode.HALF_UP);
        }
        return new SlaReport(tickets.size(), closedTickets.size(), within, closedTickets.size() - within,
                tickets.size() - closedTickets.size(), openOverdue, average, compliance);
    }
}
