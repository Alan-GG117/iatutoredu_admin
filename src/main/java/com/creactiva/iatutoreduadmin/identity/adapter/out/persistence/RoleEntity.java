package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "ROL")
public class RoleEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_rol")
    private Integer id;
    @Column(name = "nombre", nullable = false, unique = true, length = 50)
    private String name;
    @Column(name = "permisos", columnDefinition = "TEXT")
    private String permissions;

    protected RoleEntity() { }
    public RoleEntity(String name) { this.name = name; }
    public Integer getId() { return id; }
    public String getName() { return name; }
}
