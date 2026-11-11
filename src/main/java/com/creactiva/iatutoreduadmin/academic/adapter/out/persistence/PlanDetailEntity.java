package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import jakarta.persistence.*;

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

    protected PlanDetailEntity() { }
    public PlanDetailEntity(AcademicPlanEntity plan, SubjectEntity subject, String status) {
        this.plan = plan; this.subject = subject; this.status = status;
    }
    public SubjectEntity getSubject() { return subject; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
