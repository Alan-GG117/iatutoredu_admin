-- ========================================================
-- Script DDL de Base de Datos
-- Generado a partir de diagrama Mermaid
-- Motor: MySQL 8.0+ / MariaDB
-- ========================================================

CREATE DATABASE IF NOT EXISTS iatutoredu_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE iatutoredu_db;

-- Desactivar temporalmente revisión de llaves foráneas para evitar conflictos
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS RESERVA_HORA_TUTOR;
DROP TABLE IF EXISTS SESION;
DROP TABLE IF EXISTS HISTORIAL_CHAT;
DROP TABLE IF EXISTS DOCUMENTO;
DROP TABLE IF EXISTS SOPORTE;
DROP TABLE IF EXISTS ACTIVIDAD_TAREA;
DROP TABLE IF EXISTS EVALUACION;
DROP TABLE IF EXISTS PROGRESO_ACADEMICO;
DROP TABLE IF EXISTS DETALLE_PLAN;
DROP TABLE IF EXISTS PLAN_ACADEMICO;
DROP TABLE IF EXISTS MATERIA;
DROP TABLE IF EXISTS MOVIMIENTO_MONEDERO;
DROP TABLE IF EXISTS MONEDERO;
DROP TABLE IF EXISTS PAGO;
DROP TABLE IF EXISTS MEMBRESIA;
DROP TABLE IF EXISTS ASESOR_ACADEMICO;
DROP TABLE IF EXISTS TUTOR;
DROP TABLE IF EXISTS ESTUDIANTE;
DROP TABLE IF EXISTS USUARIO;
DROP TABLE IF EXISTS ROL;

SET FOREIGN_KEY_CHECKS = 1;

-- ========================================================
-- 1. MÓDULO DE USUARIOS Y ROLES
-- ========================================================

CREATE TABLE ROL (
    id_rol INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(50) NOT NULL,
    permisos TEXT NULL
) ENGINE = InnoDB;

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
) ENGINE = InnoDB;

-- Subtipos con relación 1:1 o 1:0..1 (UNIQUE en id_usuario)
CREATE TABLE ESTUDIANTE (
    id_estudiante INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL UNIQUE,
    programa_academico VARCHAR(100) NOT NULL,
    estatus VARCHAR(30) NOT NULL DEFAULT 'ACTIVO',
    CONSTRAINT fk_estudiante_usuario
        FOREIGN KEY (id_usuario) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE TUTOR (
    id_tutor INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL UNIQUE,
    especialidad VARCHAR(100) NOT NULL,
    CONSTRAINT fk_tutor_usuario
        FOREIGN KEY (id_usuario) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE ASESOR_ACADEMICO (
    id_asesor INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL UNIQUE,
    region_asignada VARCHAR(100) NOT NULL,
    CONSTRAINT fk_asesor_usuario
        FOREIGN KEY (id_usuario) REFERENCES USUARIO(id_usuario)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

-- ========================================================
-- 2. MÓDULO FINANCIERO Y MEMBRESÍAS
-- ========================================================

CREATE TABLE MEMBRESIA (
    id_membresia INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    precio DECIMAL(10, 2) NOT NULL,
    duracion_dias INT NOT NULL
) ENGINE = InnoDB;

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
) ENGINE = InnoDB;

-- Un monedero por estudiante (1:1)
CREATE TABLE MONEDERO (
    id_monedero INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL UNIQUE,
    saldo_actual DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    CONSTRAINT fk_monedero_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE MOVIMIENTO_MONEDERO (
    id_movimiento INT AUTO_INCREMENT PRIMARY KEY,
    id_monedero INT NOT NULL,
    tipo_movimiento ENUM('ABONO', 'CARGO') NOT NULL,
    monto DECIMAL(10, 2) NOT NULL,
    fecha DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_movimiento_monedero
        FOREIGN KEY (id_monedero) REFERENCES MONEDERO(id_monedero)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

-- ========================================================
-- 3. MÓDULO ACADÉMICO Y PROGRESO
-- ========================================================

CREATE TABLE MATERIA (
    id_materia INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL,
    nivel_educativo VARCHAR(60) NOT NULL
) ENGINE = InnoDB;

CREATE TABLE PLAN_ACADEMICO (
    id_plan INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    objetivo TEXT NOT NULL,
    CONSTRAINT fk_plan_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE DETALLE_PLAN (
    id_detalle INT AUTO_INCREMENT PRIMARY KEY,
    id_plan INT NOT NULL,
    id_materia INT NOT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
    CONSTRAINT fk_detalle_plan
        FOREIGN KEY (id_plan) REFERENCES PLAN_ACADEMICO(id_plan)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_detalle_materia
        FOREIGN KEY (id_materia) REFERENCES MATERIA(id_materia)
        ON UPDATE CASCADE ON DELETE RESTRICT
) ENGINE = InnoDB;

CREATE TABLE PROGRESO_ACADEMICO (
    id_progreso INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    porcentaje_avance DECIMAL(5, 2) NOT NULL DEFAULT 0.00,
    CONSTRAINT fk_progreso_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE EVALUACION (
    id_evaluacion INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    puntaje DECIMAL(5, 2) NOT NULL,
    retroalimentacion TEXT NULL,
    CONSTRAINT fk_evaluacion_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE ACTIVIDAD_TAREA (
    id_actividad INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    tipo VARCHAR(50) NOT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
    CONSTRAINT fk_actividad_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

-- ========================================================
-- 4. MÓDULO OPERATIVO, INTERACCIÓN CHAT Y SOPORTE
-- ========================================================

CREATE TABLE SOPORTE (
    id_soporte INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    id_asesor INT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'ABIERTO',
    prioridad VARCHAR(20) NOT NULL DEFAULT 'MEDIA',
    CONSTRAINT fk_soporte_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_soporte_asesor
        FOREIGN KEY (id_asesor) REFERENCES ASESOR_ACADEMICO(id_asesor)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE = InnoDB;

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
) ENGINE = InnoDB;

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
) ENGINE = InnoDB;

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
) ENGINE = InnoDB;

CREATE TABLE HISTORIAL_CHAT (
    id_historial INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    ultima_actualizacion DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_chat_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE RESERVA_HORA_TUTOR (
    id_reserva INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    id_tutor INT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
    CONSTRAINT fk_reserva_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_reserva_tutor
        FOREIGN KEY (id_tutor) REFERENCES TUTOR(id_tutor)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE SESION (
    id_sesion INT AUTO_INCREMENT PRIMARY KEY,
    id_estudiante INT NOT NULL,
    id_tutor INT NOT NULL,
    inicio DATETIME NOT NULL,
    fin DATETIME NOT NULL,
    estado VARCHAR(30) NOT NULL DEFAULT 'PROGRAMADA',
    CONSTRAINT fk_sesion_estudiante
        FOREIGN KEY (id_estudiante) REFERENCES ESTUDIANTE(id_estudiante)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_sesion_tutor
        FOREIGN KEY (id_tutor) REFERENCES TUTOR(id_tutor)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;
