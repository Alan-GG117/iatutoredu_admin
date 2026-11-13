# iaTutorEDU — Microservicio administrativo

Backend administrativo y transaccional de **iaTutorEDU / Tutor-IA**, una plataforma de tutoría con inteligencia artificial para estudiantes de bachillerato en México.

Este servicio gestiona todo lo que no es conversación con el agente IA:
- usuarios y roles;
- trayectoria académica;
- expedientes CRM;
- membresías, pagos y monedero;
- agenda de tutorías humanas y soporte;
- contratos de integración con el agente IA.

> **Estado:** primer prototipo. Las fases 0 a 6 del plan de construcción están implementadas y probadas con H2. Todavía no se ha validado contra MySQL real ni con JDK 21.

## Tecnologías

| Componente | Versión / detalle |
|---|---|
| Java | 21 (objetivo de compilación) |
| Spring Boot | 4.1.2 (Web MVC, Data JPA, Security, OAuth2 Resource Server, Validation) |
| Base de datos | MySQL 8.0.16+ (por las restricciones `CHECK`) |
| Autenticación | JWT HS256 firmado por el propio servicio |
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
    └── out/                # persistencia JPA y adaptadores hacia otros módulos
```

Los módulos se comunican **solo mediante puertos de salida**: un adaptador llama al servicio de aplicación del otro módulo, nunca a sus repositorios.

| Módulo | Responsabilidad |
|---|---|
| `identity` | Registro, login, emisión de JWT, perfiles, alta de tutores |
| `academic` | Materias, plan académico, progreso, actividades y evaluaciones |
| `crm` | Expediente del estudiante, estatus, transiciones, asesor asignado y documentos |
| `finance` | Membresías, suscripciones, pagos y monedero |
| `operations` | Agenda de tutorías, sesiones, reportes de cierre, tickets de soporte y SLA |
| `integration` | Eventos con el agente IA y endpoints internos de servicio |
| `shared` | Seguridad, manejo global de errores (`ProblemDetail`, RFC 7807) y utilidades |

## Requisitos

- JDK 21 o superior.
- MySQL 8.0.16 o superior.
- No hace falta instalar Maven: se usa el wrapper incluido.

## Puesta en marcha

### 1. Crear la base de datos

El esquema **no** se aplica automáticamente (`spring.sql.init.mode=never` y `ddl-auto=validate`). Hay que ejecutar el DDL revisado a mano:

```bash
mysql -u <usuario> -p < docs/database/schema.sql
```

> ⚠️ El script hace `DROP TABLE` de todas las tablas antes de crearlas. No lo ejecutes sobre una base con datos que quieras conservar.

`docs/database/schema.sql` es la fuente de verdad; `src/main/resources/schema.sql` es una copia idéntica.

### 2. Configurar variables de entorno

| Variable | Obligatoria | Default | Descripción |
|---|---|---|---|
| `DB_URL` | No | `jdbc:mysql://localhost:3306/iatutoredu_db` | URL JDBC de MySQL |
| `DB_USERNAME` | No | `root` | Usuario de la base |
| `DB_PASSWORD` | Recomendado | valor de desarrollo local | Contraseña de la base. Defínela siempre fuera de desarrollo local |
| `JWT_SECRET` | **Sí** | — | Clave de firma JWT; secreto aleatorio de al menos 32 bytes |
| `JWT_EXPIRATION_SECONDS` | No | `1800` | Vigencia del token |
| `TUTORING_PRICE_PER_MINUTE` | **Sí** | — | Precio por minuto de la tutoría on-demand (decimal > 0, máximo 2 decimales) |
| `TUTORING_MAX_DURATION_MINUTES` | No | `240` | Duración máxima de una reserva |
| `SESSION_LINK_BASE_URL` | No | `https://aula.iatutoredu.invalid/sesion` | Base de la liga simulada de clase en línea |
| `INTERNAL_API_KEY` | **Sí** | — | API key de servicio para `/api/v1/internal/**`; al menos 32 bytes |
| `SERVER_PORT` | No | `8080` | Puerto HTTP |

Si falta una variable obligatoria o no es válida, la aplicación no arranca. Nunca subas los valores reales al repositorio.

Ejemplo en PowerShell:

```powershell
$env:DB_PASSWORD = "..."
$env:JWT_SECRET = "<secreto aleatorio de 32+ bytes>"
$env:TUTORING_PRICE_PER_MINUTE = "2.50"
$env:INTERNAL_API_KEY = "<otro secreto aleatorio de 32+ bytes>"
```

### 3. Ejecutar

```bash
./mvnw spring-boot:run        # Linux / macOS / Git Bash
mvnw.cmd spring-boot:run      # Windows (cmd / PowerShell)
```

Al arrancar, el servicio crea los roles base (`ESTUDIANTE`, `TUTOR`, `ASESOR`, `ADMIN`) si no existen.

### 4. Primer administrador

No hay endpoint para crear administradores ni asesores. Registra un usuario con `POST /api/v1/auth/register` y cámbiale el rol directamente en la base:

```sql
UPDATE USUARIO
SET id_rol = (SELECT id_rol FROM ROL WHERE nombre = 'ADMIN')
WHERE correo = '<correo>';
```

Un asesor necesita además su fila en `ASESOR_ACADEMICO`. El rol entra en el JWT al iniciar sesión, así que hay que volver a hacer login después del cambio.

## Seguridad

El servicio tiene dos cadenas de seguridad independientes:

- **API pública (`/api/v1/**`):**
  - Usa un token Bearer JWT, que se obtiene en `/api/v1/auth/register` o `/api/v1/auth/login`; esas dos rutas son las únicas abiertas.
  - Cada caso de uso valida el rol y la pertenencia del recurso. Por ejemplo, un estudiante solo ve sus propios datos, y un asesor solo los de los expedientes que tiene asignados.
- **API interna (`/api/v1/internal/**`):**
  - Exige la cabecera `X-API-Key` con el valor de `INTERNAL_API_KEY`; la comparación se hace en tiempo constante.
  - Un JWT de usuario no da acceso a la API interna, y la API key no da acceso a la API pública.

Todos los errores se devuelven como `application/problem+json`.

## Endpoints principales

Todos cuelgan de `/api/v1`.

| Área | Rutas |
|---|---|
| Autenticación | `POST /auth/register`, `POST /auth/login`, `GET /users/{id}`, `POST /users/tutors` (ADMIN) |
| Materias | `GET/POST /academic/subjects`, `GET/PUT/DELETE /academic/subjects/{id}` |
| Plan académico | `GET/POST/PUT /academic/plans/{studentId}`, `PATCH /academic/plans/{studentId}/subjects/{subjectId}` |
| Trayectoria | `GET /academic/progress/{studentId}`; actividades y evaluaciones en `/academic/activities/...` y `/academic/evaluations/...` |
| CRM | `/crm/students/{studentId}` (expediente, `status`, `transitions`, `advisor`, `documents`) |
| Membresías | `GET/POST /finance/memberships`, `GET/PUT/DELETE /finance/memberships/{id}` |
| Finanzas | `/finance/wallet/{studentId}`, `/finance/wallet/topup`, `/finance/subscriptions/{studentId}`, `/finance/payments/{studentId}` |
| Tutorías | `/tutoring/tutors`, `/tutoring/tutors/{tutorId}/agenda`, `/tutoring/bookings`, `/tutoring/sessions/...` (incluye `closure-report`) |
| Soporte | `/support/tickets` (alta, asignación, respuesta, cierre), `/support/sla` |
| Interna (agente IA) | `POST /internal/events`, `GET /internal/students/{id}/profile`, `GET /internal/students/{id}/subscription` |

El detalle de permisos y reglas de cada endpoint está en `docs/analisis/FLUJO_TRABAJO.md`, en las secciones "Implementacion de Fase N".

## Integración con el agente IA

| Evento | Dirección | Efecto |
|---|---|---|
| `SuscripcionActivada` | Saliente | Se emite después del commit de una compra de membresía |
| `NivelProgresoActualizado` | Entrante | Actualiza el porcentaje de avance de la materia en el plan |
| `TutorHumanoSolicitado` | Entrante | Abre un ticket de soporte de prioridad `MEDIA` |
| `RiesgoAbandonoDetectado` | Entrante | Abre un ticket `ALTA` asignado al asesor del expediente CRM |

- Los eventos entrantes llegan por `POST /api/v1/internal/events` en un sobre `{eventId, type, occurredAt, payload}`, con el payload en snake_case.
- Son idempotentes por `eventId`: un reenvío responde `DUPLICADO` sin efecto.
- **Todavía no hay broker de mensajería**: el evento saliente solo se escribe en el log. El contrato completo está en `FLUJO_TRABAJO.md`, sección "Implementacion de Fase 6".

## Pruebas

```bash
./mvnw test
```

- Las pruebas usan H2 en modo MySQL y los valores de `src/test/resources/application.properties`, así que no necesitan MySQL ni variables de entorno.
- El esquema de prueba se genera desde las entidades JPA, no desde `schema.sql`.
- Al cierre de la fase 6, la suite tenía 110 pruebas (unitarias de dominio, de servicios con Mockito y de integración HTTP con MockMvc), todas en verde.

## Documentación

| Documento | Contenido |
|---|---|
| `docs/Requerimientos.pdf`, `docs/Entregable 3 - Diseño.pdf`, `docs/Plan Maestro Integral de iaTutorEDU.pdf`, `docs/IPSI.pdf` | Fuente de verdad funcional y de diseño |
| `docs/analisis/ANALISIS_TECNICO.md` | Reglas de negocio, entidades, arquitectura y decisiones |
| `docs/analisis/FLUJO_TRABAJO.md` | Plan de fases y detalle de lo implementado en cada una |
| `docs/analisis/CIERRE_FASE_N.md` | Cierre de cada fase: trabajo, verificación, limitaciones y riesgos |
| `docs/database/schema.sql` | DDL oficial de MySQL |
| `AGENTS.md` | Reglas de trabajo para asistentes de código |

## Limitaciones conocidas

Estas son las más relevantes; la lista completa está en los documentos `CIERRE_FASE_N.md`.

- Sin broker de mensajería ni outbox: el agente todavía no recibe `SuscripcionActivada`.
- El pago es simulado y la liga de la clase en línea también.
- No hay cancelación de reservas.
- No hay endpoint para crear administradores ni asesores.
- Un parámetro de ruta no numérico responde 500 en lugar de 400.
- Se guardan datos de estudiantes, posiblemente menores, incluido contexto de conversaciones en tickets, sin una política de retención definida todavía.
