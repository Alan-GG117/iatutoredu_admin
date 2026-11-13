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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "CRM_EXPEDIENTE")
public class CrmExpedienteEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_expediente")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false, unique = true)
    private Integer studentId;
    @Column(name = "id_asesor")
    private Integer advisorId;
    @Enumerated(EnumType.STRING) @Column(name = "estado", nullable = false, length = 32)
    private ExpedienteEstado status;
    @CreationTimestamp @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @UpdateTimestamp @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime updatedAt;

    protected CrmExpedienteEntity() { }
    public CrmExpedienteEntity(Integer studentId) {
        this.studentId = studentId;
        this.status = ExpedienteEstado.NUEVO;
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public Integer getAdvisorId() { return advisorId; }
    public ExpedienteEstado getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setAdvisorId(Integer advisorId) { this.advisorId = advisorId; }
    public void setStatus(ExpedienteEstado status) { this.status = status; }
}
