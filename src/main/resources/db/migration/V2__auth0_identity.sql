-- ========================================================
-- V2__auth0_identity.sql
-- Fase 1: identidad delegada en Auth0 (MySQL 8.0.16+).
-- ========================================================

-- 1. USUARIO: vinculo con Auth0 (claim sub) y contrasena local opcional.
--    auth0_sub es NULL solo en cuentas previas aun no vinculadas (UNIQUE admite multiples NULL).
ALTER TABLE USUARIO
    ADD COLUMN auth0_sub VARCHAR(128) NULL AFTER id_rol,
    ADD CONSTRAINT uk_usuario_auth0_sub UNIQUE (auth0_sub),
    MODIFY COLUMN contrasena_hash VARCHAR(255) NULL;

-- 2. ROL: el rol de asesor se llama igual que en Auth0. Renombra el valor que sembraba la version previa
--    de la aplicacion (RoleBootstrap) si existe; los usuarios conservan su id_rol.
UPDATE ROL SET nombre = 'ASESOR_ACADEMICO' WHERE nombre = 'ASESOR';

-- 3. ROL.nombre unico: requisito para que INSERT IGNORE sea idempotente.
ALTER TABLE ROL ADD CONSTRAINT uk_rol_nombre UNIQUE (nombre);

-- 4. Roles base (idempotente).
INSERT IGNORE INTO ROL (nombre) VALUES
    ('ESTUDIANTE'),
    ('TUTOR'),
    ('ASESOR_ACADEMICO'),
    ('ADMIN');
