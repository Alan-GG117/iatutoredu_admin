# Fase 0 — Acondicionamiento de plataforma (JDK 21, MySQL 8.0, Flyway)

**Fecha:** 2026-11-28
**Alcance:** solo Fase 0 de `docs/FLUJO_AGENTES_AUTH0_STRIPE.md`. No se tocó seguridad (JWT local, `X-API-Key`), Auth0, Stripe ni código de módulos.
**Estado:** compilación y pruebas en verde con JDK 21. **Pendiente:** arranque real contra MySQL 8.0 (ver §4).

## 1. Archivos creados y modificados

### Creados
| Archivo | Contenido |
|---|---|
| `docker-compose.yml` | Servicio `mysql` (`mysql:8.0`), BD `iatutoredu`, puerto `${DB_PORT:-3306}:3306`, volumen `mysql_data`, healthcheck `mysqladmin ping`, UTC (`TZ` + `--default-time-zone=+00:00`), `utf8mb4` / `utf8mb4_unicode_ci`. Las contraseñas vienen de `.env` (obligatorias, sin valor por defecto). |
| `.env.example` | Variables agrupadas: base de datos (`DB_URL`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_PORT`, `MYSQL_ROOT_PASSWORD`), servidor, JWT actual, integración interna (`INTERNAL_API_KEY`), negocio (tutorías), y para fases futuras Auth0 y Stripe (vacías, todavía no se usan). |
| `src/main/resources/db/migration/V1__init_schema.sql` | Esquema inicial (24 tablas) derivado de `docs/database/schema.sql`. |
| `docs/reportes_integraciones/fase0.md` | Este reporte. |

### Modificados
| Archivo | Cambio |
|---|---|
| `pom.xml` | Se agregan `spring-boot-starter-flyway`, `flyway-core` y `flyway-mysql` (versiones del BOM de Spring Boot 4.1.2). `java.version=21` ya estaba fijado. `mysql-connector-j` ya estaba (runtime) y H2 ya estaba en scope `test`. |
| `src/main/resources/application.properties` | `spring.config.import=optional:file:.env[.properties]`; URL por defecto `jdbc:mysql://localhost:3306/iatutoredu`, usuario por defecto `iatutoredu`; **se quita la contraseña por defecto que estaba en el código** (`DB_PASSWORD` ahora es obligatoria); `spring.flyway.enabled=true`, `spring.flyway.locations=classpath:db/migration`; se mantienen `ddl-auto=validate` y `spring.sql.init.mode=never`; se agrega `PhysicalNamingStrategyStandardImpl` (ver §2.1). |
| `src/test/resources/application.properties` | `spring.flyway.enabled=false` (las pruebas siguen en H2 con `create-drop` a partir de las entidades) y la misma estrategia de nombres que producción. |
| `.gitignore` | Se ignora `.env` (y se excluye `.env.example` de esa regla). |

### Sin cambios a propósito
- `src/main/resources/schema.sql` (copia antigua del DDL; ya no se ejecuta). No se borró porque eso requiere tu autorización. Recomiendo retirarla, porque ahora la fuente que se ejecuta es Flyway.
- `docs/database/schema.sql` (DDL oficial; V1 se generó a partir de él).
- Seguridad: `SecurityConfig`, `X-API-Key` y JWT local no se modificaron.
- La línea `TUTORING_PRICE_PER_MINUTE=15.0` al final de `application.properties` ya era un cambio tuyo sin commit, así que la dejé igual. Ver §5.

## 2. Tablas creadas en `V1__init_schema.sql`

Todas usan `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci` y PK `INT AUTO_INCREMENT`, salvo `EVENTO_PROCESADO`. Se quitaron `CREATE DATABASE`, `USE`, `SET FOREIGN_KEY_CHECKS` y todos los `DROP TABLE`.

| Módulo | Tabla | Columnas / restricciones clave |
|---|---|---|
| Identidad | `ROL` | `nombre` VARCHAR(50), `permisos` TEXT |
| | `USUARIO` | FK `id_rol`→ROL; `correo` VARCHAR(150) UNIQUE; `contrasena_hash` VARCHAR(255) NOT NULL; `fecha_registro` |
| | `ESTUDIANTE` | `id_usuario` UNIQUE FK→USUARIO; `programa_academico`, `estatus` (def. `ACTIVO`) |
| | `TUTOR` | `id_usuario` UNIQUE FK; `especialidad` |
| | `ASESOR_ACADEMICO` | `id_usuario` UNIQUE FK; `region_asignada` |
| Finanzas | `MEMBRESIA` | `precio` DECIMAL(10,2), `duracion_dias` |
| | `PAGO` | FK usuario (RESTRICT), FK membresía (SET NULL); `monto` DECIMAL(10,2); `metodo_pago` VARCHAR(50) |
| | `MONEDERO` | `id_estudiante` UNIQUE FK; `saldo_actual` DECIMAL(10,2) def. 0 |
| | `MOVIMIENTO_MONEDERO` | FK monedero; `tipo_movimiento` ENUM('ABONO','CARGO'); `monto` |
| Académico | `MATERIA` | `nombre`, `nivel_educativo` |
| | `PLAN_ACADEMICO` | FK estudiante; `objetivo` TEXT |
| | `DETALLE_PLAN` | FK plan / materia; `estado`; `porcentaje_avance` DECIMAL(5,2) con `CHECK 0..100` |
| | `PROGRESO_ACADEMICO` | FK estudiante; `porcentaje_avance` DECIMAL(5,2) |
| | `EVALUACION` | FK estudiante; `puntaje` DECIMAL(5,2); `retroalimentacion` TEXT |
| | `ACTIVIDAD_TAREA` | FK estudiante; `tipo`, `estado` |
| Operaciones / CRM | `SOPORTE` | FK estudiante / asesor (SET NULL); estado, prioridad, descripción/respuesta VARCHAR(2000), marcas de tiempo del SLA |
| | `DOCUMENTO` | FK estudiante / usuario revisor; `estado_revision`, observación, fechas |
| | `CRM_EXPEDIENTE` | `id_estudiante` UNIQUE FK; FK asesor; `estado` VARCHAR(32); `fecha_actualizacion ON UPDATE CURRENT_TIMESTAMP` |
| | `CRM_TRANSICION` | FK expediente / usuario actor; estado anterior/nuevo, observación |
| | `HISTORIAL_CHAT` | FK estudiante; `ultima_actualizacion` (sin entidad JPA, igual que en el DDL oficial) |
| | `RESERVA_HORA_TUTOR` | FK estudiante / tutor / materia; `inicio`, `duracion_minutos` `CHECK >= 15`, `modalidad_cobro`, `monto` `CHECK >= 0` |
| | `SESION` | FK estudiante / tutor; `id_reserva` UNIQUE FK (SET NULL); `CHECK fin > inicio`; `enlace` |
| | `REPORTE_CIERRE` | `id_sesion` UNIQUE FK; FK autor; textos del informe; `requiere_continuidad` BOOLEAN |
| Integración | `EVENTO_PROCESADO` | PK `id_evento` VARCHAR(36); `tipo`, `resultado`, `fecha_recepcion` |

### 2.1 Desajuste encontrado y corregido: nombres de tabla en mayúsculas
La estrategia de nombres por defecto de Spring Boot pasa a minúsculas los nombres de `@Table`: Hibernate buscaba `actividad_tarea`, mientras que el DDL oficial (y V1) crea `ACTIVIDAD_TAREA`. En MySQL sobre Linux (contenedor `mysql:8.0` y Amazon RDS, con `lower_case_table_names=0`) los nombres de tabla distinguen mayúsculas, así que `validate` y todas las consultas habrían fallado. En el MySQL de Windows no se nota porque ahí no las distingue.

Corrección: `spring.jpa.hibernate.naming.physical-strategy=PhysicalNamingStrategyStandardImpl`. Todas las entidades declaran nombres explícitos en `@Table`, `@Column` y `@JoinColumn` (verificado), así que los nombres de columna no cambian. Se respeta el DDL oficial como fuente de verdad y no se tocó código de los módulos.

## 3. Resultados de compilación y pruebas

- **JDK:** Oracle JDK 21.0.12.1 (`JAVA_HOME`), Maven 3.10.0 vía `mvnw`. Nota: el `java` por defecto del PATH en esta máquina es JDK 26; la compilación se hizo explícitamente con JDK 21.
- **`mvnw clean test`:** `BUILD SUCCESS`, **110 pruebas, 0 fallos, 0 errores, 0 omitidas**.
- **Verificación preliminar de V1 (temporal, no versionada):** una prueba `@SpringBootTest` desechable sobre H2 en modo MySQL con `spring.flyway.enabled=true` y `ddl-auto=validate`. Resultado: `Successfully applied 1 migration … now at version v1` y el contexto arrancó, es decir, `validate` pasó contra las 23 entidades. La prueba se borró después. **No sustituye la validación en MySQL real**: H2 no reproduce igual el tipo `ENUM`, las reglas de mayúsculas ni los `CHECK` de MySQL.

## 4. Arranque contra MySQL 8.0 — PENDIENTE

- **Docker no está disponible** en este entorno (no hay `docker` en Windows ni en la distro WSL Ubuntu-24.04), así que no se pudo ejecutar `docker compose up -d`.
- Hay un servicio local **MySQL80 (8.0.46)** escuchando en 3306, pero el agente no tuvo permiso para conectarse a él. No se ejecutó ningún comando contra esa instancia.
- Por eso **no está acreditado** el criterio del DoD "arranca con `ddl-auto=validate` contra MySQL 8.0".

Pasos para cerrarlo (con Docker):
```bash
cp .env.example .env        # completar DB_PASSWORD, MYSQL_ROOT_PASSWORD, JWT_SECRET, INTERNAL_API_KEY, TUTORING_PRICE_PER_MINUTE
docker compose up -d        # esperar a que el estado sea "healthy": docker compose ps
./mvnw spring-boot:run      # con JDK 21
```
Resultado esperado en el log: `Migrating schema `iatutoredu` to version "1 - init schema"` y después `Started IatutoreduadminApplication`.

Si el MySQL80 local ocupa el puerto 3306, hay dos opciones: detenerlo, o usar `DB_PORT=3307` y `DB_URL=jdbc:mysql://localhost:3307/iatutoredu`. También se puede validar contra el MySQL80 local creando una base vacía `iatutoredu` y su usuario (Flyway necesita la base vacía para aplicar V1). Ese caso no comprueba el comportamiento de Linux con mayúsculas, porque en Windows los nombres no las distinguen.

## 5. Observaciones para la auditoría

1. **Línea residual** `TUTORING_PRICE_PER_MINUTE=15.0` en `application.properties` (cambio local tuyo sin commit): conviene moverla a `.env` y quitarla del archivo versionado. Ojo: si `.env` define `TUTORING_PRICE_PER_MINUTE=` vacío, ese valor tiene prioridad y la aplicación no arrancará.
2. **Contraseña por defecto eliminada:** antes existía `${DB_PASSWORD:<valor>}` en el código. Ahora `DB_PASSWORD` es obligatoria (por variable de entorno o `.env`). Si ese valor era una contraseña real de tu MySQL local, sigue en el historial de git; conviene cambiarla.
3. **Base de datos por defecto renombrada** de `iatutoredu_db` a `iatutoredu`, como pediste. Flyway espera una base vacía; no se configuró `baseline-on-migrate`, para que nunca se aplique sobre un esquema creado a mano.
4. `src/main/resources/schema.sql` queda como copia obsoleta (no se ejecuta). Pendiente de tu autorización para retirarla, y de actualizar `README.md` (§ instalación con `mysql < schema.sql`), lo cual corresponde a la Fase 3 del plan.
5. Las entidades CRM (`DOCUMENTO`, `CRM_EXPEDIENTE`, `CRM_TRANSICION`) usan `@Enumerated(STRING)` sin `@JdbcTypeCode(VARCHAR)` sobre columnas `VARCHAR`. Pasó la validación en H2, pero es el punto con más riesgo de discrepancia de tipo en MySQL real. Revisarlo primero si `validate` falla al arrancar.
