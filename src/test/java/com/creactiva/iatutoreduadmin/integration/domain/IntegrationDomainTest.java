package com.creactiva.iatutoreduadmin.integration.domain;

import com.creactiva.iatutoreduadmin.academic.domain.AcademicPlan;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubject;
import com.creactiva.iatutoreduadmin.academic.domain.PlanSubjectStatus;
import com.creactiva.iatutoreduadmin.academic.domain.Subject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IntegrationDomainTest {

    @Test
    void onlyInboundEventsAreResolvedFromWireName() {
        assertThat(IntegrationEventType.inboundFromWireName("NivelProgresoActualizado"))
                .contains(IntegrationEventType.NIVEL_PROGRESO_ACTUALIZADO);
        assertThat(IntegrationEventType.inboundFromWireName("TutorHumanoSolicitado"))
                .contains(IntegrationEventType.TUTOR_HUMANO_SOLICITADO);
        assertThat(IntegrationEventType.inboundFromWireName("RiesgoAbandonoDetectado"))
                .contains(IntegrationEventType.RIESGO_ABANDONO_DETECTADO);
        assertThat(IntegrationEventType.inboundFromWireName("SuscripcionActivada")).isEmpty();
        assertThat(IntegrationEventType.inboundFromWireName("PreguntaRespondida")).isEmpty();
    }

    @Test
    void humanTutorTicketKeepsReasonAndTruncatesContext() {
        String text = SupportTicketTexts.humanTutorRequest(" No entiende fracciones ", "x".repeat(5000));
        assertThat(text).startsWith("[Derivacion del Tutor IA] Motivo: No entiende fracciones\nContexto: xxx");
        assertThat(text).hasSize(SupportTicketTexts.MAX_DESCRIPTION).endsWith("...");

        assertThat(SupportTicketTexts.humanTutorRequest("Pide un humano", null))
                .isEqualTo("[Derivacion del Tutor IA] Motivo: Pide un humano");
        assertThat(SupportTicketTexts.humanTutorRequest("Pide un humano", "  "))
                .isEqualTo("[Derivacion del Tutor IA] Motivo: Pide un humano");
    }

    @Test
    void dropoutTextMentionsInactiveDays() {
        assertThat(SupportTicketTexts.dropoutRisk(9)).contains("9 dias consecutivos");
    }

    @Test
    void agentProgressDerivesSubjectStatus() {
        PlanSubject subject = new PlanSubject(1, "Algebra", PlanSubjectStatus.PENDIENTE);
        assertThat(subject.progressPercent()).isEqualByComparingTo("0");

        assertThat(subject.withAgentProgress(new BigDecimal("45.5")))
                .extracting(PlanSubject::status, PlanSubject::progressPercent)
                .containsExactly(PlanSubjectStatus.EN_CURSO, new BigDecimal("45.50"));
        assertThat(subject.withAgentProgress(new BigDecimal("100")).status()).isEqualTo(PlanSubjectStatus.COMPLETADA);
        assertThat(subject.withAgentProgress(BigDecimal.ZERO).status()).isEqualTo(PlanSubjectStatus.PENDIENTE);
        // Cambiar el estado manualmente conserva el ultimo avance reportado.
        assertThat(subject.withAgentProgress(new BigDecimal("30")).withStatus(PlanSubjectStatus.COMPLETADA)
                .progressPercent()).isEqualByComparingTo("30");
    }

    @Test
    void agentProgressRejectsOutOfRangeValues() {
        PlanSubject subject = new PlanSubject(1, "Algebra", PlanSubjectStatus.PENDIENTE);
        for (String invalid : new String[] {"-1", "100.01", "10.555"}) {
            assertThatThrownBy(() -> subject.withAgentProgress(new BigDecimal(invalid)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> subject.withAgentProgress(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void restructuringKeepsReportedProgress() {
        Subject algebra = new Subject(1, "Algebra", "Bachillerato");
        Subject quimica = new Subject(2, "Quimica", "Bachillerato");
        AcademicPlan plan = AcademicPlan.create(7, "Objetivo", List.of(algebra))
                .withSubjectProgress(1, new BigDecimal("60"));

        AcademicPlan restructured = plan.restructure("Nuevo", List.of(algebra, quimica));

        assertThat(restructured.subjects()).extracting(PlanSubject::progressPercent)
                .containsExactly(new BigDecimal("60.00"), new BigDecimal("0.00"));
    }
}
