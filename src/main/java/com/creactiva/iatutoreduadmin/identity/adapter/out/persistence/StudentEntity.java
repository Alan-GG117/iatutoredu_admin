package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "ESTUDIANTE")
public class StudentEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_estudiante")
    private Integer id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "id_usuario", nullable = false, unique = true)
    private UserEntity user;
    @Column(name = "programa_academico", nullable = false, length = 100)
    private String academicProgram;
    @Column(name = "estatus", nullable = false, length = 30)
    private String status;

    protected StudentEntity() { }
    public StudentEntity(UserEntity user, String academicProgram) {
        this.user = user; this.academicProgram = academicProgram; this.status = "NUEVO";
    }
    public String getStatus() { return status; }
    public Integer getId() { return id; }
}
