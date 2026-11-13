package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "TUTOR")
public class TutorEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_tutor")
    private Integer id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "id_usuario", nullable = false, unique = true)
    private UserEntity user;
    @Column(name = "especialidad", nullable = false, length = 100)
    private String specialty;
    protected TutorEntity() { }
    public TutorEntity(UserEntity user, String specialty) {
        this.user = user; this.specialty = specialty;
    }
    public Integer getId() { return id; }
    public String getSpecialty() { return specialty; }
}
