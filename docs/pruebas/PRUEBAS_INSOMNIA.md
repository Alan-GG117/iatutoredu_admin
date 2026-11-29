# Pruebas manuales con Insomnia — iaTutorEDU (microservicio administrativo)

Guion de demostración de la API, de la fase 1 a la 6. Las peticiones siguen un orden: cada sección usa datos creados en las anteriores (tokens, ids de estudiante, materias, sesiones…).

Cada prueba indica el **resultado esperado** para comprobar que la regla de negocio se cumple. Las pruebas marcadas con ❌ son casos negativos: **deben fallar** con el código indicado.

---

## 0. Preparación

### 0.1 Base de datos y arranque

```bash
mysql -u root -p < docs/database/schema.sql      # ⚠️ borra y recrea todas las tablas
```

Variables de entorno (PowerShell):

```powershell
$env:DB_PASSWORD = "<tu contraseña de MySQL>"
$env:JWT_SECRET = "<secreto aleatorio de 32+ bytes>"
$env:TUTORING_PRICE_PER_MINUTE = "2.50"
$env:INTERNAL_API_KEY = "<otro secreto aleatorio de 32+ bytes>"
.\mvnw.cmd spring-boot:run
```

### 0.2 Entorno de Insomnia

Crea un entorno (*Manage Environments → Base Environment*) con este JSON. Los valores vacíos se van llenando conforme avanza el guion.

```json
{
  "base_url": "http://localhost:8080/api/v1",
  "api_key": "<mismo valor que INTERNAL_API_KEY>",

  "token_estudiante": "",
  "token_admin": "",
  "token_asesor": "",
  "token_tutor": "",

  "user_id_estudiante": 0,
  "student_id": 0,
  "advisor_id": 0,
  "tutor_id": 0,

  "subject_id_1": 0,
  "subject_id_2": 0,
  "membership_id": 0,
  "activity_id": 0,
  "document_id": 0,
  "session_id": 0,
  "ticket_id": 0
}
```

En las peticiones se usan como `{{ _.base_url }}`, `{{ _.token_admin }}`, etc.

**Autenticación:** en la pestaña *Auth* de cada petición elige **Bearer Token** y pon `{{ _.token_xxx }}`, o agrega la cabecera `Authorization: Bearer {{ _.token_xxx }}`. Todas las peticiones con cuerpo usan `Content-Type: application/json`.

> 💡 **Opcional (encadenar respuestas):** en lugar de copiar el token a mano puedes usar en el entorno la etiqueta *Response → Body Attribute* de Insomnia apuntando a la petición de login y al filtro `$.accessToken`.

> Todos los errores se devuelven como `application/problem+json` (RFC 7807), con `status`, `title` y `detail`.

---

## 1. Identidad y roles (Fase 1)

### 1.1 Registrar usuarios

Se registran tres cuentas; dos se promoverán después a ADMIN y ASESOR por SQL (no existe endpoint para crearlos).

**`POST {{ _.base_url }}/auth/register`** — sin autenticación

```json
{
  "name": "Ana Estudiante",
  "email": "ana@demo.mx",
  "password": "ClaveSegura123",
  "academicProgram": "Bachillerato General"
}
```

Repite con:

```json
{ "name": "Admin Demo",  "email": "admin@demo.mx",  "password": "ClaveSegura123", "academicProgram": "N/A" }
```
```json
{ "name": "Asesor Demo", "email": "asesor@demo.mx", "password": "ClaveSegura123", "academicProgram": "N/A" }
```

✅ **Esperado:** `201 Created` con `accessToken`, `tokenType: "Bearer"`, `expiresIn: 1800` y `user` con `role: "ESTUDIANTE"`. Guarda `user.id` de Ana en `user_id_estudiante`.

❌ **1.1.a Contraseña corta** (`"password": "corta"`) → `400 Bad Request` (mínimo 12 caracteres).

❌ **1.1.b Correo repetido** (vuelve a registrar `ana@demo.mx`) → `409 Conflict`.

### 1.2 Promover ADMIN y ASESOR (SQL)

```sql
UPDATE USUARIO SET id_rol = (SELECT id_rol FROM ROL WHERE nombre = 'ADMIN')
WHERE correo = 'admin@demo.mx';

UPDATE USUARIO SET id_rol = (SELECT id_rol FROM ROL WHERE nombre = 'ASESOR')
WHERE correo = 'asesor@demo.mx';

INSERT INTO ASESOR_ACADEMICO (id_usuario, region_asignada)
SELECT id_usuario, 'Centro' FROM USUARIO WHERE correo = 'asesor@demo.mx';
```

### 1.3 Login

**`POST {{ _.base_url }}/auth/login`**

```json
{ "email": "ana@demo.mx", "password": "ClaveSegura123" }
```

Haz login con las tres cuentas y guarda cada `accessToken` en `token_estudiante`, `token_admin` y `token_asesor`.

✅ **Esperado:** `200 OK`; en `user.role` aparecen `ESTUDIANTE`, `ADMIN` y `ASESOR` respectivamente (el rol se lee al hacer login, por eso se hace después del SQL).

❌ **1.3.a Contraseña incorrecta** → `401 Unauthorized`.

### 1.4 Ids de dominio

Las rutas usan `studentId` = `ESTUDIANTE.id_estudiante` (no es el id de usuario). Consulta los ids:

```sql
SELECT u.id_usuario, u.correo, r.nombre AS rol,
       e.id_estudiante, a.id_asesor, t.id_tutor
FROM USUARIO u
JOIN ROL r ON r.id_rol = u.id_rol
LEFT JOIN ESTUDIANTE e ON e.id_usuario = u.id_usuario
LEFT JOIN ASESOR_ACADEMICO a ON a.id_usuario = u.id_usuario
LEFT JOIN TUTOR t ON t.id_usuario = u.id_usuario;
```

Guarda el `id_estudiante` de Ana en `student_id` y el `id_asesor` en `advisor_id`.

### 1.5 Perfil de usuario

| # | Petición | Token | Esperado |
|---|---|---|---|
| ✅ | `GET {{ _.base_url }}/users/{{ _.user_id_estudiante }}` | `token_estudiante` | `200` con su propio perfil |
| ✅ | `GET {{ _.base_url }}/users/{{ _.user_id_estudiante }}` | `token_admin` | `200` (ADMIN ve perfiles ajenos) |
| ❌ | `GET {{ _.base_url }}/users/<id_usuario del admin>` (otro usuario) | `token_estudiante` | `403 Forbidden` |
| ❌ | `GET {{ _.base_url }}/users/{{ _.user_id_estudiante }}` | sin token | `401 Unauthorized` |

### 1.6 Alta de tutor (ADMIN)

**`POST {{ _.base_url }}/users/tutors`** — `token_admin`

```json
{
  "name": "Tomás Tutor",
  "email": "tutor@demo.mx",
  "password": "ClaveSegura123",
  "specialty": "Matemáticas"
}
```

✅ **Esperado:** `201` con `userId`, `tutorId`, `specialty`. Guarda `tutorId` en `tutor_id`.

❌ **1.6.a** La misma petición con `token_estudiante` → `403`.

Haz login con `tutor@demo.mx` y guarda el token en `token_tutor`.

---

## 2. Dominio académico (Fase 2)

### 2.1 Catálogo de materias

**`POST {{ _.base_url }}/academic/subjects`** — `token_admin`

```json
{ "name": "Matemáticas I", "educationLevel": "Bachillerato" }
```
```json
{ "name": "Química I", "educationLevel": "Bachillerato" }
```

✅ `201`. Guarda los ids en `subject_id_1` y `subject_id_2`.

| # | Petición | Token | Esperado |
|---|---|---|---|
| ✅ | `GET {{ _.base_url }}/academic/subjects` | cualquiera | `200`, lista con ambas materias |
| ✅ | `PUT {{ _.base_url }}/academic/subjects/{{ _.subject_id_2 }}` con `{"name":"Química General","educationLevel":"Bachillerato"}` | `token_admin` | `200` |
| ❌ | `POST {{ _.base_url }}/academic/subjects` | `token_estudiante` | `403` |

### 2.2 Plan académico

**`POST {{ _.base_url }}/academic/plans/{{ _.student_id }}`** — `token_asesor`

```json
{
  "objective": "Aprobar el examen de ingreso a la universidad",
  "subjectIds": [{{ _.subject_id_1 }}]
}
```

✅ `201` con la materia en estado `PENDIENTE`.

❌ **2.2.a** Crear un segundo plan para el mismo estudiante → `409` (un plan por estudiante).

**Reestructurar** — `PUT {{ _.base_url }}/academic/plans/{{ _.student_id }}` — `token_asesor`

```json
{
  "objective": "Aprobar el examen de ingreso a la universidad",
  "subjectIds": [{{ _.subject_id_1 }}, {{ _.subject_id_2 }}]
}
```

✅ `200`; la materia 1 conserva su estado y la 2 entra como `PENDIENTE`.

**Cambiar estado de una materia** — `PATCH {{ _.base_url }}/academic/plans/{{ _.student_id }}/subjects/{{ _.subject_id_1 }}` — `token_asesor`

```json
{ "status": "EN_CURSO" }
```

✅ `200`. Valores válidos: `PENDIENTE`, `EN_CURSO`, `COMPLETADA`.

❌ **2.2.b** `DELETE {{ _.base_url }}/academic/subjects/{{ _.subject_id_1 }}` con `token_admin` → `409` (la materia está en un plan).

### 2.3 Actividades y avance

**`POST {{ _.base_url }}/academic/activities/{{ _.student_id }}`** — `token_asesor`

```json
{ "type": "TAREA" }
```

Crea dos actividades. Guarda el id de la primera en `activity_id`.

**Completar** — `PATCH {{ _.base_url }}/academic/activities/{{ _.student_id }}/{{ _.activity_id }}/complete` — `token_estudiante`

✅ `200` con estado `COMPLETADA`.

❌ **2.3.a** Repetir la misma petición → `409` (ya completada).

**Consultar avance** — `GET {{ _.base_url }}/academic/progress/{{ _.student_id }}` — `token_estudiante`

✅ `200` con `completedActivities: 1`, `totalActivities: 2`, `globalPercentage: 50.00` y el estado por materia.

### 2.4 Evaluaciones

**`POST {{ _.base_url }}/academic/evaluations/{{ _.student_id }}`** — `token_asesor`

```json
{ "score": 87.50, "feedback": "Buen dominio de álgebra; reforzar funciones." }
```

✅ `201`. `GET` a la misma ruta con `token_estudiante` → `200` con la lista.

❌ **2.4.a** `"score": 120` → `400`.
❌ **2.4.b** La petición de alta con `token_estudiante` → `403`.

---

## 3. CRM y expedientes (Fase 3)

### 3.1 Expediente y asesor

**`GET {{ _.base_url }}/crm/students/{{ _.student_id }}`** — `token_admin`

✅ `200`; la primera consulta crea el expediente en estado `NUEVO` sin asesor.

**Asignar asesor** — `PATCH {{ _.base_url }}/crm/students/{{ _.student_id }}/advisor` — `token_admin`

```json
{ "advisorId": {{ _.advisor_id }} }
```

✅ `200` con `advisorId` lleno. A partir de aquí el asesor puede gestionar este expediente.

❌ **3.1.a** `"advisorId": 9999` → `404`.

### 3.2 Documentos

**Registrar metadatos** — `POST {{ _.base_url }}/crm/students/{{ _.student_id }}/documents` — `token_estudiante`

```json
{ "name": "acta_nacimiento.pdf", "type": "ACTA_NACIMIENTO" }
```

✅ `201` con estado `PENDIENTE`. Guarda el id en `document_id`. (Solo se guardan metadatos; no se suben archivos).

### 3.3 Flujo de estados

**`PATCH {{ _.base_url }}/crm/students/{{ _.student_id }}/status`** — `token_asesor`

| Paso | Cuerpo | Esperado |
|---|---|---|
| ✅ 1 | `{"status":"EN_REVISION","note":"Inicia revisión"}` | `200` |
| ❌ 2 | `{"status":"APROBADO"}` | `409` (hay un documento sin verificar) |
| ❌ 3 | `{"status":"EGRESADO"}` | `409` (transición no permitida desde `EN_REVISION`) |

**Verificar el documento** — `PATCH {{ _.base_url }}/crm/students/{{ _.student_id }}/documents/{{ _.document_id }}/verification` — `token_asesor`

```json
{ "status": "VERIFICADO", "note": "Documento legible" }
```

✅ `200`.

Repite el paso 2 (`APROBADO`) → ✅ `200`. Después `{"status":"ACTIVO"}` → ✅ `200`.

**Historial** — `GET {{ _.base_url }}/crm/students/{{ _.student_id }}/transitions` — `token_asesor`

✅ `200` con `NUEVO → EN_REVISION → APROBADO → ACTIVO`, quién y cuándo.

❌ **3.3.a** `PATCH .../status` con `token_estudiante` → `403`.

---

## 4. Finanzas (Fase 4)

### 4.1 Catálogo de membresías

**`POST {{ _.base_url }}/finance/memberships`** — `token_admin`

```json
{ "name": "Oro", "price": 299.00, "durationDays": 30 }
```

✅ `201`. Guarda el id en `membership_id`. `GET {{ _.base_url }}/finance/memberships` → `200`.

### 4.2 Monedero

❌ **4.2.a Compra sin saldo** — `POST {{ _.base_url }}/finance/subscriptions/{{ _.student_id }}` — `token_estudiante`

```json
{ "membershipId": {{ _.membership_id }} }
```

→ `409` "Saldo insuficiente en el monedero." (no se registra nada).

**Recarga simulada** — `POST {{ _.base_url }}/finance/wallet/topup` — `token_estudiante`

```json
{ "amount": 500.00 }
```

✅ `201` con `balance: 500.00` y un movimiento `ABONO`. (Esta respuesta también muestra el `studentId` del estudiante autenticado).

❌ **4.2.b** Recarga con `token_asesor` → `403` (solo el propio estudiante recarga).

### 4.3 Suscripción

Repite la compra de 4.2.a → ✅ `201` con `active: true`, `startedAt` y `expiresAt` (+30 días).

En la consola de la aplicación se registra el evento saliente `SuscripcionActivada` (fase 6).

| # | Petición | Token | Esperado |
|---|---|---|---|
| ✅ | `GET {{ _.base_url }}/finance/wallet/{{ _.student_id }}` | `token_estudiante` | `balance: 201.00`, movimientos `CARGO` y `ABONO` |
| ✅ | `GET {{ _.base_url }}/finance/subscriptions/{{ _.student_id }}` | `token_estudiante` | `active: true`, membresía Oro |
| ✅ | `GET {{ _.base_url }}/finance/payments/{{ _.student_id }}` | `token_asesor` | dos pagos: `TARJETA_SIMULADA` y `MONEDERO` |
| ❌ | `DELETE {{ _.base_url }}/finance/memberships/{{ _.membership_id }}` | `token_admin` | `409` (ya fue comprada) |

---

## 5. Operación humana (Fase 5)

### 5.1 Tutores y agenda

| # | Petición | Token | Esperado |
|---|---|---|---|
| ✅ | `GET {{ _.base_url }}/tutoring/tutors` | `token_estudiante` | `200` con Tomás Tutor |
| ✅ | `GET {{ _.base_url }}/tutoring/tutors/{{ _.tutor_id }}/agenda` | `token_estudiante` | `200`, lista vacía (sin horarios ocupados) |

### 5.2 Reservar tutoría

> ⏱️ Para poder probar el informe de cierre (5.3), reserva con un `startAt` **2 o 3 minutos en el futuro** (hora local del servidor, en minutos exactos) y espera a que pase esa hora.

**`POST {{ _.base_url }}/tutoring/bookings`** — `token_estudiante`

```json
{
  "tutorId": {{ _.tutor_id }},
  "subjectId": {{ _.subject_id_1 }},
  "startAt": "2026-11-20T16:00",
  "durationMinutes": 45
}
```

✅ `201` con `sessionId`, liga simulada (`https://aula.iatutoredu.invalid/sesion/<uuid>`) y cobertura `MEMBRESIA` con monto `0` (Ana tiene suscripción vigente). Guarda `sessionId` en `session_id`.

| Caso ❌ | Cambio en el cuerpo | Esperado |
|---|---|---|
| 5.2.a Fecha pasada | `"startAt": "2020-01-01T10:00"` | `400` |
| 5.2.b Duración corta | `"durationMinutes": 10` | `400` (mínimo 15) |
| 5.2.c Segundos | `"startAt": "2026-11-20T16:00:30"` | `400` (minutos exactos) |
| 5.2.d Traslape | Repetir la misma reserva | `409` |
| 5.2.e Rol | Misma petición con `token_tutor` | `403` |

> Sin suscripción vigente la reserva cobra `TUTORING_PRICE_PER_MINUTE × minutos` del monedero (`MONEDERO`). Para verlo, registra un segundo estudiante, recárgale saldo y reserva sin comprar membresía.

Consultas:

| # | Petición | Token | Esperado |
|---|---|---|---|
| ✅ | `GET {{ _.base_url }}/tutoring/students/{{ _.student_id }}/sessions` | `token_estudiante` | `200`, la sesión |
| ✅ | `GET {{ _.base_url }}/tutoring/tutor/sessions` | `token_tutor` | `200`, la sesión |
| ✅ | `GET {{ _.base_url }}/tutoring/sessions/{{ _.session_id }}` | `token_tutor` | `200` con liga y cobertura |
| ✅ | `GET {{ _.base_url }}/tutoring/tutors/{{ _.tutor_id }}/agenda` | `token_estudiante` | Ahora muestra el horario ocupado |

### 5.3 Informe de cierre

**`POST {{ _.base_url }}/tutoring/sessions/{{ _.session_id }}/closure-report`** — `token_tutor`

```json
{
  "topics": "Ecuaciones de segundo grado",
  "obstacles": "Confunde el discriminante con la raíz",
  "suggestedActivities": "Resolver 10 ejercicios de fórmula general",
  "comprehension": "Media",
  "continuityRequired": true
}
```

✅ `201`; la sesión queda `FINALIZADA`. `GET` a la misma ruta → `200` con el informe.

❌ **5.3.a** Antes de la hora de inicio → `409` "La sesion aun no ha iniciado."
❌ **5.3.b** Enviarlo por segunda vez → `409`.
❌ **5.3.c** Con `token_estudiante` → `403`.
❌ **5.3.d** Sin `"comprehension"` → `400`.

### 5.4 Soporte y SLA

**Abrir ticket** — `POST {{ _.base_url }}/support/tickets` — `token_estudiante`

```json
{ "description": "No puedo acceder a la liga de mi sesión." }
```

✅ `201`, estado `ABIERTO`, prioridad `MEDIA`. Guarda el id en `ticket_id`.

| Paso | Petición | Token | Cuerpo | Esperado |
|---|---|---|---|---|
| ❌ | `PATCH .../support/tickets/{{ _.ticket_id }}/close` | `token_asesor` | — | `403` (el ticket aún no está asignado a ese asesor) |
| ✅ 1 | `PATCH .../support/tickets/{{ _.ticket_id }}/assignment` | `token_asesor` | `{"advisorId": {{ _.advisor_id }}, "priority": "ALTA"}` | `200`, asignado a sí mismo |
| ✅ 2 | `PATCH .../support/tickets/{{ _.ticket_id }}/response` | `token_asesor` | `{"response":"Se regeneró la liga; revisa tu sesión."}` | `200`, estado `EN_REVISION`, `firstResponseAt` lleno |
| ✅ 3 | `PATCH .../support/tickets/{{ _.ticket_id }}/close` | `token_asesor` | — | `200`, estado `CERRADO`, `withinSla: true` |

(`...` = `{{ _.base_url }}`)

| # | Petición | Token | Esperado |
|---|---|---|---|
| ✅ | `GET {{ _.base_url }}/support/tickets` | `token_estudiante` | Solo sus tickets |
| ✅ | `GET {{ _.base_url }}/support/tickets?status=CERRADO` | `token_asesor` | Tickets cerrados |
| ✅ | `GET {{ _.base_url }}/support/sla` | `token_admin` | `targetHours: 24`, `total`, `closedWithinSla`, `compliancePercent` |
| ✅ | `GET {{ _.base_url }}/support/sla?from=2026-11-01T00:00&to=2026-12-01T00:00` | `token_asesor` | Indicadores del rango |
| ❌ | `GET {{ _.base_url }}/support/sla` | `token_estudiante` | `403` |
| ❌ | `GET {{ _.base_url }}/support/tickets?status=PERDIDO` | `token_asesor` | `400` |

---

## 6. Integración con el agente IA (Fase 6)

Estas rutas **no usan JWT**: llevan la cabecera `X-API-Key: {{ _.api_key }}` (en Insomnia: pestaña *Headers*, o *Auth → API Key*).

### 6.1 Consultas internas

| # | Petición | Esperado |
|---|---|---|
| ✅ | `GET {{ _.base_url }}/internal/students/{{ _.student_id }}/profile` | `200` con nombre, programa y estatus (sin correo) |
| ✅ | `GET {{ _.base_url }}/internal/students/{{ _.student_id }}/subscription` | `200`, suscripción vigente con la membresía Oro |
| ❌ | La misma petición sin `X-API-Key` | `401` |
| ❌ | La misma petición con `Authorization: Bearer {{ _.token_admin }}` y sin API key | `401` (un JWT no abre la API interna) |
| ❌ | `GET {{ _.base_url }}/academic/subjects` solo con `X-API-Key` | `401` (la API key no abre la API pública) |

### 6.2 Eventos entrantes

**`POST {{ _.base_url }}/internal/events`** — cabecera `X-API-Key`

Cada evento necesita un `eventId` UUID único. En Insomnia puedes generarlo con la etiqueta *Faker → UUID* o escribir uno fijo para la prueba de duplicados.

**a) NivelProgresoActualizado**

```json
{
  "eventId": "11111111-1111-4111-8111-111111111111",
  "type": "NivelProgresoActualizado",
  "occurredAt": "2026-11-13T10:00:00",
  "payload": { "id_estudiante": {{ _.student_id }}, "id_materia": {{ _.subject_id_2 }}, "nuevo_porcentaje": 45.5 }
}
```

✅ `200` con `"outcome": "PROCESADO"`. Comprueba con `GET {{ _.base_url }}/academic/plans/{{ _.student_id }}` (`token_estudiante`): la materia 2 tiene `progressPercent: 45.50` y estado `EN_CURSO`.

✅ **Reenvía exactamente el mismo cuerpo** → `200` con `"outcome": "DUPLICADO"` (idempotencia).

✅ Con un `eventId` nuevo y una materia que no está en el plan → `"outcome": "IGNORADO"`.

**b) TutorHumanoSolicitado**

```json
{
  "eventId": "22222222-2222-4222-8222-222222222222",
  "type": "TutorHumanoSolicitado",
  "occurredAt": "2026-11-13T10:05:00",
  "payload": {
    "id_estudiante": {{ _.student_id }},
    "motivo": "El estudiante no entiende la factorización tras tres explicaciones.",
    "contexto_conversacion": "Alumno: sigo sin entender el paso 2..."
  }
}
```

✅ `PROCESADO`. `GET {{ _.base_url }}/support/tickets` (`token_admin`) muestra un ticket nuevo de prioridad `MEDIA`, sin asignar.

**c) RiesgoAbandonoDetectado**

```json
{
  "eventId": "33333333-3333-4333-8333-333333333333",
  "type": "RiesgoAbandonoDetectado",
  "occurredAt": "2026-11-13T10:10:00",
  "payload": { "id_estudiante": {{ _.student_id }}, "dias_inactivo": 7 }
}
```

✅ `PROCESADO`. Se abre un ticket de prioridad `ALTA` asignado automáticamente al asesor del expediente CRM (el de la sección 3).

**Casos negativos**

| Caso ❌ | Cambio | Esperado |
|---|---|---|
| 6.2.a Tipo desconocido | `"type": "PreguntaRespondida"` | `400` |
| 6.2.b Tipo de salida | `"type": "SuscripcionActivada"` | `400` |
| 6.2.c Porcentaje inválido | `"nuevo_porcentaje": 150` | `400` |
| 6.2.d Días inválidos | `"dias_inactivo": 0` | `400` |
| 6.2.e Estudiante inexistente | `"id_estudiante": 9999` (eventId nuevo) | `404`; el evento no se registra y puede reintentarse |
| 6.2.f Sin `eventId` | Quitar el campo | `400` |

---

## Resumen del recorrido

| Fase | Qué se demuestra |
|---|---|
| 1 | Registro, login con JWT, roles, perfil propio vs. ajeno, alta de tutor |
| 2 | Catálogo de materias, plan académico, actividades, avance global, evaluaciones |
| 3 | Expediente CRM, asignación de asesor, documentos, máquina de estados con validaciones |
| 4 | Membresías, monedero, recarga simulada, compra de suscripción, historial de pagos |
| 5 | Agenda de tutores, reserva con cobertura, informe de cierre, tickets y SLA |
| 6 | API interna con API key, eventos del agente IA, idempotencia y efectos en otros módulos |
