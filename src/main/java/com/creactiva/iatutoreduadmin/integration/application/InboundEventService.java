package com.creactiva.iatutoreduadmin.integration.application;

import com.creactiva.iatutoreduadmin.integration.application.port.out.AcademicProgressGateway;
import com.creactiva.iatutoreduadmin.integration.application.port.out.ProcessedEventPort;
import com.creactiva.iatutoreduadmin.integration.application.port.out.StudentReadPort;
import com.creactiva.iatutoreduadmin.integration.application.port.out.SupportGateway;
import com.creactiva.iatutoreduadmin.integration.domain.EventOutcome;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEventType;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.Envelope;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.NivelProgresoActualizadoEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.RiesgoAbandonoDetectadoEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.TutorHumanoSolicitadoEvent;
import com.creactiva.iatutoreduadmin.integration.domain.SupportTicketTexts;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Consumo de los eventos que publica el agente IA. Cada evento se procesa una sola vez: su eventId se
 * registra en la misma transaccion que su efecto, y un reenvio responde DUPLICADO sin repetirlo. Si el
 * procesamiento falla no queda registrado, de modo que el agente puede reintentar.
 */
@Service
public class InboundEventService {
    private final ProcessedEventPort processed;
    private final StudentReadPort students;
    private final AcademicProgressGateway academic;
    private final SupportGateway support;
    private final Clock clock;

    @Autowired
    public InboundEventService(ProcessedEventPort processed, StudentReadPort students,
                               AcademicProgressGateway academic, SupportGateway support) {
        this(processed, students, academic, support, Clock.systemDefaultZone());
    }

    InboundEventService(ProcessedEventPort processed, StudentReadPort students, AcademicProgressGateway academic,
                        SupportGateway support, Clock clock) {
        this.processed = processed;
        this.students = students;
        this.academic = academic;
        this.support = support;
        this.clock = clock;
    }

    @Transactional
    public EventOutcome handle(Envelope<?> event) {
        if (event.type().direction() != IntegrationEventType.Direction.INBOUND) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El servicio no consume eventos de tipo "
                    + event.type().wireName() + ".");
        }
        if (processed.exists(event.eventId())) {
            return EventOutcome.DUPLICADO;
        }
        EventOutcome outcome = switch (event.payload()) {
            case NivelProgresoActualizadoEvent progress -> applyProgress(progress);
            case TutorHumanoSolicitadoEvent request -> openHumanTutorRequest(request);
            case RiesgoAbandonoDetectadoEvent risk -> openDropoutAlert(risk);
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "El contenido no corresponde al tipo de evento.");
        };
        processed.record(event.eventId(), event.type(), outcome, LocalDateTime.now(clock));
        return outcome;
    }

    private EventOutcome applyProgress(NivelProgresoActualizadoEvent event) {
        requireStudent(event.idEstudiante());
        return academic.applySubjectProgress(event.idEstudiante(), event.idMateria(), event.nuevoPorcentaje())
                ? EventOutcome.PROCESADO : EventOutcome.IGNORADO;
    }

    private EventOutcome openHumanTutorRequest(TutorHumanoSolicitadoEvent event) {
        requireStudent(event.idEstudiante());
        support.openHumanTutorRequest(event.idEstudiante(),
                SupportTicketTexts.humanTutorRequest(event.motivo(), event.contextoConversacion()));
        return EventOutcome.PROCESADO;
    }

    private EventOutcome openDropoutAlert(RiesgoAbandonoDetectadoEvent event) {
        requireStudent(event.idEstudiante());
        support.openDropoutAlert(event.idEstudiante(), SupportTicketTexts.dropoutRisk(event.diasInactivo()));
        return EventOutcome.PROCESADO;
    }

    private void requireStudent(Integer studentId) {
        if (!students.studentExists(studentId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No se encontro el estudiante.");
        }
    }
}
