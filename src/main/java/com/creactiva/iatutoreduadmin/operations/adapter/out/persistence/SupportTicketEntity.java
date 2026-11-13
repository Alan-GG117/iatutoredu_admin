package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.operations.domain.TicketPriority;
import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** SOPORTE. Las marcas de tiempo de creacion y cierre sustentan la medicion del SLA. */
@Entity
@Table(name = "SOPORTE")
public class SupportTicketEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_soporte")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false, updatable = false)
    private Integer studentId;
    @Column(name = "id_asesor")
    private Integer advisorId;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "estado", nullable = false, length = 30)
    private TicketStatus status;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "prioridad", nullable = false, length = 20)
    private TicketPriority priority;
    @Column(name = "descripcion", nullable = false, updatable = false, length = 2000)
    private String description;
    @Column(name = "respuesta", length = 2000)
    private String response;
    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "fecha_asignacion")
    private LocalDateTime assignedAt;
    @Column(name = "fecha_primera_respuesta")
    private LocalDateTime firstResponseAt;
    @Column(name = "fecha_cierre")
    private LocalDateTime closedAt;

    protected SupportTicketEntity() { }
    public SupportTicketEntity(Integer studentId, String description, LocalDateTime createdAt) {
        this.studentId = studentId;
        this.description = description;
        this.createdAt = createdAt;
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public Integer getAdvisorId() { return advisorId; }
    public TicketStatus getStatus() { return status; }
    public TicketPriority getPriority() { return priority; }
    public String getDescription() { return description; }
    public String getResponse() { return response; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getAssignedAt() { return assignedAt; }
    public LocalDateTime getFirstResponseAt() { return firstResponseAt; }
    public LocalDateTime getClosedAt() { return closedAt; }

    /** Copia el estado mutable del ticket de dominio. */
    public void apply(TicketStatus status, TicketPriority priority, Integer advisorId, String response,
                      LocalDateTime assignedAt, LocalDateTime firstResponseAt, LocalDateTime closedAt) {
        this.status = status;
        this.priority = priority;
        this.advisorId = advisorId;
        this.response = response;
        this.assignedAt = assignedAt;
        this.firstResponseAt = firstResponseAt;
        this.closedAt = closedAt;
    }
}
