package com.creactiva.iatutoreduadmin.finance.application;

/**
 * Resultado de procesar un webhook de la pasarela. Los nombres coinciden con los de EVENTO_PROCESADO.resultado
 * que ya usa el modulo de integracion. IGNORADO: evento valido sin efecto (tipo no atendido, pago ya resuelto,
 * sesion desconocida o montos que no cuadran); DUPLICADO: su id ya estaba registrado.
 */
public enum WebhookOutcome { PROCESADO, IGNORADO, DUPLICADO }
