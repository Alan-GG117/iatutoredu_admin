package com.creactiva.iatutoreduadmin.crm.adapter.in.web;

import com.creactiva.iatutoreduadmin.crm.domain.EstadoDocumento;
import com.creactiva.iatutoreduadmin.crm.domain.ExpedienteEstado;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class CrmRequests {
    private CrmRequests() { }

    public record StatusRequest(@NotNull ExpedienteEstado status, @Size(max = 500) String note) { }
    public record DocumentRequest(@NotBlank @Size(max = 255) String name,
                                  @NotBlank @Size(max = 50) String type) { }
    public record DocumentReviewRequest(@NotNull EstadoDocumento status, @Size(max = 500) String note) { }
    public record AdvisorRequest(@NotNull Integer advisorId) { }
}
