package com.creactiva.iatutoreduadmin.operations.adapter.in.web;

import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsRequests.AssignmentRequest;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsRequests.TicketAnswerRequest;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsRequests.TicketRequest;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsResponses.SlaResponse;
import com.creactiva.iatutoreduadmin.operations.adapter.in.web.OperationsResponses.TicketResponse;
import com.creactiva.iatutoreduadmin.operations.application.SupportTicketService;
import com.creactiva.iatutoreduadmin.operations.domain.SupportTicket;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/** Mesa de ayuda con medicion de SLA (RF-28, RF-29). */
@RestController
@RequestMapping("/api/v1/support")
public class SupportController {
    private final SupportTicketService tickets;

    public SupportController(SupportTicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse open(@Valid @RequestBody TicketRequest request, Authentication authentication) {
        return response(tickets.open(CurrentUser.from(authentication), request.description()));
    }

    /** El estudiante ve los suyos; ASESOR y ADMIN, todos. Filtro opcional por estado. */
    @GetMapping("/tickets")
    public List<TicketResponse> list(@RequestParam(required = false) String status, Authentication authentication) {
        LocalDateTime now = tickets.now();
        return tickets.list(CurrentUser.from(authentication), QueryParams.ticketStatus(status)).stream()
                .map(ticket -> TicketResponse.from(ticket, now)).toList();
    }

    @GetMapping("/tickets/{ticketId}")
    public TicketResponse ticket(@PathVariable Integer ticketId, Authentication authentication) {
        return response(tickets.ticket(CurrentUser.from(authentication), ticketId));
    }

    @PatchMapping("/tickets/{ticketId}/assignment")
    public TicketResponse assign(@PathVariable Integer ticketId, @Valid @RequestBody AssignmentRequest request,
                                 Authentication authentication) {
        return response(tickets.assign(CurrentUser.from(authentication), ticketId, request.advisorId(),
                request.priority()));
    }

    @PatchMapping("/tickets/{ticketId}/response")
    public TicketResponse respond(@PathVariable Integer ticketId, @Valid @RequestBody TicketAnswerRequest request,
                                  Authentication authentication) {
        return response(tickets.respond(CurrentUser.from(authentication), ticketId, request.response()));
    }

    @PatchMapping("/tickets/{ticketId}/close")
    public TicketResponse close(@PathVariable Integer ticketId, Authentication authentication) {
        return response(tickets.close(CurrentUser.from(authentication), ticketId));
    }

    /** Indicadores de SLA de los tickets creados en [from, to); por omision, los ultimos 30 dias. */
    @GetMapping("/sla")
    public SlaResponse sla(@RequestParam(required = false) String from, @RequestParam(required = false) String to,
                           Authentication authentication) {
        return SlaResponse.from(tickets.sla(CurrentUser.from(authentication), QueryParams.dateTime("from", from),
                QueryParams.dateTime("to", to)));
    }

    private TicketResponse response(SupportTicket ticket) {
        return TicketResponse.from(ticket, tickets.now());
    }
}
