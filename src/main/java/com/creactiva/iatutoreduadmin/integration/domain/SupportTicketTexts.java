package com.creactiva.iatutoreduadmin.integration.domain;

/** Descripciones de los tickets generados por eventos del agente; caben en SOPORTE.descripcion. */
public final class SupportTicketTexts {
    /** Longitud de SOPORTE.descripcion. */
    public static final int MAX_DESCRIPTION = 2000;
    private static final String ELLIPSIS = "...";

    private SupportTicketTexts() { }

    /** Motivo completo y contexto de la conversacion recortado para no exceder el maximo. */
    public static String humanTutorRequest(String reason, String context) {
        String header = "[Derivacion del Tutor IA] Motivo: " + reason.strip();
        if (context == null || context.isBlank()) {
            return truncate(header, MAX_DESCRIPTION);
        }
        String withContext = header + "\nContexto: " + context.strip();
        return truncate(withContext, MAX_DESCRIPTION);
    }

    public static String dropoutRisk(int inactiveDays) {
        return "[Riesgo de abandono] El Tutor IA detecto " + inactiveDays
                + " dias consecutivos sin actividad del estudiante. Dar seguimiento.";
    }

    static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - ELLIPSIS.length()) + ELLIPSIS;
    }
}
