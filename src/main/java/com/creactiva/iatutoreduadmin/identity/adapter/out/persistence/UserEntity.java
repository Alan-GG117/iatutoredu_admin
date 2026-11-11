package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "USUARIO")
public class UserEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_usuario")
    private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "id_rol", nullable = false)
    private RoleEntity role;
    @Column(name = "nombre", nullable = false, length = 120)
    private String name;
    @Column(name = "correo", nullable = false, unique = true, length = 150)
    private String email;
    @Column(name = "contrasena_hash", nullable = false, length = 255)
    private String passwordHash;
    @CreationTimestamp @Column(name = "fecha_registro", updatable = false)
    private LocalDateTime registeredAt;

    protected UserEntity() { }
    public UserEntity(RoleEntity role, String name, String email, String passwordHash) {
        this.role = role; this.name = name; this.email = email; this.passwordHash = passwordHash;
    }
    public Integer getId() { return id; }
    public RoleEntity getRole() { return role; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
}
