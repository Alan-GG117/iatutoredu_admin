package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "ASESOR_ACADEMICO")
public class AcademicAdvisorEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_asesor")
    private Integer id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "id_usuario", nullable = false, unique = true)
    private UserEntity user;
    @Column(name = "region_asignada", nullable = false, length = 100)
    private String assignedRegion;
    protected AcademicAdvisorEntity() { }
    public AcademicAdvisorEntity(UserEntity user, String assignedRegion) {
        this.user = user; this.assignedRegion = assignedRegion;
    }
    public Integer getId() { return id; }
    public String getAssignedRegion() { return assignedRegion; }
}
