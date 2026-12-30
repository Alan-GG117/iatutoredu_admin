package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "USUARIO")
public class UserEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_usuario")
    private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "id_rol", nullable = false)
    private RoleEntity role;
    /** Identificador del usuario en Auth0 (claim sub). Nulo solo en cuentas previas aun no vinculadas (V2). */
    @Column(name = "auth0_sub", unique = true, length = 128)
    private String auth0Sub;
    @Column(name = "nombre", nullable = false, length = 120)
    private String name;
    @Column(name = "correo", nullable = false, unique = true, length = 150)
    private String email;
    /** Ya no se gestionan contrasenas locales (Auth0); se conserva la columna para cuentas previas. */
    @Column(name = "contrasena_hash", length = 255)
    private String passwordHash;
    /** Falso si la cuenta esta bloqueada (V4); refleja {@code blocked} de Auth0. */
    @Column(name = "activo", nullable = false) @ColumnDefault("true")
    private boolean active = true;
    @CreationTimestamp @Column(name = "fecha_registro", updatable = false)
    private LocalDateTime registeredAt;

    protected UserEntity() { }
    public UserEntity(RoleEntity role, String auth0Sub, String name, String email) {
        this.role = role; this.auth0Sub = auth0Sub; this.name = name; this.email = email;
    }
    public Integer getId() { return id; }
    public RoleEntity getRole() { return role; }
    public String getAuth0Sub() { return auth0Sub; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public boolean isActive() { return active; }
    public void updateProfile(String name, String email) { this.name = name; this.email = email; }
    public void changeActive(boolean active) { this.active = active; }
    public void changeRole(RoleEntity role) { this.role = role; }
    public void linkAuth0Sub(String auth0Sub) { this.auth0Sub = auth0Sub; }
}
