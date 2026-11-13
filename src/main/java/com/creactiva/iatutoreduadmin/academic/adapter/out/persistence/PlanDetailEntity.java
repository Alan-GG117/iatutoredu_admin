package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "DETALLE_PLAN")
public class PlanDetailEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_detalle")
    private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "id_plan", nullable = false)
    private AcademicPlanEntity plan;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "id_materia", nullable = false)
    private SubjectEntity subject;
    @Column(name = "estado", nullable = false, length = 30)
    private String status;
    /** Avance por materia reportado por el agente IA (fase 6). */
    @Column(name = "porcentaje_avance", nullable = false, precision = 5, scale = 2)
    private BigDecimal progressPercent;

    protected PlanDetailEntity() { }
    public PlanDetailEntity(AcademicPlanEntity plan, SubjectEntity subject, String status) {
        this(plan, subject, status, BigDecimal.ZERO.setScale(2));
    }
    public PlanDetailEntity(AcademicPlanEntity plan, SubjectEntity subject, String status,
                            BigDecimal progressPercent) {
        this.plan = plan; this.subject = subject; this.status = status; this.progressPercent = progressPercent;
    }
    public SubjectEntity getSubject() { return subject; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getProgressPercent() { return progressPercent; }
    public void setProgressPercent(BigDecimal progressPercent) { this.progressPercent = progressPercent; }
}
