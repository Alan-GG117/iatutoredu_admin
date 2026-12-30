-- ========================================================
-- V4__admin_user_status.sql
-- Gestion administrativa de usuarios: estado de la cuenta (MySQL 8.0.16+).
-- ========================================================

-- activo = FALSE refleja una cuenta bloqueada en Auth0 (blocked = true). Las cuentas previas quedan activas.
ALTER TABLE USUARIO
    ADD COLUMN activo BOOLEAN NOT NULL DEFAULT TRUE AFTER contrasena_hash;
