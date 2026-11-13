package com.creactiva.iatutoreduadmin.integration.adapter.in.web;

import com.creactiva.iatutoreduadmin.integration.application.InternalQueryService;
import com.creactiva.iatutoreduadmin.integration.application.InternalQueryService.StudentProfile;
import com.creactiva.iatutoreduadmin.integration.application.InternalQueryService.StudentSubscription;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lecturas rapidas para el agente IA (perfil y estatus de suscripcion). {@code studentId} es id_estudiante. */
@RestController
@RequestMapping("/api/v1/internal/students")
public class InternalQueryController {
    private final InternalQueryService queries;

    public InternalQueryController(InternalQueryService queries) {
        this.queries = queries;
    }

    @GetMapping("/{studentId}/profile")
    public StudentProfile profile(@PathVariable Integer studentId) {
        return queries.profile(studentId);
    }

    @GetMapping("/{studentId}/subscription")
    public StudentSubscription subscription(@PathVariable Integer studentId) {
        return queries.subscription(studentId);
    }
}
