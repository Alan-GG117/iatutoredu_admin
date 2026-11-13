package com.creactiva.iatutoreduadmin.crm.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.crm.domain.EstadoDocumento;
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
@Table(name = "DOCUMENTO")
public class CrmDocumentoEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_documento")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false)
    private Integer studentId;
    @Column(name = "nombre", nullable = false, length = 255)
    private String name;
    @Column(name = "tipo", nullable = false, length = 50)
    private String type;
    @Enumerated(EnumType.STRING) @Column(name = "estado_revision", nullable = false, length = 20)
    private EstadoDocumento status;
    @Column(name = "id_usuario_revisor")
    private Integer reviewerUserId;
    @Column(name = "observacion_revision", length = 500)
    private String reviewNote;
    @CreationTimestamp @Column(name = "fecha_carga", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "fecha_revision")
    private LocalDateTime reviewedAt;

    protected CrmDocumentoEntity() { }
    public CrmDocumentoEntity(Integer studentId, String name, String type) {
        this.studentId = studentId;
        this.name = name;
        this.type = type;
        this.status = EstadoDocumento.PENDIENTE;
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public String getName() { return name; }
    public String getType() { return type; }
    public EstadoDocumento getStatus() { return status; }
    public Integer getReviewerUserId() { return reviewerUserId; }
    public String getReviewNote() { return reviewNote; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void review(EstadoDocumento status, Integer reviewerUserId, String note) {
        this.status = status;
        this.reviewerUserId = reviewerUserId;
        this.reviewNote = note;
        this.reviewedAt = LocalDateTime.now();
    }
}
