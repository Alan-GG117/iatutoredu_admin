package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "PROGRESO_ACADEMICO")
public class ProgressEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_progreso")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false)
    private Integer studentId;
    @Column(name = "porcentaje_avance", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentage;

    protected ProgressEntity() { }
    public ProgressEntity(Integer studentId) { this.studentId = studentId; }
    public BigDecimal getPercentage() { return percentage; }
    public void setPercentage(BigDecimal percentage) { this.percentage = percentage; }
}
