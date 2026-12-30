# iaTutorEDU — Microservicio administrativo

Backend administrativo y transaccional de **iaTutorEDU / Tutor-IA**, una plataforma de tutoría con inteligencia artificial para estudiantes de bachillerato en México.

Este servicio gestiona todo lo que no es conversación con el agente IA:
- usuarios y roles;
- trayectoria académica;
- expedientes CRM;
- membresías, pagos y monedero;
- agenda de tutorías humanas y soporte;
- contratos de integración con el agente IA.

> **Estado:** prototipo operativo.
> - Fases funcionales 0 a 6 implementadas.
> - Integraciones externas: esquema versionado con Flyway, autenticación delegada en Auth0, cobros reales con Stripe Checkout en modo Test y consultas financieras del estudiante autenticado (`/api/v1/finance/me/*`). Ver `docs/reportes_integraciones/`.
> - La suite de pruebas (163 pruebas) pasa en verde con JDK 21 sobre H2.
> - Falta acreditar el arranque y las migraciones V1→V4 contra MySQL 8.0 real.

## Tecnologías

| Componente | Versión / detalle |
|---|---|
| Java | JDK 21 |
| Spring Boot | 4.1.2 (Web MVC, Data JPA, Security, OAuth2 Resource Server, Validation) |
| Base de datos | MySQL 8.0.16+ (por las restricciones `CHECK`), compatible con Amazon RDS |
| Migraciones | Flyway (`src/main/resources/db/migration`) |
| Autenticación | Auth0: JWT RS256 validados como OAuth2 Resource Server, y Management API para dar de alta al personal |
| Pagos | Stripe Checkout + webhooks firmados (`com.stripe:stripe-java`) |
| Build | Maven Wrapper (`mvnw`) |
| Pruebas | JUnit 5, Mockito, MockMvc, H2 en modo MySQL |

## Arquitectura

Es un monolito modular con arquitectura **hexagonal (puertos y adaptadores)**. Cada módulo tiene esta estructura:

```text
<modulo>/
├── domain/                 # records y reglas de negocio, sin dependencias de frameworks
├── application/            # casos de uso (@Service)
│   └── port/out/           # interfaces que el módulo necesita del exterior
└── adapter/
    ├── in/web/             # controladores REST, DTOs de entrada y salida
    └── out/                # persistencia JPA, Auth0, Stripe y adaptadores hacia otros módulos
```

Los módulos se comunican **solo mediante puertos de salida**. Los SDK y APIs de terceros viven exclusivamente en `adapter/out`: Auth0 en `identity/adapter/out/auth0` y Stripe en `finance/adapter/out/stripe`.

| Módulo | Responsabilidad |
|---|---|
| `identity` | Sincronización de usuarios de Auth0, perfiles y alta de tutores y asesores por ADMIN |
| `academic` | Materias, plan académico, progreso, actividades y evaluaciones |
| `crm` | Expediente del estudiante, estatus, transiciones, asesor asignado y documentos |
| `finance` | Membresías, suscripciones, pagos, monedero y cobros con Stripe |
| `operations` | Agenda de tutorías, sesiones, reportes de cierre, tickets de soporte y SLA |
| `integration` | Eventos con el agente IA y endpoints internos de servicio |
| `shared` | Seguridad (Auth0), manejo global de errores (`ProblemDetail`, RFC 7807) y utilidades |

## Requisitos

- **JDK 21.** Si tienes varias versiones, apunta `JAVA_HOME` a la 21 antes de usar `mvnw` (comprueba con `./mvnw -v`):

  ```bash
  export JAVA_HOME="/c/Program Files/Java/jdk-21"            # Git Bash (ajusta la ruta)
  $env:JAVA_HOME = "C:\Program Files\Java\jdk-21"           # PowerShell
  ```
- **MySQL 8.0.16+**: con Docker Compose (incluido) o una instancia local o RDS.
- Un tenant de **Auth0** y una cuenta de **Stripe** en modo Test (ver más abajo).
- [Stripe CLI](https://docs.stripe.com/stripe-cli), para probar los webhooks en local.
- No hace falta instalar Maven: se usa el wrapper incluido.

## Puesta en marcha local

### 1. Variables de entorno (`.env`)

```bash
cp .env.example .env      # PowerShell: Copy-Item .env.example .env
```

Completa `.env`, que git ignora:
- La aplicación lo lee de forma opcional (`spring.config.import`), y Docker Compose también lo usa.
- Las variables reales del sistema operativo tienen prioridad.
- Una variable presente pero **vacía** reemplaza el valor por defecto: borra la línea si no la usas.

| Bloque | Variables | Obligatoria |
|---|---|---|
| Base de datos | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (sin valor por defecto), `DB_NAME`, `DB_PORT`, `MYSQL_ROOT_PASSWORD` (solo Docker) | `DB_PASSWORD` sí |
| Servidor | `SERVER_PORT` (8080) | No |
| Integración interna | `INTERNAL_API_KEY` (≥ 32 bytes) | **Sí**: sin ella no arranca |
| Negocio | `TUTORING_PRICE_PER_MINUTE` (decimal > 0), `TUTORING_MAX_DURATION_MINUTES`, `SESSION_LINK_BASE_URL` | `TUTORING_PRICE_PER_MINUTE` sí |
| Auth0 Resource Server | `AUTH0_ISSUER_URI` (con `/` final), `AUTH0_AUDIENCE`, `AUTH0_CLAIMS_NAMESPACE`, `CORS_ALLOWED_ORIGINS` | Tienen valores por defecto del tenant de desarrollo |
| Auth0 Management API | `AUTH0_MGMT_DOMAIN`, `AUTH0_MGMT_CLIENT_ID`, `AUTH0_MGMT_CLIENT_SECRET`, `AUTH0_MGMT_CONNECTION`, `AUTH0_PASSWORD_TICKET_TTL_SECONDS` | Sin credenciales, solo el alta de personal responde 503 |
| Stripe | `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `STRIPE_SUCCESS_URL`, `STRIPE_CANCEL_URL` | Sin ellas, solo el checkout o el webhook responde 503 |

Nunca subas valores reales al repositorio.

### 2. MySQL 8.0

**Con Docker Compose:**

```bash
docker compose up -d      # mysql:8.0, UTC, utf8mb4; usa DB_NAME, DB_USERNAME, DB_PASSWORD y MYSQL_ROOT_PASSWORD de .env
```

**Con una instancia propia:** crea una base vacía en `utf8mb4` y un usuario con permisos sobre ella, y ajusta `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`.

```sql
CREATE DATABASE iatutoredu CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

### 3. Migraciones (automáticas)

No hay que ejecutar ningún script a mano: al arrancar, **Flyway** aplica en orden las migraciones de `src/main/resources/db/migration`, y después Hibernate valida el esquema (`spring.jpa.hibernate.ddl-auto=validate`).

| Migración | Contenido |
|---|---|
| `V1__init_schema.sql` | Esquema inicial (tablas en MAYÚSCULAS, sin instrucciones destructivas) |
| `V2__auth0_identity.sql` | `USUARIO.auth0_sub` (único), contraseña local opcional, roles base |
| `V3__stripe_payments.sql` | `PAGO` (`moneda`, `estado` con `CHECK`, `stripe_session_id`, `stripe_payment_intent_id`), `MOVIMIENTO_MONEDERO.id_pago` y `EVENTO_PROCESADO.id_evento` ampliado a `VARCHAR(255)` |
| `V4__admin_user_status.sql` | `USUARIO.activo` (`FALSE` = cuenta bloqueada en Auth0) |

Para cambiar el esquema, crea una nueva migración `V5__...sql`; nunca edites una ya aplicada. `docs/database/schema.sql` es solo el DDL de referencia del diseño original y no se ejecuta.

### 4. Auth0

Configuración en el panel de Auth0, una sola vez por tenant:

1. **API:**
   - Registra el backend como API. Su *Identifier* es `AUTH0_AUDIENCE`.
   - Algoritmo de firma: RS256.
2. **Roles:** crea `ESTUDIANTE`, `TUTOR`, `ASESOR_ACADEMICO` y `ADMIN`.
3. **Action Post-Login:**
   - Debe inyectar los roles en el access token bajo `<AUTH0_CLAIMS_NAMESPACE>roles` (por defecto `https://api.iatutoredu.com/roles`).
   - Si el usuario no tiene roles, asigna `['ESTUDIANTE']`.
4. **ADMIN:**
   - Pre-créalo en Auth0 y asígnale el rol `ADMIN`. Solo hace falta para el primero: los demás se crean con `POST /api/v1/admin/users`.
   - Su primera llamada a `POST /api/v1/users/me/sync` lo vincula en MySQL.
5. **App Machine-to-Machine:**
   - Debe estar autorizada para la Management API con los scopes `create:users`, `read:users`, `update:users`, `read:roles`, `create:role_members`, `delete:role_members` y `create:user_tickets`.
   - Sus credenciales van en `AUTH0_MGMT_CLIENT_ID` y `AUTH0_MGMT_CLIENT_SECRET`.

Flujo de usuarios:
- **Estudiantes:** se registran con Universal Login. Luego el frontend llama a `POST /api/v1/users/me/sync`, que es idempotente: crea `USUARIO` + `ESTUDIANTE` e indica si es un registro nuevo.
- **Respuesta de `/users/me/sync`** (para cualquier rol): `{isNewStudent, userId, name, email, role, studentId, tutorId, advisorId}`. Los perfiles que el usuario no tiene llegan en `null`. Si un ADMIN le cambió el rol, conserva los ids de sus perfiles anteriores: decide siempre por `role`. El frontend usa estos ids en las rutas `/{studentId}` y `/{tutorId}`.
- **Tutores y asesores:** los da de alta un ADMIN con `POST /api/v1/users/tutors` y `/advisors`. El backend los crea en Auth0, les asigna el rol y genera el enlace para que definan su contraseña.
- **Gestión de usuarios (ADMIN)** en `/api/v1/admin/users`: listado, detalle, alta (también de `ADMIN`), edición, bloqueo, cambio de rol y restablecimiento de contraseña. Contratos en `docs/reportes_integraciones/gestion_usuarios_admin.md`.

### 5. Stripe

1. Activa el **modo Test** y copia la llave secreta (`sk_test_...`) a `STRIPE_SECRET_KEY`.
2. Define `STRIPE_SUCCESS_URL` y `STRIPE_CANCEL_URL`. La primera debe incluir `{CHECKOUT_SESSION_ID}`; por ejemplo, `http://localhost:4200/pagos/exito?session_id={CHECKOUT_SESSION_ID}`.
3. Para recibir webhooks en local con Stripe CLI, usa la misma llave de prueba (así no hace falta `stripe login`):

   ```bash
   stripe listen --api-key sk_test_... --forward-to localhost:8080/api/v1/webhooks/stripe
   ```

   `stripe listen` imprime un secreto `whsec_...`: cópialo a `STRIPE_WEBHOOK_SECRET` y reinicia la aplicación. El secreto es propio de tu equipo y de tu CLI; no lo subas al repositorio.
   Si prefieres no pasar la llave por la línea de comandos, usa `stripe login` y omite `--api-key`.
4. Prueba de punta a punta:
   1. Con el token de un estudiante, llama a `POST /api/v1/payments/checkout/wallet` con `{"amount": 250.00}`.
   2. Abre el `checkoutUrl` devuelto y paga con la tarjeta de prueba `4242 4242 4242 4242` (cualquier fecha futura y cualquier CVC).
   3. Stripe CLI reenvía `checkout.session.completed`. El `PAGO` pasa a `COMPLETADO` y el monedero recibe el abono.
   4. `GET /api/v1/finance/me/wallet` muestra el nuevo saldo y el `ABONO` con su `paymentId`.
   5. Reenviar el mismo evento (`stripe events resend evt_... --api-key sk_test_...`) responde `DUPLICADO` y no vuelve a abonar.

   `stripe trigger checkout.session.completed` genera una sesión que no existe en `PAGO`, así que el backend la acepta pero la responde como `IGNORADO`. Sirve para comprobar la firma, no el abono.

### 6. Ejecutar

```bash
./mvnw spring-boot:run        # Linux / macOS / Git Bash
mvnw.cmd spring-boot:run      # Windows (cmd / PowerShell)
```

## Seguridad

Hay dos cadenas de seguridad independientes:

- **API de usuarios (`/api/v1/**`, `@Order(2)`):**
  - Requiere un token Bearer de Auth0, sin estado.
  - Se valida la firma RS256 contra el JWKS del tenant, el *issuer* exacto y el *audience*.
  - Los roles salen del claim personalizado.
  - El `sub` se traduce al `id_usuario` local. Un usuario aún no sincronizado recibe 403 hasta llamar a `/users/me/sync`.
  - Cada caso de uso valida rol y pertenencia del recurso.
  - **Única ruta pública:** `POST /api/v1/webhooks/stripe`. Su autenticidad la prueba la firma `Stripe-Signature`, que se verifica sobre el cuerpo crudo.
- **API interna (`/api/v1/internal/**`, `@Order(1)`):**
  - Cabecera `X-API-Key` con el valor de `INTERNAL_API_KEY`, comparada en tiempo constante.
  - Un JWT de usuario no da acceso a esta API, y la API key no da acceso a la API de usuarios.

Todos los errores se devuelven como `application/problem+json`.

## Pagos y monedero

- **Recargas de monedero:**
  - Solo con Stripe Checkout. La antigua recarga simulada `POST /finance/wallet/topup` fue retirada.
  - `POST /payments/checkout/wallet` crea la sesión y un `PAGO` `PENDIENTE`, sin tocar el saldo.
  - Monto mínimo: 10.00 MXN.
- **Membresías**, dos vías:
  - Con saldo del monedero: `POST /finance/subscriptions/{studentId}`.
  - Con tarjeta: `POST /payments/checkout/membership`. El precio se toma siempre de `MEMBRESIA`.
- **Webhook** (`POST /webhooks/stripe`):
  - Solo un evento con firma válida cambia el estado. Sin firma o con firma inválida, responde **400**.
  - `checkout.session.completed` y `checkout.session.async_payment_succeeded` pasan el `PAGO` a `COMPLETADO`. En la misma transacción abonan el `MONEDERO` y registran el `MOVIMIENTO_MONEDERO` (`ABONO`, enlazado por `id_pago`), o activan la membresía.
  - `checkout.session.expired` y `checkout.session.async_payment_failed` pasan el `PAGO` a `FALLIDO`.
- **Idempotencia:**
  - Por `EVENTO_PROCESADO`: un reenvío responde 200 `DUPLICADO` sin efectos.
  - Por la transición atómica `PENDIENTE` → `COMPLETADO`, que se hace con `FOR UPDATE`.
  - Por `MOVIMIENTO_MONEDERO.id_pago` único.

- **Consultas del estudiante autenticado** (rol `ESTUDIANTE`; el estudiante se resuelve por el `sub` del JWT, nunca por parámetro):
  - `GET /finance/me/wallet` → `{balance, currency, movements[{id, type, amount, date, paymentId}]}`, del más reciente al más antiguo.
  - `GET /finance/me/payments` → historial de pagos con `status` y `currency`.
  - `GET /finance/me/subscription` → `{active, membershipId, membershipName, expiresAt}` (campos en `null` si no hay membresía vigente).
  - Usuario sin sincronizar, sin perfil de estudiante o con otro rol: 403.
- **Catálogo:** `GET /finance/memberships` → `[{id, name, price, durationDays}]`, disponible para cualquier JWT.

## Endpoints principales

Todos cuelgan de `/api/v1`.

| Área | Rutas |
|---|---|
| Usuarios | `POST /users/me/sync`, `GET /users/{id}`, `POST /users/tutors` y `POST /users/advisors` (ADMIN) |
| Gestión de usuarios (ADMIN) | `GET/POST /admin/users`, `GET/PATCH /admin/users/{id}`, `PATCH /admin/users/{id}/status` y `/role`, `POST /admin/users/{id}/password-reset` |
| Materias | `GET/POST /academic/subjects`, `GET/PUT/DELETE /academic/subjects/{id}` |
| Plan académico | `GET/POST/PUT /academic/plans/{studentId}`, `PATCH /academic/plans/{studentId}/subjects/{subjectId}` |
| Trayectoria | `GET /academic/progress/{studentId}`; `GET/POST /academic/activities/{studentId}`, `PATCH /academic/activities/{studentId}/{activityId}/complete`; `GET/POST /academic/evaluations/{studentId}` |
| CRM | `/crm/students/{studentId}` (expediente, `status`, `transitions`, `advisor`, `documents`) |
| Membresías | `GET/POST /finance/memberships`, `GET/PUT/DELETE /finance/memberships/{id}` |
| Finanzas (estudiante autenticado) | `GET /finance/me/wallet`, `GET /finance/me/payments`, `GET /finance/me/subscription` |
| Finanzas (por estudiante) | `GET /finance/wallet/{studentId}`, `GET/POST /finance/subscriptions/{studentId}`, `GET /finance/payments/{studentId}` (el propio estudiante, ASESOR o ADMIN) |
| Pagos con Stripe | `POST /payments/checkout/wallet` `{amount}`, `POST /payments/checkout/membership` `{membershipId}` → `{checkoutUrl, sessionId}`; `POST /webhooks/stripe` (público, firmado) |
| Tutorías | `GET /tutoring/tutors`, `GET /tutoring/tutors/{tutorId}/agenda`, `POST /tutoring/bookings`, `GET /tutoring/students/{studentId}/sessions`, `GET /tutoring/tutor/sessions` (sesiones del tutor autenticado), `GET /tutoring/sessions/{sessionId}`, `GET/POST /tutoring/sessions/{sessionId}/closure-report` |
| Soporte | `GET/POST /support/tickets`, `GET /support/tickets/{ticketId}`, `PATCH /support/tickets/{ticketId}/assignment`, `/response` y `/close`; `GET /support/sla` |
| Interna (agente IA) | `POST /internal/events`, `GET /internal/students/{id}/profile`, `GET /internal/students/{id}/subscription` |

El detalle de permisos y reglas está en `docs/analisis/FLUJO_TRABAJO.md`. Los contratos de las integraciones están en `docs/reportes_integraciones/`.

## Integración con el agente IA

| Evento | Dirección | Efecto |
|---|---|---|
| `SuscripcionActivada` | Saliente | Se emite después del commit de una compra de membresía, con saldo o con Stripe |
| `NivelProgresoActualizado` | Entrante | Actualiza el porcentaje de avance de la materia en el plan |
| `TutorHumanoSolicitado` | Entrante | Abre un ticket de soporte de prioridad `MEDIA` |
| `RiesgoAbandonoDetectado` | Entrante | Abre un ticket `ALTA` asignado al asesor del expediente CRM |

- Los eventos entrantes llegan por `POST /api/v1/internal/events` en un sobre `{eventId, type, occurredAt, payload}`, con el payload en snake_case.
- Son idempotentes por `eventId`.
- **Todavía no hay broker de mensajería**: el evento saliente solo se escribe en el log.

## Pruebas

```bash
./mvnw clean test
```

- Usan H2 en modo MySQL y los valores de `src/test/resources/application.properties`. No necesitan MySQL, Auth0, Stripe ni variables de entorno.
- Los JWT se simulan con `SecurityMockMvcRequestPostProcessors.jwt()`.
- La Management API de Auth0 y la pasarela de Stripe se reemplazan con mocks de sus puertos.
- La verificación de firma de Stripe sí se prueba con el SDK real: el payload se firma con HMAC dentro de la prueba, sin red.
- En pruebas Flyway está desactivado y el esquema se genera desde las entidades JPA. Por eso la compatibilidad de las migraciones con MySQL se valida arrancando contra MySQL real (`ddl-auto=validate`).

## Documentación

| Documento | Contenido |
|---|---|
| `docs/Requerimientos.pdf`, `docs/Entregable 3 - Diseño.pdf`, `docs/Plan Maestro Integral de iaTutorEDU.pdf`, `docs/IPSI.pdf` | Fuente de verdad funcional y de diseño |
| `docs/FLUJO_AGENTES_AUTH0_STRIPE.md` | Plan y arquitectura de las integraciones (Flyway, Auth0, Stripe) |
| `docs/reportes_integraciones/faseN.md` | Reporte de cada fase de integración |
| `docs/analisis/ANALISIS_TECNICO.md` | Reglas de negocio, entidades, arquitectura y decisiones |
| `docs/analisis/FLUJO_TRABAJO.md` y `CIERRE_FASE_N.md` | Plan y cierre de las fases funcionales 0 a 6 |
| `docs/analisis/estadoactual-backend.md` | Estado actual del backend, riesgos abiertos y candidatos para próximos sprints |
| `docs/pruebas/PRUEBAS_INSOMNIA.md` | Guion de pruebas manuales de la API. Su preparación de base de datos es anterior a Flyway: no ejecutes `schema.sql`, deja que las migraciones creen el esquema |
| `docs/Reparaciones/` | Diagnósticos de fallos de arranque y su solución |
| `docs/database/schema.sql` | DDL de referencia del diseño (el esquema vigente lo definen las migraciones) |
| `AGENTS.md` | Reglas de trabajo para asistentes de código |

## Limitaciones conocidas

- Falta validar el arranque y las migraciones V1→V4 contra MySQL 8.0 real, así como la concurrencia de webhooks duplicados sobre InnoDB.
- Sin broker de mensajería ni outbox: el agente todavía no recibe `SuscripcionActivada`.
- Sin reembolsos ni cancelaciones automáticas en Stripe. El estado `REEMBOLSADO` está reservado.
- La liga de la clase en línea es simulada, y no hay cancelación de reservas.
- Un parámetro de ruta no numérico responde 500 en lugar de 400.
- Se guardan datos de estudiantes, posiblemente menores, incluido contexto de conversaciones en tickets, sin una política de retención definida todavía.
