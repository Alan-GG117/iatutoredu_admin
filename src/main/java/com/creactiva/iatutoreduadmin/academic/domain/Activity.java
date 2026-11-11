package com.creactiva.iatutoreduadmin.academic.domain;

public record Activity(Integer id, Integer studentId, String type, ActivityStatus status) {

    public static Activity pending(Integer studentId, String type) {
        return new Activity(null, studentId, type, ActivityStatus.PENDIENTE);
    }

    public boolean isCompleted() {
        return status == ActivityStatus.COMPLETADA;
    }

    public Activity complete() {
        return new Activity(id, studentId, type, ActivityStatus.COMPLETADA);
    }
}
