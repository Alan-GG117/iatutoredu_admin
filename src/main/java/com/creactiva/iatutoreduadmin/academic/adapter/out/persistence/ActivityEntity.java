package com.creactiva.iatutoreduadmin.academic.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "ACTIVIDAD_TAREA")
public class ActivityEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_actividad")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false)
    private Integer studentId;
    @Column(name = "tipo", nullable = false, length = 50)
    private String type;
    @Column(name = "estado", nullable = false, length = 30)
    private String status;

    protected ActivityEntity() { }
    public ActivityEntity(Integer studentId, String type, String status) {
        this.studentId = studentId; this.type = type; this.status = status;
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public String getType() { return type; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
