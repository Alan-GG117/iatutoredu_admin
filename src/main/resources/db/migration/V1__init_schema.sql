-- ========================================================
-- V1__init_schema.sql
-- Esquema inicial de iaTutorEDU (MySQL 8.0.16+ / AWS RDS for MySQL).
-- Derivado de docs/database/schema.sql sin instrucciones destructivas
-- (sin DROP TABLE / DROP DATABASE / CREATE DATABASE / USE): Flyway lo
-- aplica sobre la base configurada en DB_URL.
-- Las restricciones CHECK requieren MySQL 8.0.16 o posterior.
-- ========================================================

-- ========================================================
-- 1. MÓDULO DE USUARIOS Y ROLES
-- ========================================================

CREATE TABLE ROL (
    id_rol INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(50) NOT NULL,
    permisos TEXT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE USUARIO (
    id_usuario INT AUTO_INCREMENT PRIMARY KEY,
    id_rol INT NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    correo VARCHAR(150) NOT NULL UNIQUE,
    contrasena_hash VARCHAR(255) NOT NULL,
    fecha_registro DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_usuario_rol
        FOREIGN KEY (id_rol) REFERENCES ROL(id_rol)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Subtipos con relación 1:1 o 1:0..1 (UNIQUE en id_usuario)
CREATE TABLE ESTUDIANTE (
    id_estudiante INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL UNIQUE,
    programa_academico VARCHAR(100) NOT NULL,
    estatus VARCHAR(30) NOT NULL DEFAULT 'ACTIVO',
    CONSTRAINT fk_estudiante_usuario
        FOREIGN KEY (id_usuario) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE TUTOR (
    id_tutor INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL UNIQUE,
    especialidad VARCHAR(100) NOT NULL,
    CONSTRAINT fk_tutor_usuario
        FOREIGN KEY (id_usuario) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE ASESOR_ACADEMICO (
    id_asesor INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL UNIQUE,
    region_asignada VARCHAR(100) NOT NULL,
    CONSTRAINT fk_asesor_usuario
        FOREIGN KEY (id_usuario) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ========================================================
-- 2. MÓDULO FINANCIERO Y MEMBRESÍAS
-- ========================================================

CREATE TABLE MEMBRESIA (
    id_membresia INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    precio DECIMAL(10, 2) NOT NULL,
    duracion_dias INT NOT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE PAGO (
    id_pago INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL,
    id_membresia INT NULL,
    monto DECIMAL(10, 2) NOT NULL,
    metodo_pago VARCHAR(50) NOT NULL,
    fecha DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pago_usuario
        FOREIGN KEY (id_usuario) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_pago_membresia
        FOREIGN KEY (id_membresia) REFERENCES MEMBRESIA(id_membresia)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Un monedero por estudiante (1:1)
CREATE TABLE MONEDERO (
    id_monedero INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL UNIQUE,
    saldo_actual DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    CONSTRAINT fk_monedero_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE MOVIMIENTO_MONEDERO (
    id_movimiento INT AUTO_INCREMENT PRIMARY KEY,
    id_monedero INT NOT NULL,
    tipo_movimiento ENUM('ABONO', 'CARGO') NOT NULL,
    monto DECIMAL(10, 2) NOT NULL,
    fecha DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_movimiento_monedero
        FOREIGN KEY (id_monedero) REFERENCES MONEDERO(id_monedero)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ========================================================
-- 3. MÓDULO ACADÉMICO Y PROGRESO
-- ========================================================

CREATE TABLE MATERIA (
    id_materia INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL,
    nivel_educativo VARCHAR(60) NOT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE PLAN_ACADEMICO (
    id_plan INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    objetivo TEXT NOT NULL,
    CONSTRAINT fk_plan_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE DETALLE_PLAN (
    id_detalle INT AUTO_INCREMENT PRIMARY KEY,
    id_plan INT NOT NULL,
    id_materia INT NOT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
    -- Fase 6: avance por materia reportado por el agente IA (NivelProgresoActualizado)
    porcentaje_avance DECIMAL(5, 2) NOT NULL DEFAULT 0.00,
    CONSTRAINT chk_detalle_porcentaje CHECK (porcentaje_avance BETWEEN 0 AND 100),
    CONSTRAINT fk_detalle_plan
        FOREIGN KEY (id_plan) REFERENCES PLAN_ACADEMICO(id_plan)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_detalle_materia
        FOREIGN KEY (id_materia) REFERENCES MATERIA(id_materia)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE PROGRESO_ACADEMICO (
    id_progreso INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    porcentaje_avance DECIMAL(5, 2) NOT NULL DEFAULT 0.00,
    CONSTRAINT fk_progreso_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE EVALUACION (
    id_evaluacion INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    puntaje DECIMAL(5, 2) NOT NULL,
    retroalimentacion TEXT NULL,
    CONSTRAINT fk_evaluacion_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE ACTIVIDAD_TAREA (
    id_actividad INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    tipo VARCHAR(50) NOT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
    CONSTRAINT fk_actividad_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ========================================================
-- 4. MÓDULO OPERATIVO, INTERACCIÓN CHAT Y SOPORTE
-- ========================================================

CREATE TABLE SOPORTE (
    id_soporte INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    id_asesor INT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'ABIERTO',
    prioridad VARCHAR(20) NOT NULL DEFAULT 'MEDIA',
    -- Fase 5: contenido del ticket y marcas de tiempo para medir el SLA (RF-28, RF-29)
    descripcion VARCHAR(2000) NOT NULL,
    respuesta VARCHAR(2000) NULL,
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_asignacion DATETIME NULL,
    fecha_primera_respuesta DATETIME NULL,
    fecha_cierre DATETIME NULL,
    CONSTRAINT fk_soporte_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_soporte_asesor
        FOREIGN KEY (id_asesor) REFERENCES ASESOR_ACADEMICO(id_asesor)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE DOCUMENTO (
    id_documento INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    nombre VARCHAR(255) NOT NULL,
    tipo VARCHAR(50) NOT NULL,
    estado_revision VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    id_usuario_revisor INT NULL,
    observacion_revision VARCHAR(500) NULL,
    fecha_carga DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_revision DATETIME NULL,
    CONSTRAINT fk_documento_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_documento_revisor
        FOREIGN KEY (id_usuario_revisor) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE CRM_EXPEDIENTE (
    id_expediente INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL UNIQUE,
    id_asesor INT NULL,
    estado VARCHAR(32) NOT NULL DEFAULT 'NUEVO',
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_crm_expediente_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_crm_expediente_asesor
        FOREIGN KEY (id_asesor) REFERENCES ASESOR_ACADEMICO(id_asesor)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE CRM_TRANSICION (
    id_transicion INT AUTO_INCREMENT PRIMARY KEY,
    id_expediente INT NOT NULL,
    estado_anterior VARCHAR(32) NULL,
    estado_nuevo VARCHAR(32) NOT NULL,
    id_usuario_actor INT NULL,
    observacion VARCHAR(500) NULL,
    fecha DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_crm_transicion_expediente
        FOREIGN KEY (id_expediente) REFERENCES CRM_EXPEDIENTE(id_expediente)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_crm_transicion_actor
        FOREIGN KEY (id_usuario_actor) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE HISTORIAL_CHAT (
    id_historial INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    ultima_actualizacion DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_chat_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE RESERVA_HORA_TUTOR (
    id_reserva INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    id_tutor INT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
    -- Fase 5: datos de la cita y de su cobertura (RF-25, RF-26, RF-27)
    id_materia INT NOT NULL,
    inicio DATETIME NOT NULL,
    duracion_minutos INT NOT NULL,
    modalidad_cobro VARCHAR(20) NOT NULL,
    monto DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_reserva_duracion CHECK (duracion_minutos >= 15),
    CONSTRAINT chk_reserva_monto CHECK (monto >= 0),
    CONSTRAINT fk_reserva_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_reserva_tutor
        FOREIGN KEY (id_tutor) REFERENCES TUTOR(id_tutor)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_reserva_materia
        FOREIGN KEY (id_materia) REFERENCES MATERIA(id_materia)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE SESION (
    id_sesion INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    id_tutor INT NOT NULL,
    inicio DATETIME NOT NULL,
    fin DATETIME NOT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'PROGRAMADA',
    -- Fase 5: reserva que origino la sesion y liga (simulada) de la clase en linea
    id_reserva INT NULL UNIQUE,
    enlace VARCHAR(255) NULL,
    CONSTRAINT chk_sesion_horario CHECK (fin > inicio),
    CONSTRAINT fk_sesion_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_sesion_tutor
        FOREIGN KEY (id_tutor) REFERENCES TUTOR(id_tutor)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_sesion_reserva
        FOREIGN KEY (id_reserva) REFERENCES RESERVA_HORA_TUTOR(id_reserva)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Fase 5: informe obligatorio de cierre de sesion (RF-24)
CREATE TABLE REPORTE_CIERRE (
    id_reporte INT AUTO_INCREMENT PRIMARY KEY,
    id_sesion INT NOT NULL UNIQUE,
    id_usuario_autor INT NULL,
    temas_abordados VARCHAR(2000) NOT NULL,
    obstaculos VARCHAR(2000) NOT NULL,
    actividades_sugeridas VARCHAR(2000) NOT NULL,
    grado_comprension VARCHAR(500) NOT NULL,
    requiere_continuidad BOOLEAN NOT NULL,
    fecha_registro DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_reporte_sesion
        FOREIGN KEY (id_sesion) REFERENCES SESION(id_sesion)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_reporte_autor
        FOREIGN KEY (id_usuario_autor) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ========================================================
-- 5. INTEGRACION CON EL AGENTE IA (Fase 6)
-- ========================================================

-- Eventos entrantes ya procesados, para descartar reenvios (idempotencia por eventId)
CREATE TABLE EVENTO_PROCESADO (
    id_evento VARCHAR(36) PRIMARY KEY,
    tipo VARCHAR(60) NOT NULL,
    resultado VARCHAR(20) NOT NULL,
    fecha_recepcion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
