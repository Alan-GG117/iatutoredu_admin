package com.creactiva.iatutoreduadmin.operations.adapter.in.web;

import com.creactiva.iatutoreduadmin.operations.domain.TicketStatus;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * Conversion de parametros de consulta opcionales. Se hace aqui para responder 400 con un mensaje claro
 * ante valores invalidos en lugar de depender de la conversion automatica de Spring.
 */
final class QueryParams {
    private QueryParams() { }

    static LocalDateTime dateTime(String name, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    name + " debe tener formato ISO-8601 (por ejemplo 2026-11-20T16:00).");
        }
    }

    static TicketStatus ticketStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return TicketStatus.valueOf(value.trim());
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status debe ser ABIERTO, EN_REVISION o CERRADO.");
        }
    }
}
