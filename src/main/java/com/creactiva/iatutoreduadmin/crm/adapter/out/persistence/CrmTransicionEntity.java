package com.creactiva.iatutoreduadmin.crm.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.crm.domain.ExpedienteEstado;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "CRM_TRANSICION")
public class CrmTransicionEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_transicion")
    private Integer id;
    @Column(name = "id_expediente", nullable = false)
    private Integer expedienteId;
    @Enumerated(EnumType.STRING) @Column(name = "estado_anterior", length = 32)
    private ExpedienteEstado previousStatus;
    @Enumerated(EnumType.STRING) @Column(name = "estado_nuevo", nullable = false, length = 32)
    private ExpedienteEstado newStatus;
    @Column(name = "id_usuario_actor")
    private Integer actorUserId;
    @Column(name = "observacion", length = 500)
    private String note;
    @CreationTimestamp @Column(name = "fecha", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CrmTransicionEntity() { }
    public CrmTransicionEntity(Integer expedienteId, ExpedienteEstado previousStatus,
                               ExpedienteEstado newStatus, Integer actorUserId, String note) {
        this.expedienteId = expedienteId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.actorUserId = actorUserId;
        this.note = note;
    }
    public Integer getId() { return id; }
    public ExpedienteEstado getPreviousStatus() { return previousStatus; }
    public ExpedienteEstado getNewStatus() { return newStatus; }
    public Integer getActorUserId() { return actorUserId; }
    public String getNote() { return note; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
