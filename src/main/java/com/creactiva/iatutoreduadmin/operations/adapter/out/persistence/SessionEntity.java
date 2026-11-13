package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.operations.domain.SessionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** SESION programada a partir de una reserva. */
@Entity
@Table(name = "SESION")
public class SessionEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_sesion")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false, updatable = false)
    private Integer studentId;
    @Column(name = "id_tutor", nullable = false, updatable = false)
    private Integer tutorId;
    @Column(name = "inicio", nullable = false, updatable = false)
    private LocalDateTime startAt;
    @Column(name = "fin", nullable = false, updatable = false)
    private LocalDateTime endAt;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "estado", nullable = false, length = 30)
    private SessionStatus status;
    @OneToOne(fetch = FetchType.EAGER) @JoinColumn(name = "id_reserva", unique = true, updatable = false)
    private BookingEntity booking;
    @Column(name = "enlace", length = 255, updatable = false)
    private String link;

    protected SessionEntity() { }
    public SessionEntity(BookingEntity booking, LocalDateTime endAt, String link) {
        this.booking = booking;
        this.studentId = booking.getStudentId();
        this.tutorId = booking.getTutorId();
        this.startAt = booking.getStartAt();
        this.endAt = endAt;
        this.status = SessionStatus.PROGRAMADA;
        this.link = link;
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public Integer getTutorId() { return tutorId; }
    public LocalDateTime getStartAt() { return startAt; }
    public LocalDateTime getEndAt() { return endAt; }
    public SessionStatus getStatus() { return status; }
    public BookingEntity getBooking() { return booking; }
    public String getLink() { return link; }
    public void setStatus(SessionStatus status) { this.status = status; }
}
