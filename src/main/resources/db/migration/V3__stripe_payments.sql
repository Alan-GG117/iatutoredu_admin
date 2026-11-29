-- ========================================================
-- V3__stripe_payments.sql
-- Fase 2: cobros con Stripe Checkout + webhooks idempotentes (MySQL 8.0.16+).
-- ========================================================

-- 1. PAGO: trazabilidad con Stripe y ciclo de vida del cobro.
--    Un PAGO de Stripe nace PENDIENTE y solo el webhook firmado lo pasa a COMPLETADO o FALLIDO.
--    REEMBOLSADO queda reservado (los reembolsos automaticos estan fuera de esta fase).
--    Los UNIQUE admiten multiples NULL (pagos con monedero o recarga simulada no tienen datos de Stripe).
ALTER TABLE PAGO
    ADD COLUMN moneda VARCHAR(10) NOT NULL DEFAULT 'MXN' AFTER monto,
    ADD COLUMN estado VARCHAR(32) NOT NULL DEFAULT 'PENDIENTE' AFTER metodo_pago,
    ADD COLUMN stripe_session_id VARCHAR(255) NULL AFTER fecha,
    ADD COLUMN stripe_payment_intent_id VARCHAR(255) NULL AFTER stripe_session_id,
    ADD CONSTRAINT uk_pago_stripe_session UNIQUE (stripe_session_id),
    ADD CONSTRAINT uk_pago_stripe_payment_intent UNIQUE (stripe_payment_intent_id),
    ADD CONSTRAINT ck_pago_estado CHECK (estado IN ('PENDIENTE', 'COMPLETADO', 'FALLIDO', 'REEMBOLSADO'));

-- Los pagos previos (monedero y recargas simuladas) ya se habian aplicado: quedan COMPLETADO.
UPDATE PAGO SET estado = 'COMPLETADO' WHERE stripe_session_id IS NULL;

-- 2. MOVIMIENTO_MONEDERO: enlace opcional con el PAGO que origino el abono. UNIQUE: un pago abona a lo mas
--    una vez (segunda barrera de idempotencia, ademas de EVENTO_PROCESADO).
ALTER TABLE MOVIMIENTO_MONEDERO
    ADD COLUMN id_pago INT NULL AFTER fecha,
    ADD CONSTRAINT uk_movimiento_pago UNIQUE (id_pago),
    ADD CONSTRAINT fk_movimiento_pago
        FOREIGN KEY (id_pago) REFERENCES PAGO(id_pago)
        ON UPDATE CASCADE ON DELETE SET NULL;

-- 3. EVENTO_PROCESADO: ademas de UUID (agente IA, 36 caracteres) guarda ids de eventos de Stripe (evt_...),
--    sin longitud maxima documentada. 255 caracteres utf8mb4 = 1020 bytes, dentro del limite de llave InnoDB.
ALTER TABLE EVENTO_PROCESADO
    MODIFY COLUMN id_evento VARCHAR(255) NOT NULL;
