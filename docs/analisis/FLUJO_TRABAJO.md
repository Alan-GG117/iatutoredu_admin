# Flujo de Trabajo — Microservicio Administrativo (`iatutoredu_admin`)

**Servicio:** Backend Administrativo / Transaccional  
**Tecnologías:** Java 21, Spring Boot 4.x, Spring Data JPA, Spring Security, MySQL, Maven  
**Arquitectura base:** Arquitectura Limpia / Hexagonal (Puertos y Adaptadores)  
**Documento base:** `ANALISIS_TECNICO.md` y `docs/database/schema.sql`

---

## 1. Diagrama de Fases de Construcción

```
[Fase 0: Cimientos, Base de Datos y Estructura]
               │
               ▼
[Fase 1: Identidad, Roles y Seguridad Base]
               │
               ▼
[Fase 2: Dominio Académico y Trayectoria]
               │
               ▼
[Fase 3: CRM y Expedientes de Estudiantes]
               │
               ▼
[Fase 4: Finanzas (Membresías, Pagos y Monedero)]
               │
               ▼
[Fase 5: Operación Humana, Agenda y Soporte]
               │
               ▼
[Fase 6: Eventos y Contratos de Integración con Agente IA]
```

---

## 2. Detalle de Fases de Implementación

### Fase 0: Cimientos, Configuración y Estructura Hexagonal

* **Objetivo:** Establecer la base del proyecto, conexión con MySQL y manejo global de errores antes de escribir lógica de negocio.
* **Tareas técnicas:**
  1. **Configuración de base de datos:**  
     * Configurar `application.properties` para conexión a MySQL local/remoto.  
     * Colocar el script DDL de creación en `docs/database/schema.sql` como fuente de verdad.
     * Ajustar `spring.jpa.hibernate.ddl-auto=validate` o `none` para asegurar consistencia con el script.
  2. **Estructura de paquetes modular (Hexagonal):**
     ```text
     com.creactiva.iatutoreduadmin/
     ├── identity/
     ├── academic/
     ├── crm/
     ├── finance/
     ├── operations/
     └── shared/
         ├── exception/
         ├── security/
         └── utils/
     ```
  3. **Manejo transversal de excepciones:**  
     * Implementar `@RestControllerAdvice` retornando `ProblemDetail` (RFC 7807) para errores 400, 404, 409 y 500.

---

### Fase 1: Identidad, Roles y Perfiles

* **Objetivo:** Implementar la base de usuarios de la que dependen todas las relaciones foráneas del sistema.
* **Entidades:** `Rol`, `Usuario`, `Estudiante`, `Tutor`, `AsesorAcademico`.
* **Reglas críticas:**
  * Correo electrónico único y con formato válido.
  * Relación `1:1` con restricción de unicidad (`UNIQUE`) entre `Usuario` y su perfil especializado (`Estudiante`, `Tutor` o `AsesorAcademico`).
  * Almacenamiento seguro de contraseñas mediante BCrypt.
* **Entregables:**
  * Entidades JPA y Repositorios correspondientes.
  * Servicio y DTOs de registro (`UserRegistrationDto`, `UserProfileResponse`).
  * Autenticación basada en JWT para emisión de tokens con claims de roles (`ESTUDIANTE`, `TUTOR`, `ASESOR`, `ADMIN`).
  * Endpoints REST versionados: `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/users/{id}`.

---

### Fase 2: Dominio Académico y Trayectoria

* **Objetivo:** Administrar asignaturas, mallas curriculares, planes personalizados y el progreso del alumno.
* **Entidades:** `Materia`, `PlanAcademico`, `DetallePlan`, `ProgresoAcademico`, `Evaluacion`, `ActividadTarea`.
* **Reglas críticas:**
  * Cada plan académico pertenece a un único estudiante.
  * El progreso debe poder reportarse tanto de forma global como desglosado por materia/tema.
  * Toda actividad completada debe actualizar el avance académico.
* **Entregables:**
  * CRUD de asignaturas y catálogo de materias.
  * Creación y asignación de planes académicos a estudiantes.
  * Casos de uso para registrar resultados de evaluaciones y actualizar el porcentaje de avance.
  * Endpoints: `/api/v1/academic/plans/{studentId}`, `/api/v1/academic/progress/{studentId}`.

---

### Fase 3: CRM y Expedientes de Estudiantes

* **Objetivo:** Gestionar el ciclo documental del alumno, la supervisión del asesor y la detección de abandono.
* **Entidades:** `Documento`, `ExpedienteEstudiante` (o extensión de datos de `Estudiante`).
* **Reglas críticas:**
  * Máquina de estados obligatoria para el expediente:  
    `NUEVO` $\rightarrow$ `EN_REVISION` $\rightarrow$ `APROBADO` $\rightarrow$ `ACTIVO` $\rightarrow$ `INACTIVO`.
  * La aprobación requiere verificación de documentación previa.
  * Detección automática: Si un estudiante suma 7 días consecutivos sin actividad, se debe marcar una alerta para el asesor asignado.
* **Entregables:**
  * Servicio de transición de estados validando permisos de rol.
  * Módulo de carga y verificación de metadatos de documentos.
  * Tarea programada (`@Scheduled`) o servicio de consulta para auditoría de inactividad de 7 días.
  * Endpoints: `PATCH /api/v1/crm/students/{id}/status`, `GET /api/v1/crm/alerts/inactivity`.

---

### Fase 4: Finanzas (Membresías, Pagos y Monedero)

* **Objetivo:** Controlar las suscripciones de los alumnos, la integración de pasarela y el saldo para sesiones.
* **Entidades:** `Membresia`, `Suscripcion`, `Pago`, `Monedero`, `MovimientoMonedero`.
* **Reglas críticas:**
  * Normalización del modelo: uso de nombres de columna claros (corregir `id_mondero`).
  * Todo estudiante tiene un `Monedero` asociado al activarse.
  * El saldo no puede alterarse directamente; toda variación debe quedar registrada en `MovimientoMonedero` con timestamp inalterable.
  * Diferenciar cobro de suscripción (recurrente) de retención/abono de saldo en monedero para cobro por minuto.
* **Entregables:**
  * Servicios de abono, retención y cobro en monedero con validación transaccional (`@Transactional`).
  * Webhook listener preparado para confirmaciones de pago (Stripe).
  * Endpoints: `GET /api/v1/finance/wallet/{studentId}`, `POST /api/v1/finance/wallet/topup`, `POST /api/v1/finance/webhooks/stripe`.

---

### Fase 5: Operación Humana, Agenda y Soporte

* **Objetivo:** Programación de tutorías con docentes, reportes obligatorios de sesión y mesa de ayuda con SLA.
* **Entidades:** `DisponibilidadTutor`, `CitaSesion`, `ReporteCierre`, `TicketSoporte`.
* **Reglas críticas:**
  * Agendar tutoría requiere validar suscripción vigente con beneficio disponible o retener el saldo estimado en el monedero.
  * El reporte de cierre es obligatorio para que el tutor/asesor cierre la sesión: debe contener temas vistos, obstáculos, comprensión y actividades asignadas.
  * Medición de SLA en tickets de soporte: tiempo transcurrido desde apertura hasta cierre; meta documentada menor a 24 horas.
* **Entregables:**
  * Lógica para agendar citas verificando no-traslape de horarios y validación de fondos/membresía.
  * Caso de uso para registrar el `ReporteCierre` con validación estricta de campos (`@NotNull`, `@NotBlank`).
  * Módulo de tickets con cálculo de tiempo de atención.
  * Endpoints: `POST /api/v1/tutoring/bookings`, `POST /api/v1/tutoring/sessions/{id}/closure-report`, `POST /api/v1/support/tickets`.

---

### Fase 6: Eventos y Contratos de Integración (Agente IA)

* **Objetivo:** Comunicar el backend transaccional con el microservicio conversacional Python/FastAPI.
* **Componentes:** Publicadores y consumidores de mensajería (RabbitMQ / Spring AMQP).
* **Eventos a modelar (Java Records):**
  * `SuscripcionActivadaEvent` (id_estudiante, tipo_membresia, fecha_vigencia)
  * `NivelProgresoActualizadoEvent` (id_estudiante, id_materia, nuevo_porcentaje)
  * `TutorHumanoSolicitadoEvent` (id_estudiante, motivo, contexto_conversacion)
  * `RiesgoAbandonoDetectadoEvent` (id_estudiante, dias_inactivo)
* **Entregables:**
  * Configuración de exchanges y colas en Spring Boot.
  * Endpoints internos de lectura rápida bajo `/api/v1/internal/*` protegidos por Service Token o API Key para consultas directas del agente IA (lectura de perfil o estatus de suscripción).

---
---

## Anexo: alineacion del flujo con el esquema MySQL existente

Este anexo complementa las fases anteriores tras revisar `docs/database/schema.sql`. El mismo DDL existe en `src/main/resources/schema.sql` y ambos archivos son identicos en esta revision; mantener una unica fuente de verdad o documentar claramente el proceso para evitar que diverjan.

### Controles previos a ejecutar el DDL

- El script es destructivo: desactiva `FOREIGN_KEY_CHECKS` y elimina todas las tablas antes de recrearlas. Ejecutarlo borra los datos existentes. Tratarlo solo como esquema de arranque en una base desechable; no usarlo como mecanismo de actualizacion ni en un entorno con datos. Antes de persistir datos, acordar migraciones versionadas y respaldos.
- El DDL declara MySQL 8.0+ / MariaDB. Confirmar el motor y version objetivo; validar el esquema contra esa version antes de habilitar `ddl-auto=validate`.
- Usar usuario de base de datos con privilegios minimos para la aplicacion y separar credenciales de administracion/esquema de las credenciales runtime. No almacenar secretos en el repositorio.
- Revisar las acciones `ON DELETE CASCADE`: actualmente pueden borrar perfiles, monederos/movimientos, documentos, chats, tickets, reservas y sesiones vinculadas. Definir politica de baja/retencion antes de usar datos reales; pagos y trazas de sesiones necesitan preservar auditoria.

### Trabajo por fase a partir del modelo actual

**Fase 1 - Identidad y seguridad**

El DDL incluye `ROL`, `USUARIO`, `ESTUDIANTE`, `TUTOR` y `ASESOR_ACADEMICO`; `correo` es unico y `contrasena_hash` existe. El flujo debe verificar BCrypt al persistir y nunca exponer el hash en DTOs. Auth0 esta omitido en el prototipo. La implementacion inicial usa JWT local firmado con `JWT_SECRET`; la recuperacion de contrasena, matriz completa de permisos y procesos de alta de tutor/asesor/administrador siguen fuera de esta fase. El registro publico crea solamente estudiantes y no acepta el rol desde el cliente.

**Fase 2 - Dominio academico**

El DDL cubre `MATERIA`, `PLAN_ACADEMICO`, `DETALLE_PLAN`, `PROGRESO_ACADEMICO`, `EVALUACION` y `ACTIVIDAD_TAREA`, pero no codifica granularidad por tema/materia para todo el progreso. Antes de los casos de uso, acordar la formula y el nivel de detalle; revisar tambien limites de porcentaje 0-100 y unicidad de materia por plan. Evaluaciones no incluyen fecha, materia/tipo ni maximo de puntaje, y planes no tienen estado/fechas/version en este esquema.

**Fase 3 - CRM y expedientes**

El DDL tiene `ESTUDIANTE.estatus`, `DOCUMENTO` y `ASESOR_ACADEMICO`, pero no una entidad de expediente, asignacion del asesor, estado/revision documental ni historial de transiciones. El Plan Maestro amplia los estados a `NUEVO`, `EN_REVISION`, `DOCUMENTACION_PENDIENTE`, `ENTREVISTA`, `APROBADO`, `ACTIVO`, `INACTIVO` y `EGRESADO/FINALIZADO`; esto reemplaza la secuencia reducida descrita arriba. Definir transiciones y auditoria antes de implementar el flujo. La deteccion de siete dias requiere fuente de actividad/ultimo acceso que tampoco aparece en el DDL.

**Fase 4 - Finanzas**

El DDL actual solo modela catalogo `MEMBRESIA`, `PAGO`, `MONEDERO` y `MOVIMIENTO_MONEDERO`. No existe `SUSCRIPCION`, beneficios, vigencia, retenciones/reservas de saldo, estado/id externo del pago, devoluciones ni idempotencia. Auth0 y Stripe se omiten en el primer prototipo: quitar del alcance del prototipo el webhook Stripe descrito en la fase 4. El alcance restante de pagos debe decidirse (excluir, simular o registrar sin transaccion real) antes de desarrollar endpoints.

El saldo no debe actualizarse fuera de una transaccion que registre el movimiento correspondiente. Acordar montos estrictamente positivos, bloqueo/concurrencia, saldo no negativo, reintentos idempotentes y reconciliacion. `tipo_movimiento` solo permite `ABONO`/`CARGO`; no representa retenciones, liberaciones o reembolsos. No persistir numeros de tarjeta ni CVV.

**Fase 5 - Agenda y soporte**

El DDL tiene `RESERVA_HORA_TUTOR`, `SESION` y `SOPORTE`, pero la reserva no tiene fecha/hora ni duracion, la sesion no referencia la reserva y no hay disponibilidad del tutor ni reporte de cierre. `inicio` y `fin` tampoco tienen restriccion de orden/traslape. `SOPORTE` no tiene marcas de tiempo para medir el SLA menor a 24 horas. Completar el modelo y definir reglas antes de implementar los casos de uso y de asumir que las entidades descritas en la fase ya existen.

**Conversaciones y documentos**

`HISTORIAL_CHAT` solo almacena estudiante y ultima actualizacion; no representa conversaciones ni mensajes. `DOCUMENTO` solo conserva nombre y tipo, sin estado de revision, ubicacion segura, fecha ni responsable. Definir almacenamiento, control de acceso, retencion y borrado, especialmente por tratarse de datos de estudiantes potencialmente menores.

### Implementacion de Fase 1

- `POST /api/v1/auth/register` registra un estudiante, guarda la contrasena con BCrypt y devuelve un JWT Bearer.
- `POST /api/v1/auth/login` verifica las credenciales y emite un JWT con identificador y rol.
- `GET /api/v1/users/{id}` requiere JWT y permite consultar el propio perfil; un usuario con rol ADMIN puede consultar perfiles de terceros.
- La aplicacion requiere `JWT_SECRET` (minimo 32 bytes UTF-8), `DB_USERNAME` y `DB_PASSWORD`. `JWT_EXPIRATION_SECONDS` es opcional y por defecto es 1800.
- Al iniciar, se crean si faltan los roles base `ESTUDIANTE`, `TUTOR`, `ASESOR` y `ADMIN`; no se crea automaticamente ningun usuario privilegiado.
- Auth0 no se integra. `spring-boot-starter-oauth2-resource-server` proporciona soporte JWT; BCrypt ya esta disponible mediante Spring Security.
- Los tokens se firman explicitamente con HS256 (ver `docs/Reparaciones/arreglosFase1.md`).

### Implementacion de Fase 2

Decisiones aprobadas para esta fase (11-nov-2026):

- **Sin cambios al esquema.** Se usan las tablas existentes `MATERIA`, `PLAN_ACADEMICO`, `DETALLE_PLAN`, `PROGRESO_ACADEMICO`, `EVALUACION` y `ACTIVIDAD_TAREA`.
- **Calculo del avance:**
  - Global = actividades `COMPLETADA` / actividades totales del estudiante x 100, redondeado a 2 decimales (0 si no hay actividades). Se recalcula y persiste en `PROGRESO_ACADEMICO` cada vez que se asigna o completa una actividad.
  - Por materia = estado de cada materia del plan en `DETALLE_PLAN` (`PENDIENTE`, `EN_CURSO`, `COMPLETADA`), actualizado por el asesor.
- **Un plan academico por estudiante**, validado en la capa de aplicacion (el esquema no lo restringe). Reestructurar el plan conserva el estado de las materias que permanecen y agrega las nuevas como `PENDIENTE`; no se permiten materias repetidas.
- **Evaluaciones** sin ampliar: solo puntaje (0 a 100, dos decimales) y retroalimentacion opcional. Generar el diagnostico, el plan o el quiz (RF-12, RF-13, RF-14 y RF-16) corresponde al agente IA; este servicio solo registra resultados.
- **Estados de actividad:** `PENDIENTE` y `COMPLETADA`. Completar una actividad dos veces devuelve 409.
- **Permisos:**

| Operacion | ESTUDIANTE | ASESOR | ADMIN |
|---|---|---|---|
| Consultar catalogo de materias | Si | Si | Si |
| Crear/editar/eliminar materias | No | No | Si |
| Crear, reestructurar plan y cambiar estado de materia | No | Si | Si |
| Asignar actividades y registrar evaluaciones | No | Si | Si |
| Consultar plan, progreso, actividades y evaluaciones | Solo los propios | Si | Si |
| Completar actividad | Solo las propias | Si | Si |

  TUTOR no tiene acceso a datos academicos de estudiantes en esta fase (pendiente de la matriz de permisos).
- No se puede eliminar una materia asignada a un plan (409).
- El modulo academico no depende de las entidades de `identity`: consulta `ESTUDIANTE` mediante `StudentDirectoryPort` para validar existencia y propiedad.

Endpoints (todos requieren JWT; `studentId` es `ESTUDIANTE.id_estudiante`):

| Metodo | Ruta | Descripcion |
|---|---|---|
| GET | `/api/v1/academic/subjects` y `/{id}` | Catalogo de materias |
| POST / PUT / DELETE | `/api/v1/academic/subjects[/{id}]` | Gestion del catalogo |
| GET / POST / PUT | `/api/v1/academic/plans/{studentId}` | Consultar, crear y reestructurar el plan |
| PATCH | `/api/v1/academic/plans/{studentId}/subjects/{subjectId}` | Cambiar el estado de una materia del plan |
| GET | `/api/v1/academic/progress/{studentId}` | Avance global y por materia |
| GET / POST | `/api/v1/academic/activities/{studentId}` | Listar y asignar actividades |
| PATCH | `/api/v1/academic/activities/{studentId}/{activityId}/complete` | Completar actividad y recalcular el avance |
| GET / POST | `/api/v1/academic/evaluations/{studentId}` | Listar y registrar evaluaciones |

Pruebas: unitarias de dominio y servicios, mas pruebas de integracion HTTP sobre H2 en modo MySQL (`src/test/resources/application.properties`, solo para pruebas). En H2 el esquema se genera desde las entidades, por lo que la compatibilidad con `schema.sql` en MySQL (`ddl-auto=validate`) debe verificarse al arrancar contra la base real.

### Implementacion de Fase 3

Decisiones confirmadas para el primer prototipo:

- El estado CRM del expediente es independiente de `ESTUDIANTE.estatus`; se conserva el estatus existente.
- Se usan los estados `NUEVO`, `EN_REVISION`, `DOCUMENTACION_PENDIENTE`, `ENTREVISTA`, `APROBADO`, `ACTIVO`, `INACTIVO` y `EGRESADO`.
- El expediente mantiene un asesor asignado opcional. ADMIN asigna asesor; el asesor asignado y ADMIN gestionan transiciones y verificaciones. El estudiante consulta su propio expediente y registra/consulta metadatos de documentos.
- Se guardan metadatos (nombre y tipo), estado de revision, revisor, observacion y fechas. Los archivos no se reciben ni almacenan en esta entrega; Amazon S3 queda para entregas posteriores.
- Para pasar a `APROBADO` debe existir al menos un documento y todos los documentos registrados deben estar `VERIFICADO`. No se configuran tipos documentales obligatorios porque la documentacion funcional no los enumera.
- La alerta automatica de inactividad queda excluida completamente. No se registra ultimo acceso ni se reutiliza `HISTORIAL_CHAT.ultima_actualizacion` como sustituto, porque el esquema no contiene una fuente fiable de inicio de sesion.
- Las transiciones iniciales implementadas son: `NUEVO` → `EN_REVISION`; `EN_REVISION` → `DOCUMENTACION_PENDIENTE`, `ENTREVISTA` o `APROBADO`; `DOCUMENTACION_PENDIENTE` → `EN_REVISION`; `ENTREVISTA` → `EN_REVISION` o `APROBADO`; `APROBADO` → `ACTIVO`; `ACTIVO` → `INACTIVO` o `EGRESADO`; `INACTIVO` → `ACTIVO` o `EGRESADO`; `EGRESADO` es terminal.
- El DDL de arranque incluye `CRM_EXPEDIENTE`, `CRM_TRANSICION` y campos de revision en `DOCUMENTO`. Los dos scripts (`docs/database/schema.sql` y `src/main/resources/schema.sql`) se mantienen sincronizados. Como el DDL elimina las tablas antes de crearlas, no debe ejecutarse sobre bases con datos existentes; una base ya inicializada requiere una migracion no destructiva.

Endpoints implementados (JWT obligatorio):

| Metodo | Ruta | Descripcion |
|---|---|---|
| GET | `/api/v1/crm/students/{studentId}` | Consultar/crear expediente inicial; estudiante propietario, asesor asignado o ADMIN |
| PATCH | `/api/v1/crm/students/{studentId}/status` | Cambiar estado con validacion de transicion y auditoria |
| GET | `/api/v1/crm/students/{studentId}/transitions` | Consultar historial de estados |
| PATCH | `/api/v1/crm/students/{studentId}/advisor` | Asignar asesor (ADMIN) |
| GET / POST | `/api/v1/crm/students/{studentId}/documents` | Consultar y registrar metadatos |
| PATCH | `/api/v1/crm/students/{studentId}/documents/{documentId}/verification` | Marcar documento `VERIFICADO` o `RECHAZADO` |

### Implementacion de Fase 4

Decisiones confirmadas para el primer prototipo (12-nov-2026):

- **Sin cambios al esquema.** Se usan `MEMBRESIA`, `PAGO`, `MONEDERO` y `MOVIMIENTO_MONEDERO`.
- **Transacciones simuladas.** No hay pasarela (Stripe queda fuera, igual que su webhook). Las recargas se registran como `PAGO` con `metodo_pago = TARJETA_SIMULADA` y siempre se aprueban. No se reciben ni almacenan datos de tarjeta.
- **Suscripcion = membresia comprada.** No existe tabla `SUSCRIPCION`: la suscripcion vigente es el ultimo `PAGO` del usuario con `id_membresia`, valida desde `PAGO.fecha` hasta `fecha + MEMBRESIA.duracion_dias` (fin exclusivo).
- **La membresia se paga con saldo del monedero.** La compra genera un `CARGO` por el precio y un `PAGO` con `metodo_pago = MONEDERO`; sin saldo suficiente responde 409 y no registra nada.
- **Cambio de suscripcion (RF-08):** comprar otra membresia la reemplaza desde ese momento, sin prorrateo ni reembolso.
- **Cancelacion de pago (RF-07):** excluida de esta fase; `PAGO` no tiene estado y no hay reglas de reembolso.
- **Monedero:** se crea con saldo 0 al primer uso (consulta, recarga o compra). `saldo_actual` solo cambia junto con un `MOVIMIENTO_MONEDERO` (`ABONO`/`CARGO`) en la misma transaccion y con la fila bloqueada (`SELECT ... FOR UPDATE`). Montos mayores que 0, con dos decimales como maximo; el saldo no puede ser negativo ni superar 99,999,999.99 (`DECIMAL(10,2)`).
- **Retencion de saldo:** se implementa como `CARGO` mediante `WalletService.charge`, caso de uso interno sin endpoint propio que la fase 5 usara al reservar. `SubscriptionService.activeSubscription` expone la suscripcion vigente para la misma fase.
- **Catalogo:** ADMIN lo gestiona; no se cargan membresias ni precios iniciales porque el Plan Maestro los deja pendientes. Una membresia ya comprada no se puede eliminar ni cambiar de duracion (409), porque de ella depende la vigencia calculada; su nombre y precio si pueden cambiar.
- **Permisos:**

| Operacion | ESTUDIANTE | ASESOR | ADMIN |
|---|---|---|---|
| Consultar catalogo de membresias | Si | Si | Si |
| Crear/editar/eliminar membresias | No | No | Si |
| Consultar monedero, suscripcion y pagos | Solo los propios | Si | Si |
| Recargar monedero y comprar membresia | Solo los propios | No | No |

Endpoints implementados (JWT obligatorio; `studentId` es `ESTUDIANTE.id_estudiante`):

| Metodo | Ruta | Descripcion |
|---|---|---|
| GET | `/api/v1/finance/memberships` y `/{id}` | Catalogo de membresias |
| POST / PUT / DELETE | `/api/v1/finance/memberships[/{id}]` | Gestion del catalogo (ADMIN) |
| GET | `/api/v1/finance/wallet/{studentId}` | Saldo y movimientos (mas reciente primero) |
| POST | `/api/v1/finance/wallet/topup` | Recarga simulada del monedero del estudiante autenticado (`{"amount": 100.00}`) |
| GET | `/api/v1/finance/subscriptions/{studentId}` | Ultima suscripcion y si esta vigente |
| POST | `/api/v1/finance/subscriptions/{studentId}` | Comprar membresia con saldo (`{"membershipId": 1}`) |
| GET | `/api/v1/finance/payments/{studentId}` | Historial de pagos (recargas y compras) |

### Implementacion de Fase 5

Decisiones confirmadas para el primer prototipo (13-nov-2026):

- **Esquema minimo indispensable.** Se extendieron `RESERVA_HORA_TUTOR` (materia, inicio, duracion, modalidad y monto de cobro, fecha de creacion), `SESION` (`id_reserva`, `enlace`) y `SOPORTE` (descripcion, respuesta y fechas de creacion, asignacion, primera respuesta y cierre), y se creo `REPORTE_CIERRE`. Ambos `schema.sql` se mantienen identicos.
- **Sin disponibilidad declarada del tutor.** No se creo `DISPONIBILIDAD_TUTOR`. El estudiante consulta los horarios ocupados del tutor y puede reservar cualquier horario futuro que no se traslape con otra sesion del tutor ni con una propia.
- **Reglas de la cita:**
  - Duracion minima de 15 minutos (Plan Maestro) y maxima configurable (`TUTORING_MAX_DURATION_MINUTES`, 240 por omision).
  - El inicio debe ser futuro y en minutos exactos.
  - Los horarios son intervalos semiabiertos: terminar justo cuando inicia otra sesion no es traslape.
  - Las filas del tutor y del estudiante se bloquean, en ese orden (`SELECT ... FOR UPDATE`), para serializar reservas concurrentes con el mismo tutor o del mismo estudiante.
- **Cobertura (RF-25/RF-26):**
  - Con suscripcion vigente al momento de reservar, la sesion queda cubierta por la membresia, sin limite de sesiones (los beneficios por plan no estan definidos), y se registra `modalidad_cobro = MEMBRESIA` con monto 0.
  - Sin suscripcion vigente, se retiene del monedero `TUTORING_PRICE_PER_MINUTE x minutos reservados` como `CARGO` (`WalletService.charge`), con `modalidad_cobro = MONEDERO`. Sin saldo suficiente responde 409 y no registra nada.
  - `TUTORING_PRICE_PER_MINUTE` es obligatoria y no tiene valor por omision porque el Plan Maestro la deja pendiente.
- **Liga simulada (RF-27):** `SESSION_LINK_BASE_URL` + UUID, generada al confirmar la reserva. No hay proveedor de videoconferencia.
- **Cancelaciones, ausencias y extensiones excluidas.** La retencion es un `CARGO` definitivo.
- **Informe de cierre (RF-24):**
  - Solo lo registran el tutor de la sesion o ADMIN, una vez iniciada la sesion.
  - Todos los campos son obligatorios: temas, obstaculos, actividades sugeridas, grado de comprension (texto) y si requiere continuidad.
  - Registrarlo marca la sesion `FINALIZADA` y la reserva `COMPLETA`. Hay un solo informe por sesion y no se modifica.
- **Soporte (RF-28/RF-29):**
  - Estados `ABIERTO`, `EN_REVISION` y `CERRADO`; prioridades `BAJA`, `MEDIA` (por omision) y `ALTA`.
  - El estudiante abre el ticket.
  - ADMIN asigna cualquier asesor; un asesor solo puede asignarselo a si mismo.
  - El asesor asignado o ADMIN responde (la primera respuesta fija su hora y pasa el ticket a `EN_REVISION`) y cierra; para cerrar se requiere una respuesta.
  - El SLA se mide de la creacion al cierre (o hasta el momento de la consulta si sigue abierto) y se cumple si es menor a 24 horas.
- **Alta de tutores:** ADMIN registra tutores (usuario con rol `TUTOR` y perfil `TUTOR`) con una contrasena inicial. El alta de asesores sigue fuera de alcance.
- **Permisos:**

| Operacion | ESTUDIANTE | TUTOR | ASESOR | ADMIN |
|---|---|---|---|---|
| Consultar tutores y horarios ocupados | Si | Si | Si | Si |
| Reservar tutoria | Solo para si | No | No | No |
| Consultar sesiones de un estudiante | Solo las propias | No | Si | Si |
| Consultar una sesion y su informe | Las propias | Las que imparte | Si | Si |
| Registrar informe de cierre | No | Solo sus sesiones | No | Si |
| Abrir ticket | Si | No | No | No |
| Consultar tickets | Solo los propios | No | Todos | Todos |
| Asignar ticket | No | No | Solo a si mismo | A cualquier asesor |
| Responder y cerrar ticket | No | No | Solo los asignados | Si |
| Indicadores de SLA | No | No | Si | Si |
| Registrar tutor | No | No | No | Si |

Endpoints implementados (JWT obligatorio; fechas en ISO-8601 sin zona, hora local del servidor):

| Metodo | Ruta | Descripcion |
|---|---|---|
| POST | `/api/v1/users/tutors` | Registrar tutor (ADMIN) |
| GET | `/api/v1/tutoring/tutors` | Tutores disponibles para reservar |
| GET | `/api/v1/tutoring/tutors/{tutorId}/agenda?from=&to=` | Horarios ocupados del tutor (por omision 30 dias; maximo 31) |
| POST | `/api/v1/tutoring/bookings` | Reservar (`{"tutorId":1,"subjectId":2,"startAt":"2026-11-20T16:00","durationMinutes":45}`) |
| GET | `/api/v1/tutoring/students/{studentId}/sessions` | Sesiones de un estudiante |
| GET | `/api/v1/tutoring/tutor/sessions` | Sesiones del tutor autenticado |
| GET | `/api/v1/tutoring/sessions/{sessionId}` | Detalle de sesion con liga, cobertura y monto |
| POST / GET | `/api/v1/tutoring/sessions/{sessionId}/closure-report` | Registrar o consultar el informe de cierre |
| POST | `/api/v1/support/tickets` | Abrir ticket (`{"description":"..."}`) |
| GET | `/api/v1/support/tickets?status=` y `/{ticketId}` | Consultar tickets con tiempo transcurrido y cumplimiento de SLA |
| PATCH | `/api/v1/support/tickets/{ticketId}/assignment` | Asignar asesor y, opcionalmente, prioridad |
| PATCH | `/api/v1/support/tickets/{ticketId}/response` | Registrar respuesta |
| PATCH | `/api/v1/support/tickets/{ticketId}/close` | Cerrar ticket |
| GET | `/api/v1/support/sla?from=&to=` | Indicadores de SLA de tickets creados en el rango (por omision, ultimos 30 dias) |

Variables nuevas: `TUTORING_PRICE_PER_MINUTE` (obligatoria), `TUTORING_MAX_DURATION_MINUTES` (opcional, 240) y `SESSION_LINK_BASE_URL` (opcional).

### Implementacion de Fase 6

Decisiones confirmadas para el primer prototipo (13-nov-2026):

- **Solo puertos y contratos, sin broker.** No se agrego Spring AMQP ni RabbitMQ.
  - Los eventos son records de Java en el modulo `integration`.
  - La salida usa el puerto `IntegrationEventPublisher`, cuyo adaptador actual solo registra el JSON en el log.
  - Un adaptador de RabbitMQ podra sustituirlo sin cambiar los casos de uso.
- **Direccion de los eventos** (documento de diseno, seccion 4):
  - El servicio administrativo publica `SuscripcionActivada`.
  - El agente IA publica `NivelProgresoActualizado`, `TutorHumanoSolicitado` y `RiesgoAbandonoDetectado`.
  - `PreguntaRespondida` queda fuera de esta fase.
- **Entrada de eventos:** mientras no haya broker, el agente los envia a `POST /api/v1/internal/events` en un sobre `{eventId, type, occurredAt, payload}`. El contenido se valida segun el tipo.
- **Garantia de entrega:**
  - `SuscripcionActivada` se publica despues del commit de la compra. Una compra revertida no publica nada. Si la publicacion falla se registra el error y el evento se pierde (no hay outbox).
  - Los eventos entrantes se registran por `eventId` en `EVENTO_PROCESADO`, en la misma transaccion que su efecto. Un reenvio responde `DUPLICADO` sin repetirlo.
  - Un evento que falla (por ejemplo, un estudiante inexistente) no se registra, para que el agente pueda reintentar.
- **Efectos de los eventos entrantes:**
  - `NivelProgresoActualizado`:
    - Guarda el porcentaje en la nueva columna `DETALLE_PLAN.porcentaje_avance` y deriva el estado de la materia (0 `PENDIENTE`, 100 `COMPLETADA`, intermedio `EN_CURSO`).
    - El avance global de la fase 2 (basado en actividades) no cambia.
    - Si el estudiante no tiene plan o la materia no esta en el, el resultado es `IGNORADO`.
    - El plan academico ahora devuelve `progressPercent` por materia.
  - `TutorHumanoSolicitado` (RF-28): abre un ticket de soporte de prioridad `MEDIA`, sin asignar. La descripcion lleva el motivo y el contexto de la conversacion, recortado para caber en 2000 caracteres.
  - `RiesgoAbandonoDetectado`: abre un ticket de prioridad `ALTA`, asignado al asesor del expediente CRM si lo tiene; si no, queda sin asignar.
- **Endpoints internos** (`/api/v1/internal/**`):
  - Tienen una cadena de seguridad propia: solo aceptan la API key de servicio en la cabecera `X-API-Key` (variable `INTERNAL_API_KEY`, de al menos 32 bytes, comparada en tiempo constante).
  - Un JWT de usuario no da acceso a estos endpoints, y la API key no da acceso al resto de la API.
  - El perfil no expone el correo (minimizacion de datos).

Contrato de eventos (contenido en snake_case):

| Evento | Direccion | `payload` |
|---|---|---|
| `SuscripcionActivada` | Administrativo → Agente | `{"id_estudiante": 7, "tipo_membresia": "Oro", "fecha_vigencia": "2027-05-12T10:00:00"}` |
| `NivelProgresoActualizado` | Agente → Administrativo | `{"id_estudiante": 7, "id_materia": 3, "nuevo_porcentaje": 45.5}` (0 a 100, dos decimales) |
| `TutorHumanoSolicitado` | Agente → Administrativo | `{"id_estudiante": 7, "motivo": "...", "contexto_conversacion": "..."}` (contexto opcional) |
| `RiesgoAbandonoDetectado` | Agente → Administrativo | `{"id_estudiante": 7, "dias_inactivo": 7}` (mayor que 0) |

Ejemplo de sobre: `{"eventId": "6f1c...-uuid", "type": "NivelProgresoActualizado", "occurredAt": "2026-11-13T10:00:00", "payload": {...}}`.

Endpoints implementados (API key de servicio obligatoria):

| Metodo | Ruta | Descripcion |
|---|---|---|
| POST | `/api/v1/internal/events` | Recibir un evento del agente. Responde 200 con `{eventId, type, outcome}`, donde `outcome` es `PROCESADO`, `IGNORADO` o `DUPLICADO`. Responde 400 si el tipo o el contenido son invalidos y 404 si el estudiante no existe. |
| GET | `/api/v1/internal/students/{studentId}/profile` | Nombre, programa academico y estatus del estudiante |
| GET | `/api/v1/internal/students/{studentId}/subscription` | Si tiene suscripcion vigente, con membresia y fechas |

Variable nueva: `INTERNAL_API_KEY` (obligatoria).

### Ajuste del orden de construccion

1. Revisar/aprobar el modelo y sus discrepancias con los requerimientos antes de mapear entidades JPA.
2. Separar DDL inicial de migraciones no destructivas y verificar su aplicacion en una base vacia.
3. Implementar identidad y perfiles despues de decidir autenticacion y matriz de roles.
4. No iniciar finanzas ni agenda hasta acordar sus reglas y completar las entidades que faltan.
5. Mantener las verificaciones de consistencia en persistencia y en casos de uso; las restricciones de base de datos son una segunda barrera, no sustituyen autorizacion ni validacion de negocio.

