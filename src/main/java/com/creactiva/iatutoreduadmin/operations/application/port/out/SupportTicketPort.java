package com.creactiva.iatutoreduadmin.operations.application.port.out;

import com.creactiva.iatutoreduadmin.operations.domain.SupportTicket;
import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SupportTicketPort {
    SupportTicket save(SupportTicket ticket);
    Optional<SupportTicket> findById(Integer id);

    /** Lee el ticket con bloqueo de escritura hasta el fin de la transaccion (transiciones concurrentes). */
    Optional<SupportTicket> lockById(Integer id);

    /** Tickets ordenados del mas reciente al mas antiguo; {@code status} nulo no filtra. */
    List<SupportTicket> findAll(TicketStatus status);
    List<SupportTicket> findByStudent(Integer studentId, TicketStatus status);

    /** Tickets creados en el rango [from, to). */
    List<SupportTicket> findCreatedBetween(LocalDateTime from, LocalDateTime to);
}
