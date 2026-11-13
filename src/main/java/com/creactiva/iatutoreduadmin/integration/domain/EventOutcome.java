package com.creactiva.iatutoreduadmin.integration.domain;

/**
 * Resultado de procesar un evento entrante. IGNORADO significa que el evento era valido pero no tenia
 * efecto (por ejemplo, la materia no esta en el plan); DUPLICADO, que su eventId ya se habia procesado.
 */
public enum EventOutcome { PROCESADO, IGNORADO, DUPLICADO }
