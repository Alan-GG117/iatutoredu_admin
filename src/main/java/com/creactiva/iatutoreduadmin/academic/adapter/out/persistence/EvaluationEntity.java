package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "EVALUACION")
public class EvaluationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_evaluacion")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false)
    private Integer studentId;
    @Column(name = "puntaje", nullable = false, precision = 5, scale = 2)
    private BigDecimal score;
    @Column(name = "retroalimentacion", columnDefinition = "TEXT")
    private String feedback;

    protected EvaluationEntity() { }
    public EvaluationEntity(Integer studentId, BigDecimal score, String feedback) {
        this.studentId = studentId; this.score = score; this.feedback = feedback;
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public BigDecimal getScore() { return score; }
    public String getFeedback() { return feedback; }
}
