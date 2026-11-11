package com.creactiva.iatutoreduadmin.academic.adapter.in.web;

import com.creactiva.iatutoreduadmin.academic.domain.PlanSubjectStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Cuerpos de peticion del modulo academico. Los limites de texto respetan las columnas de schema.sql. */
public final class AcademicRequests {
    /** Columnas TEXT (65,535 bytes) con caracteres utf8mb4 de hasta 4 bytes. */
    static final int MAX_TEXT_CHARS = 16_000;

    private AcademicRequests() { }

    public record SubjectRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 60) String educationLevel) { }

    public record PlanRequest(
            @NotBlank @Size(max = MAX_TEXT_CHARS) String objective,
            @NotEmpty List<@NotNull @Positive Integer> subjectIds) { }

    public record PlanSubjectStatusRequest(@NotNull PlanSubjectStatus status) { }

    public record ActivityRequest(@NotBlank @Size(max = 50) String type) { }

    public record EvaluationRequest(
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal score,
            @Size(max = MAX_TEXT_CHARS) String feedback) { }
}
