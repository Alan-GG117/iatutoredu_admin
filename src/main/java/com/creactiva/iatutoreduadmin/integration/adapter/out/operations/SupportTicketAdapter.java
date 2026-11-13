package com.creactiva.iatutoreduadmin.integration.adapter.out.operations;

import com.creactiva.iatutoreduadmin.integration.application.port.out.SupportGateway;
import com.creactiva.iatutoreduadmin.operations.application.SupportTicketService;
import org.springframework.stereotype.Component;

/** Conecta la integracion con los casos de uso internos de la mesa de ayuda. */
@Component
public class SupportTicketAdapter implements SupportGateway {
    private final SupportTicketService tickets;

    public SupportTicketAdapter(SupportTicketService tickets) {
        this.tickets = tickets;
    }

    @Override
    public Integer openHumanTutorRequest(Integer studentId, String description) {
        return tickets.openFromAgent(studentId, description).id();
    }

    @Override
    public Integer openDropoutAlert(Integer studentId, String description) {
        return tickets.openDropoutAlert(studentId, description).id();
    }
}
