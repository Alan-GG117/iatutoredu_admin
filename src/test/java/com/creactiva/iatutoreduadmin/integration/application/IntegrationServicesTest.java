package com.creactiva.iatutoreduadmin.integration.application;

import com.creactiva.iatutoreduadmin.finance.domain.SubscriptionActivated;
import com.creactiva.iatutoreduadmin.integration.application.port.out.AcademicProgressGateway;
import com.creactiva.iatutoreduadmin.integration.application.port.out.IntegrationEventPublisher;
import com.creactiva.iatutoreduadmin.integration.application.port.out.ProcessedEventPort;
import com.creactiva.iatutoreduadmin.integration.application.port.out.StudentReadPort;
import com.creactiva.iatutoreduadmin.integration.application.port.out.SupportGateway;
import com.creactiva.iatutoreduadmin.integration.domain.EventOutcome;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEventType;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.Envelope;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.NivelProgresoActualizadoEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.RiesgoAbandonoDetectadoEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.SuscripcionActivadaEvent;
import com.creactiva.iatutoreduadmin.integration.domain.IntegrationEvents.TutorHumanoSolicitadoEvent;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IntegrationServicesTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-13T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    private static final int STUDENT_ID = 7;

    @Mock ProcessedEventPort processed;
    @Mock StudentReadPort students;
    @Mock AcademicProgressGateway academic;
    @Mock SupportGateway support;
    @Mock IntegrationEventPublisher publisher;

    private InboundEventService inbound;

    @BeforeEach
    void setUp() {
        inbound = new InboundEventService(processed, students, academic, support, CLOCK);
        lenient().when(students.studentExists(STUDENT_ID)).thenReturn(true);
    }

    @Test
    void progressEventUpdatesPlanAndIsRecorded() {
        BigDecimal percent = new BigDecimal("45.50");
        when(academic.applySubjectProgress(STUDENT_ID, 3, percent)).thenReturn(true);
        Envelope<?> event = envelope(IntegrationEventType.NIVEL_PROGRESO_ACTUALIZADO,
                new NivelProgresoActualizadoEvent(STUDENT_ID, 3, percent));

        assertThat(inbound.handle(event)).isEqualTo(EventOutcome.PROCESADO);
        verify(processed).record(event.eventId(), IntegrationEventType.NIVEL_PROGRESO_ACTUALIZADO,
                EventOutcome.PROCESADO, NOW);
    }

    @Test
    void progressForSubjectOutsidePlanIsIgnoredButRecorded() {
        when(academic.applySubjectProgress(eq(STUDENT_ID), eq(99), any())).thenReturn(false);
        Envelope<?> event = envelope(IntegrationEventType.NIVEL_PROGRESO_ACTUALIZADO,
                new NivelProgresoActualizadoEvent(STUDENT_ID, 99, BigDecimal.TEN));

        assertThat(inbound.handle(event)).isEqualTo(EventOutcome.IGNORADO);
        verify(processed).record(event.eventId(), event.type(), EventOutcome.IGNORADO, NOW);
    }

    @Test
    void duplicateEventHasNoEffect() {
        Envelope<?> event = envelope(IntegrationEventType.TUTOR_HUMANO_SOLICITADO,
                new TutorHumanoSolicitadoEvent(STUDENT_ID, "Ayuda", null));
        when(processed.exists(event.eventId())).thenReturn(true);

        assertThat(inbound.handle(event)).isEqualTo(EventOutcome.DUPLICADO);
        verify(support, never()).openHumanTutorRequest(any(), any());
        verify(processed, never()).record(any(), any(), any(), any());
    }

    @Test
    void humanTutorAndDropoutEventsOpenTickets() {
        inbound.handle(envelope(IntegrationEventType.TUTOR_HUMANO_SOLICITADO,
                new TutorHumanoSolicitadoEvent(STUDENT_ID, "Baja confianza", "Pregunta sobre limites")));
        verify(support).openHumanTutorRequest(eq(STUDENT_ID), contains("Motivo: Baja confianza"));

        inbound.handle(envelope(IntegrationEventType.RIESGO_ABANDONO_DETECTADO,
                new RiesgoAbandonoDetectadoEvent(STUDENT_ID, 8)));
        verify(support).openDropoutAlert(eq(STUDENT_ID), contains("8 dias"));
    }

    @Test
    void unknownStudentFailsWithoutRecordingSoTheAgentCanRetry() {
        when(students.studentExists(404)).thenReturn(false);
        Envelope<?> event = envelope(IntegrationEventType.RIESGO_ABANDONO_DETECTADO,
                new RiesgoAbandonoDetectadoEvent(404, 8));

        assertThatThrownBy(() -> inbound.handle(event)).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(support, never()).openDropoutAlert(any(), anyString());
        verify(processed, never()).record(any(), any(), any(), any());
    }

    @Test
    void outboundTypesAreNotConsumed() {
        Envelope<?> event = envelope(IntegrationEventType.SUSCRIPCION_ACTIVADA,
                new SuscripcionActivadaEvent(STUDENT_ID, "Oro", NOW));
        assertThatThrownBy(() -> inbound.handle(event)).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void subscriptionActivationIsRelayedAsContractEvent() {
        SubscriptionEventRelay relay = new SubscriptionEventRelay(publisher, CLOCK);
        LocalDateTime expires = NOW.plusDays(180);

        relay.onSubscriptionActivated(new SubscriptionActivated(STUDENT_ID, 2, "Oro", NOW, expires));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Envelope<?>> captor = ArgumentCaptor.forClass(Envelope.class);
        verify(publisher).publish(captor.capture());
        Envelope<?> published = captor.getValue();
        assertThat(published.type()).isEqualTo(IntegrationEventType.SUSCRIPCION_ACTIVADA);
        assertThat(published.eventId()).isNotNull();
        assertThat(published.occurredAt()).isEqualTo(NOW);
        assertThat(published.payload()).isEqualTo(new SuscripcionActivadaEvent(STUDENT_ID, "Oro", expires));
    }

    @Test
    void publishFailureDoesNotPropagate() {
        doThrow(new IllegalStateException("broker caido")).when(publisher).publish(any());
        SubscriptionEventRelay relay = new SubscriptionEventRelay(publisher, CLOCK);

        assertThatCode(() -> relay.onSubscriptionActivated(
                new SubscriptionActivated(STUDENT_ID, 2, "Oro", NOW, NOW.plusDays(1)))).doesNotThrowAnyException();
    }

    private static Envelope<?> envelope(IntegrationEventType type, Object payload) {
        return new Envelope<>(UUID.randomUUID(), type, NOW.minusMinutes(1), payload);
    }
}
