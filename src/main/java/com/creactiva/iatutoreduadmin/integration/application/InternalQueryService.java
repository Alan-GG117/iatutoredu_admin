package com.creactiva.iatutoreduadmin.integration.application;

import com.creactiva.iatutoreduadmin.integration.application.port.out.StudentReadPort;
import com.creactiva.iatutoreduadmin.integration.application.port.out.SubscriptionGateway;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Lecturas rapidas que el agente IA consulta en linea (perfil y suscripcion). Devuelven solo lo necesario:
 * el correo y otros datos personales no se exponen al agente (minimizacion de datos).
 */
@Service
public class InternalQueryService {
    private final StudentReadPort students;
    private final SubscriptionGateway subscriptions;

    public InternalQueryService(StudentReadPort students, SubscriptionGateway subscriptions) {
        this.students = students;
        this.subscriptions = subscriptions;
    }

    @Transactional(readOnly = true)
    public StudentProfile profile(Integer studentId) {
        return students.findProfile(studentId).orElseThrow(this::notFound);
    }

    @Transactional(readOnly = true)
    public StudentSubscription subscription(Integer studentId) {
        if (!students.studentExists(studentId)) {
            throw notFound();
        }
        return subscriptions.findActiveSubscription(studentId)
                .orElseGet(() -> StudentSubscription.inactive(studentId));
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "No se encontro el estudiante.");
    }

    public record StudentProfile(Integer studentId, String name, String academicProgram, String status) { }

    public record StudentSubscription(Integer studentId, boolean active, Integer membershipId, String membershipName,
                                      LocalDateTime startedAt, LocalDateTime expiresAt) {
        static StudentSubscription inactive(Integer studentId) {
            return new StudentSubscription(studentId, false, null, null, null, null);
        }
    }
}
