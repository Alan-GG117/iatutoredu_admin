package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "MATERIA")
public class SubjectEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_materia")
    private Integer id;
    @Column(name = "nombre", nullable = false, length = 120)
    private String name;
    @Column(name = "nivel_educativo", nullable = false, length = 60)
    private String educationLevel;

    protected SubjectEntity() { }
    public SubjectEntity(String name, String educationLevel) {
        this.name = name; this.educationLevel = educationLevel;
    }
    public Integer getId() { return id; }
    public String getName() { return name; }
    public String getEducationLevel() { return educationLevel; }
    public void update(String name, String educationLevel) {
        this.name = name; this.educationLevel = educationLevel;
    }
}
