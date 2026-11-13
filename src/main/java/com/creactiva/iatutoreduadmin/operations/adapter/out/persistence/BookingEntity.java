package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.operations.domain.BillingMode;
import com.creactiva.iatutoreduadmin.operations.domain.BookingStatus;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** RESERVA_HORA_TUTOR. Solo el estado cambia despues de crearse; el resto respalda el cobro. */
@Entity
@Table(name = "RESERVA_HORA_TUTOR")
public class BookingEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_reserva")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false, updatable = false)
    private Integer studentId;
    @Column(name = "id_tutor", nullable = false, updatable = false)
    private Integer tutorId;
    /** VARCHAR en el esquema; se fija el tipo para que Hibernate no espere un ENUM nativo de MySQL. */
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private BookingStatus status;
    @Column(name = "id_materia", nullable = false, updatable = false)
    private Integer subjectId;
    @Column(name = "inicio", nullable = false, updatable = false)
    private LocalDateTime startAt;
    @Column(name = "duracion_minutos", nullable = false, updatable = false)
    private Integer durationMinutes;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "modalidad_cobro", nullable = false, updatable = false, length = 20)
    private BillingMode billingMode;
    @Column(name = "monto", nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal amount;
    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected BookingEntity() { }
    public BookingEntity(Integer studentId, Integer tutorId, Integer subjectId, LocalDateTime startAt,
                         Integer durationMinutes, BillingMode billingMode, BigDecimal amount,
                         LocalDateTime createdAt) {
        this.studentId = studentId;
        this.tutorId = tutorId;
        this.status = BookingStatus.CONFIRMADA;
        this.subjectId = subjectId;
        this.startAt = startAt;
        this.durationMinutes = durationMinutes;
        this.billingMode = billingMode;
        this.amount = amount;
        this.createdAt = createdAt;
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public Integer getTutorId() { return tutorId; }
    public BookingStatus getStatus() { return status; }
    public Integer getSubjectId() { return subjectId; }
    public LocalDateTime getStartAt() { return startAt; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public BillingMode getBillingMode() { return billingMode; }
    public BigDecimal getAmount() { return amount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setStatus(BookingStatus status) { this.status = status; }
}
