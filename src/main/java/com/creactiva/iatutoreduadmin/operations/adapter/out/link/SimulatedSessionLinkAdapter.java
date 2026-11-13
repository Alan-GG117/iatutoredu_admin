package com.creactiva.iatutoreduadmin.operations.adapter.out.link;

import com.creactiva.iatutoreduadmin.operations.application.port.out.SessionLinkPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Liga simulada: base configurable + identificador aleatorio. No crea una sala real; se sustituira al
 * integrar un proveedor de videoconferencia.
 */
@Component
public class SimulatedSessionLinkAdapter implements SessionLinkPort {
    private final String baseUrl;

    public SimulatedSessionLinkAdapter(@Value("${app.tutoring.session-link-base-url}") String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("SESSION_LINK_BASE_URL no puede estar vacia.");
        }
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    public String newLink() {
        return baseUrl + "/" + UUID.randomUUID();
    }
}
