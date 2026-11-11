package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "PLAN_ACADEMICO")
public class AcademicPlanEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_plan")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false)
    private Integer studentId;
    @Column(name = "objetivo", nullable = false, columnDefinition = "TEXT")
    private String objective;
    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<PlanDetailEntity> details = new ArrayList<>();

    protected AcademicPlanEntity() { }
    public AcademicPlanEntity(Integer studentId) { this.studentId = studentId; }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public String getObjective() { return objective; }
    public void setObjective(String objective) { this.objective = objective; }
    public List<PlanDetailEntity> getDetails() { return details; }
}
