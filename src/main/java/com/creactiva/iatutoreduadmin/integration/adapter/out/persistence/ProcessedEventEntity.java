package com.creactiva.iatutoreduadmin.integration.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.integration.domain.EventOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

import java.time.LocalDateTime;

/**
 * EVENTO_PROCESADO. Una instancia creada por la aplicacion siempre es nueva ({@link Persistable#isNew()}): se
 * inserta con persist, y un eventId registrado en paralelo falla por llave primaria en lugar de sobrescribirse.
 */
@Entity
@Table(name = "EVENTO_PROCESADO")
public class ProcessedEventEntity implements Persistable<String> {
    /** UUID del agente IA o id {@code evt_...} de Stripe (finanzas); VARCHAR(255) desde V3. */
    @Id @Column(name = "id_evento", length = 255)
    private String id;
    @Column(name = "tipo", nullable = false, length = 60, updatable = false)
    private String type;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "resultado", nullable = false, length = 20, updatable = false)
    private EventOutcome outcome;
    @Column(name = "fecha_recepcion", nullable = false, updatable = false)
    private LocalDateTime receivedAt;
    @Transient
    private boolean fresh = true;

    protected ProcessedEventEntity() { }
    public ProcessedEventEntity(String id, String type, EventOutcome outcome, LocalDateTime receivedAt) {
        this.id = id;
        this.type = type;
        this.outcome = outcome;
        this.receivedAt = receivedAt;
    }

    @PostLoad
    void markLoaded() {
        this.fresh = false;
    }

    @Override public String getId() { return id; }
    @Override public boolean isNew() { return fresh; }
    public String getType() { return type; }
    public EventOutcome getOutcome() { return outcome; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
}
