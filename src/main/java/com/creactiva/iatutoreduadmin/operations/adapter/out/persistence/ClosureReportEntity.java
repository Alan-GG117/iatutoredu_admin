package com.creactiva.iatutoreduadmin.operations.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** REPORTE_CIERRE. Sin setters y con columnas no actualizables: el informe no se modifica. */
@Entity
@Table(name = "REPORTE_CIERRE")
public class ClosureReportEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_reporte")
    private Integer id;
    @Column(name = "id_sesion", nullable = false, unique = true, updatable = false)
    private Integer sessionId;
    @Column(name = "id_usuario_autor", updatable = false)
    private Integer authorUserId;
    @Column(name = "temas_abordados", nullable = false, updatable = false, length = 2000)
    private String topics;
    @Column(name = "obstaculos", nullable = false, updatable = false, length = 2000)
    private String obstacles;
    @Column(name = "actividades_sugeridas", nullable = false, updatable = false, length = 2000)
    private String suggestedActivities;
    @Column(name = "grado_comprension", nullable = false, updatable = false, length = 500)
    private String comprehension;
    @Column(name = "requiere_continuidad", nullable = false, updatable = false)
    private Boolean continuityRequired;
    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime recordedAt;

    protected ClosureReportEntity() { }
    public ClosureReportEntity(Integer sessionId, Integer authorUserId, String topics, String obstacles,
                               String suggestedActivities, String comprehension, Boolean continuityRequired,
                               LocalDateTime recordedAt) {
        this.sessionId = sessionId;
        this.authorUserId = authorUserId;
        this.topics = topics;
        this.obstacles = obstacles;
        this.suggestedActivities = suggestedActivities;
        this.comprehension = comprehension;
        this.continuityRequired = continuityRequired;
        this.recordedAt = recordedAt;
    }
    public Integer getId() { return id; }
    public Integer getSessionId() { return sessionId; }
    public Integer getAuthorUserId() { return authorUserId; }
    public String getTopics() { return topics; }
    public String getObstacles() { return obstacles; }
    public String getSuggestedActivities() { return suggestedActivities; }
    public String getComprehension() { return comprehension; }
    public Boolean getContinuityRequired() { return continuityRequired; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
}
