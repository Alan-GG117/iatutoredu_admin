# Flujo de Trabajo para Agentes de Código: Acondicionamiento, Auth0 y Stripe

**Proyecto:** iaTutorEDU (Backend Administrativo)

**Arquitectura:** Monolito modular Spring Boot (Arquitectura Hexagonal)

**Base de datos objetivo:** MySQL 8.0.16+ (compatible con AWS RDS for MySQL)

**Contexto:** Transición de prototipo local a prototipo operativo (sin datos en producción).

## Estado de implementación

| Fase | Estado | Reporte |
|---|---|---|
| 0. Plataforma (MySQL 8, JDK 21, Flyway `V1`) | Implementada | `docs/reportes_integraciones/fase0.md` |
| 1. Auth0 (Resource Server, `/users/me/sync`, alta de personal; `V2__auth0_identity.sql`) | Implementada | `docs/reportes_integraciones/fase1.md` |
| 2. Stripe Checkout + webhooks idempotentes (`V3__stripe_payments.sql`) | Implementada | `docs/reportes_integraciones/fase2.md` |
| 3. Consultas financieras del estudiante autenticado (`/api/v1/finance/me/*`) | Implementada | `docs/reportes_integraciones/fase3.md` |
| 4. Verificación integral y preparación para AWS | Parcial: hechos la limpieza (recarga simulada y `src/main/resources/schema.sql` retirados), `.env.example` sin secretos y `README.md`; faltan la validación contra MySQL real, Testcontainers y actuator | — |

### Arquitectura final implementada (resumen)

| Pieza | Implementación |
|---|---|
| Esquema | Flyway: `V1__init_schema.sql`, `V2__auth0_identity.sql`, `V3__stripe_payments.sql`. `ddl-auto=validate`, `spring.sql.init.mode=never`. No existe `src/main/resources/schema.sql`. |
| Configuración | `application.properties` con `${VARIABLE}`; `.env` opcional (`spring.config.import`), plantilla en `.env.example`. |
| Seguridad | `@Order(1)` `/api/v1/internal/**` con `X-API-Key`; `@Order(2)` resto de `/api/v1/**` con JWT RS256 de Auth0 (issuer + audience + roles del claim `<namespace>roles`). Única ruta pública: `POST /api/v1/webhooks/stripe`. |
| Identidad | `sub` de Auth0 → `USUARIO.auth0_sub` → `id_usuario` local (`AuthenticatedUserFilter`). Sin sincronizar → 403. |
| Pagos | Stripe Checkout (`PaymentGatewayPort` / `StripePaymentAdapter`): `PAGO` `PENDIENTE` al iniciar; solo el webhook firmado (`checkout.session.*`) lo confirma o falla. La recarga simulada fue retirada. |
| Consultas del estudiante | `GET /api/v1/finance/me/wallet`, `/me/payments`, `/me/subscription` (rol `ESTUDIANTE`, sin `studentId` en la ruta) y `GET /api/v1/finance/memberships` (cualquier JWT). |

## 0. Reglas Globales para los Agentes (Guardrails)

Todo agente que ejecute una fase de este plan **debe cumplir estrictamente** las siguientes reglas:

1. **Respetar la arquitectura hexagonal:** No mezclar lógica de negocio en controladores (`adapter/in/web`) ni dependencias de frameworks/SDKs (Stripe, Auth0) dentro de `domain` o `application`. Toda comunicación externa debe pasar por puertos de salida y sus adaptadores (`adapter/out`).
2. **Cero secretos en el repositorio:** Todas las credenciales, llaves y URLs de terceros deben inyectarse mediante variables de entorno en `application.properties` (ej. `${STRIPE_SECRET_KEY}`, `${AUTH0_MGMT_CLIENT_SECRET}`). Nunca quemar valores reales ni de prueba en archivos versionados.
3. **Preservar la seguridad interna:** La cadena de seguridad `/api/v1/internal/**` autenticada mediante `X-API-Key` (en tiempo constante) **no debe romperse ni mezclarse** con la autenticación JWT de Auth0.
4. **No alterar módulos fuera de alcance:** No modificar `academic`, `crm` ni `operations` salvo ajustes estrictamente necesarios en pruebas de seguridad por el cambio de JWT.
5. **Validación obligatoria al cierre de cada fase:** Ninguna fase se considera terminada hasta que `./mvnw test` pase en verde y la aplicación arranque correctamente contra una instancia real de MySQL 8.0.16+ con `spring.jpa.hibernate.ddl-auto=validate`.
6. **Trabajo incremental:** Cada fase debe completarse en una rama o conjunto de commits atómicos verificables antes de pasar a la siguiente.

## Fase 0: Acondicionamiento de Plataforma (MySQL 8, JDK 21 y Flyway)

**Objetivo:** Eliminar la brecha entre H2 y MySQL real, asegurar compatibilidad con JDK 21 y reemplazar los scripts SQL destructivos por migraciones versionadas antes de alterar el esquema.

### Tareas del agente

1. **Entorno local MySQL compatible con AWS RDS:**
   * Crear un archivo `docker-compose.yml` en la raíz con un contenedor `mysql:8.0` (configurado en UTC y charset `utf8mb4`).
2. **Integración de Flyway:**
   * Agregar las dependencias `flyway-core` y `flyway-mysql` en `pom.xml`.
   * Crear `src/main/resources/db/migration/V1__init_schema.sql` tomando como base el DDL oficial de `docs/database/schema.sql`, **eliminando cualquier instrucción destructiva** (`DROP TABLE`, `DROP DATABASE`).
   * Configurar Flyway en `application.properties` manteniendo `spring.jpa.hibernate.ddl-auto=validate` y `spring.sql.init.mode=never`.
   * Desactivar Flyway únicamente en el perfil de pruebas H2 si las pruebas unitarias siguen usando generación de esquema en memoria, o habilitarlo con compatibilidad adecuada.
3. **Validación de arranque real (MySQL + JDK 21):**
   * Arrancar la aplicación contra el contenedor de MySQL 8.0 usando JDK 21.
   * Corregir cualquier discrepancia entre las entidades JPA y el DDL oficial que falle bajo `ddl-auto=validate` (tipos de datos, longitudes, enums, restricciones `CHECK`).
4. **Saneamiento de configuración:**
   * Revisar `application.properties` y limpiar configuraciones locales residuales.
   * Crear un archivo `.env.example` documentando todas las variables de entorno actuales y futuras.

### Criterio de aceptación (DoD)

* [ ] `docker compose up -d` levanta MySQL 8.0 limpio.
* [ ] La app compila con JDK 21, ejecuta la migración `V1__init_schema.sql` y levanta sin errores con `ddl-auto=validate`.
* [ ] Las 110 pruebas existentes siguen pasando en verde.

## Fase 1: Integración de Auth0 (`shared` e `identity`)

**Objetivo:** Delegar la autenticación y emisión de tokens a Auth0 usando Spring Security OAuth2 Resource Server, eliminando la firma JWT local y el almacenamiento de contraseñas, e implementar el modelo oficial de registro y provisión de usuarios.

### Modelo de provisión de usuarios acordado

| Rol | Mecanismo de alta | Gestión de rol y credenciales |
|---|---|---|
| `ADMIN` | Pre-creado manualmente en el panel de Auth0 (sin endpoint público de registro). | Rol `ADMIN` asignado manualmente en Auth0; se vincula en MySQL por `auth0_sub`. |
| `ESTUDIANTE` | Auto-registro del estudiante desde la plataforma (Auth0 Universal Login). | La Action `Post Login` inyecta `['ESTUDIANTE']` por defecto si no tiene roles asignados; el backend sincroniza `USUARIO` + `ESTUDIANTE` en MySQL. |
| `TUTOR` / `ASESOR_ACADEMICO` | Alta exclusiva por un usuario con rol `ADMIN` a través del backend. | Spring Boot crea la cuenta en Auth0 vía **Management API**, asigna el rol explícito, genera enlace para definir contraseña y persiste el perfil en MySQL. |

### Prerrequisito manual (Humano — antes de correr al agente)

* Crear Tenant de desarrollo en Auth0 y registrar el backend como una **API** (definir `AUTH0_AUDIENCE`).
* Crear los roles: `ESTUDIANTE`, `TUTOR`, `ASESOR_ACADEMICO`, `ADMIN`.
* Pre-crear la(s) cuenta(s) inicial(es) de `ADMIN` en Auth0 y asignarles el rol `ADMIN`.
* Configurar la **Auth0 Action (Post-Login)** para inyectar los roles en el `idToken` y `accessToken` bajo `https://api.iatutoredu.com/roles`, asignando `['ESTUDIANTE']` por defecto cuando el usuario no tenga roles explícitos.
* Crear una aplicación **Machine to Machine (M2M)** en Auth0 autorizada para la **Auth0 Management API** con únicamente los scopes: `create:users`, `read:roles`, `create:role_members` y `create:user_tickets`.
* Proveer al entorno local: `AUTH0_ISSUER_URI`, `AUTH0_AUDIENCE`, `AUTH0_MGMT_DOMAIN`, `AUTH0_MGMT_CLIENT_ID` y `AUTH0_MGMT_CLIENT_SECRET`.

### Tareas del agente

1. **Migración de base de datos (`V2__auth0_identity.sql`):**
   * Agregar columna `auth0_sub VARCHAR(128) UNIQUE` a la tabla `USUARIO`.
   * Modificar la columna de contraseña en `USUARIO` para que sea `NULL` (ya no se gestionan contraseñas locales).
   * Actualizar la entidad JPA `Usuario` y sus repositorios para soportar búsqueda por `auth0_sub`.
2. **Configuración de Seguridad (`shared`):**
   * Configurar `app.security.auth0.issuer-uri=${AUTH0_ISSUER_URI}` y `app.security.auth0.audience=${AUTH0_AUDIENCE}`. El `JwtDecoder` (RS256, JWKS del tenant) valida el *issuer* exacto y el claim `aud`.
   * Implementar un `JwtAuthenticationConverter` personalizado que extraiga los roles del custom claim `https://api.iatutoredu.com/roles` y los convierta a `GrantedAuthority` (`ROLE_ESTUDIANTE`, `ROLE_TUTOR`, `ROLE_ASESOR_ACADEMICO`, `ROLE_ADMIN`).
   * Eliminar el uso de `JWT_SECRET` y el generador/validador local de JWT.
   * Confirmar que la cadena de seguridad para `/api/v1/internal/**` (`X-API-Key`) permanece independiente e intacta.
3. **Adaptación del módulo `identity`:**
   * Retirar o deprecar el endpoint `/api/v1/auth/login` local y el registro con contraseña local.
   * **Sincronización de auto-registro (Estudiantes y usuarios autenticados):** Implementar un endpoint autenticado e idempotente (ej. `POST /api/v1/users/me/sync`) que lea `sub`, correo y roles del JWT de Auth0:
     * Si el usuario tiene rol `ESTUDIANTE` y no existe en MySQL, crear `USUARIO`, su perfil `ESTUDIANTE` (y expediente/monedero inicial si el dominio lo requiere) devolviendo un indicador de si es nuevo registro (para que el frontend decida `/diagnostico` vs `/dashboard`).
     * Si el usuario es un `ADMIN` pre-creado en Auth0 sin registro local aún, vincular su `auth0_sub` en `USUARIO`.
   * **Provisión de Tutores y Asesores por `ADMIN`:**
     * Definir un puerto de salida (ej. `IdentityProviderPort`) en `identity/application` y su adaptador (`adapter/out`) que consuma la **Auth0 Management API** (usando las credenciales M2M) para: crear el usuario en Auth0, asignarle el rol `TUTOR` o `ASESOR_ACADEMICO` y generar un *password-change ticket* para que el usuario establezca su contraseña.
     * Exponer/adaptar los endpoints exclusivos de `ROLE_ADMIN`: `POST /api/v1/users/tutors` y `POST /api/v1/users/advisors` para crear al usuario en Auth0 y persistir `USUARIO` + `TUTOR` o `ASESOR_ACADEMICO` en MySQL con su `auth0_sub`.
   * Actualizar el contexto de usuario autenticado (`shared`) para resolver el `usuarioId` interno a partir del `auth0_sub` del JWT.
4. **Actualización de pruebas:**
   * Reemplazar la generación manual de tokens en pruebas MockMvc por `SecurityMockMvcRequestPostProcessors.jwt()` inyectando `sub` y el claim `https://api.iatutoredu.com/roles`.
   * Mockear `IdentityProviderPort` en pruebas unitarias/integración para validar el alta de tutores y asesores por `ADMIN` (y rechazar con `403` a cualquier otro rol).
   * Agregar pruebas que verifiquen: sincronización idempotente de estudiante auto-registrado, token con `audience` inválido (`401`), acceso sin permiso (`403`) y acceso a `/api/v1/internal/**` con `X-API-Key`.

### Criterio de aceptación (DoD)

* [ ] Migración `V2__auth0_identity.sql` aplicada y validada con Hibernate en MySQL 8.0.
* [ ] Un estudiante auto-registrado en Auth0 recibe `ESTUDIANTE` y al llamar a `POST /api/v1/users/me/sync` crea su perfil en MySQL de forma idempotente.
* [ ] Un `ADMIN` autenticado puede registrar un `TUTOR` y un `ASESOR_ACADEMICO`, creándolos tanto en Auth0 (con rol asignado y enlace de contraseña) como en MySQL.
* [ ] Ningún rol distinto a `ADMIN` puede invocar el alta de tutores o asesores (`403 Forbidden`).
* [ ] `/api/v1/internal/**` sigue respondiendo correctamente con `X-API-Key` sin requerir JWT.
* [ ] Toda la suite de pruebas pasa en verde.

## Fase 2: Integración de Stripe (`finance`) — implementada con Stripe Checkout

**Objetivo:** reemplazar las recargas simuladas del monedero por cobros reales mediante **Stripe Checkout** (página de pago alojada por Stripe) y webhooks firmados e idempotentes.

> **Decisión de arquitectura (reemplaza la versión inicial de este plan):**
> - Se usa **Checkout Session** en lugar de `PaymentIntent` + `clientSecret`. Stripe captura la tarjeta en su página; el backend nunca ve datos de tarjeta y el frontend solo redirige a `checkoutUrl`.
> - Stripe cobra **recargas del monedero** y también la **compra directa de membresías**.
> - La compra de membresías con saldo del monedero y el cobro de tutorías siguen como estaban.
> - La recarga simulada `POST /api/v1/finance/wallet/topup` (`TARJETA_SIMULADA`) fue **retirada**. El valor `TARJETA_SIMULADA` solo se conserva para leer pagos históricos.
> - Cancelaciones y reembolsos automáticos quedan fuera de alcance.

### Prerrequisito manual (Humano)

* Activar cuenta Stripe en **Modo Test** y obtener `STRIPE_SECRET_KEY` (`sk_test_...`).
* Instalar Stripe CLI y ejecutar `stripe listen --api-key sk_test_... --forward-to localhost:8080/api/v1/webhooks/stripe`. El secreto `whsec_...` que imprime va en `STRIPE_WEBHOOK_SECRET` del `.env` local (nunca en `.env.example`).
* Definir `STRIPE_SUCCESS_URL` (con `{CHECKOUT_SESSION_ID}`, ej. `http://localhost:4200/pagos/exito?session_id={CHECKOUT_SESSION_ID}`) y `STRIPE_CANCEL_URL` (ej. `http://localhost:4200/pagos/cancelado`).

### Implementación

1. **Dependencia y configuración:**
   * `com.stripe:stripe-java` (34.2.0) en `pom.xml`.
   * `application.properties` → `app.stripe.secret-key`, `app.stripe.webhook-secret`, `app.stripe.success-url` y `app.stripe.cancel-url`, leídas de `${STRIPE_SECRET_KEY:}`, `${STRIPE_WEBHOOK_SECRET:}`, `${STRIPE_SUCCESS_URL:}` y `${STRIPE_CANCEL_URL:}`, sin valores reales.
   * Las cuatro variables están documentadas en `.env.example`.
   * Sin ellas la aplicación arranca, pero el checkout o el webhook responden `503`.
2. **Migración `V3__stripe_payments.sql`** (MySQL 8.0.16+, tablas en MAYÚSCULAS):
   * `PAGO`:
     * `moneda VARCHAR(10) NOT NULL DEFAULT 'MXN'`.
     * `estado VARCHAR(32) NOT NULL DEFAULT 'PENDIENTE'`, con `CHECK (estado IN ('PENDIENTE','COMPLETADO','FALLIDO','REEMBOLSADO'))`.
     * `stripe_session_id VARCHAR(255) UNIQUE` y `stripe_payment_intent_id VARCHAR(255) UNIQUE`.
     * Los pagos previos quedan `COMPLETADO`.
   * `MOVIMIENTO_MONEDERO`: `id_pago INT NULL UNIQUE`, con FK a `PAGO`, para trazar el abono hasta su pago.
   * `EVENTO_PROCESADO.id_evento`: ampliado de `VARCHAR(36)` a `VARCHAR(255)` para los ids `evt_...` de Stripe.
   * No se agregó `stripe_customer_id`: Checkout no lo necesita para cobros únicos.
3. **Puerto y adaptador (hexagonal):**
   * Puerto `finance/application/port/out/PaymentGatewayPort`:
     * `createCheckoutSession(CheckoutCommand)` → `CheckoutSession(sessionId, checkoutUrl)`.
     * `verifyWebhook(payload, signatureHeader)` → `GatewayEvent`.
     * Solo usa tipos propios; dominio y casos de uso no dependen de `com.stripe.*`.
   * Adaptador `finance/adapter/out/stripe/StripePaymentAdapter`:
     * Crea la sesión con `StripeClient`: `mode=payment`, moneda `mxn`, monto en centavos y `client_reference_id = userId`.
     * La metadata `userId`, `studentId`, `tipoPago` y `membershipId` viaja a la sesión y al PaymentIntent.
     * Verifica la firma con `Webhook.constructEvent(payload, sigHeader, webhookSecret)`.
4. **Flujo en dos pasos (`finance/application`):**
   1. **Inicio** (`CheckoutService`):
      * El monto lo calcula siempre el backend:
        * recarga: monto validado, mínimo 10.00 MXN, sin rebasar el saldo máximo;
        * membresía: `MEMBRESIA.precio`, ignorando cualquier precio del cliente.
      * Se crea la sesión y se registra el `PAGO` `PENDIENTE` (`metodo_pago = STRIPE`) con su `stripe_session_id`.
      * **No se abona saldo ni se activa la membresía.**
   2. **Confirmación** (`PaymentConfirmationService`, una sola transacción, invocada solo por el webhook firmado):
      * Comprueba que el evento no esté ya en `EVENTO_PROCESADO`.
      * Bloquea el `PAGO` de la sesión (`FOR UPDATE`) y valida monto y moneda contra el evento.
      * Pasa el `PAGO` de `PENDIENTE` a `COMPLETADO`.
      * Según el tipo de pago:
        * recarga: bloquea el `MONEDERO`, abona y registra `MOVIMIENTO_MONEDERO` (`ABONO`, con `id_pago`);
        * membresía: activa la suscripción y publica `SubscriptionActivated` hacia el agente IA después del commit.
      * Registra el `event.getId()` en `EVENTO_PROCESADO`.
5. **Webhook (`finance/adapter/in/web/StripeWebhookController`):**
   * `POST /api/v1/webhooks/stripe` es la **única** ruta con `permitAll()` en la cadena de usuarios (`@Order(2)`). La cadena `X-API-Key` (`@Order(1)`) no cambia.
   * Lee el cuerpo crudo (`byte[]` → `String` UTF-8, sin deserializar) y exige `Stripe-Signature`. Si falta o es inválida, responde `400`.
   * Eventos atendidos:

     | Evento | Efecto |
     |---|---|
     | `checkout.session.completed` (con `payment_status=paid`) | Confirma el pago |
     | `checkout.session.async_payment_succeeded` | Confirma el pago |
     | `checkout.session.expired` | `PAGO` → `FALLIDO`, sin tocar el saldo |
     | `checkout.session.async_payment_failed` | `PAGO` → `FALLIDO`, sin tocar el saldo |
     | Cualquier otro tipo | `200 IGNORADO` |

   * **Idempotencia** en tres barreras:
     1. `EVENTO_PROCESADO` (un reenvío responde `200 DUPLICADO`).
     2. Transición atómica `PENDIENTE`→`COMPLETADO` bajo bloqueo.
     3. `MOVIMIENTO_MONEDERO.id_pago` único.
   * Si dos entregas simultáneas chocan en la PK de `EVENTO_PROCESADO`, la segunda se revierte y responde `DUPLICADO`.
6. **Pruebas:**
   * `StripePaymentAdapterTest`: firma real con HMAC calculado en la prueba (válida, inválida, alterada, vencida y ausente) y parámetros de la sesión. Sin red.
   * `StripePaymentsApiIntegrationTest`, con `PaymentGatewayPort` mockeado:
     * `401` sin JWT y `403` para roles que no son estudiante;
     * `400` sin firma o con firma inválida;
     * `PAGO` `PENDIENTE` sin abono al iniciar;
     * precio de membresía tomado del catálogo;
     * `completed` duplicado que abona una sola vez;
     * `expired` → `FALLIDO`;
     * monto que no cuadra → no se aplica;
     * membresía activada por webhook.

### Contratos

| Endpoint | Seguridad | Request | Respuesta |
|---|---|---|---|
| `POST /api/v1/payments/checkout/wallet` | JWT Auth0, rol `ESTUDIANTE` | `{ "amount": 250.00 }` | `201 { "checkoutUrl": "...", "sessionId": "cs_..." }` |
| `POST /api/v1/payments/checkout/membership` | JWT Auth0, rol `ESTUDIANTE` | `{ "membershipId": 3 }` | `201 { "checkoutUrl": "...", "sessionId": "cs_..." }` |
| `POST /api/v1/webhooks/stripe` | Público + `Stripe-Signature` | Evento de Stripe (cuerpo crudo) | `200 { "received": true, "outcome": "PROCESADO" \| "IGNORADO" \| "DUPLICADO" }`; `400` si la firma es inválida |

`GET /api/v1/finance/payments/{studentId}` incluye `status` y `currency` en cada pago.

## Fase 3: Consultas financieras del estudiante autenticado — implementada

**Objetivo:** que el frontend consulte saldo, movimientos, pagos, membresía vigente y catálogo sin conocer ni enviar `studentId`.

* **Identidad sin IDOR:** el estudiante se resuelve exclusivamente con el `sub` del JWT (`CurrentUser` → `FinanceAccessPolicy.currentStudentId`). Clase protegida con `@PreAuthorize("hasRole('ESTUDIANTE')")`. Usuario sin sincronizar, sin perfil `ESTUDIANTE` o con otro rol → `403` `ProblemDetail`.
* **Hexagonal:** `StudentFinanceController` → `WalletService.myWallet`, `PaymentService.myHistory`, `SubscriptionService.mine` → puertos existentes. `WalletMovement` expone `paymentId` (`MOVIMIENTO_MONEDERO.id_pago`). Ninguna entidad JPA sale del adaptador de persistencia.
* `GET /me/wallet` es de solo lectura: sin monedero devuelve saldo `0.00` y no lo crea.
* Suscripción activa = último `PAGO` `COMPLETADO` con membresía y `fecha ≤ ahora < fecha + duracion_dias`.
* Pruebas: `StudentFinanceMeApiIntegrationTest` (401 sin JWT, 403 para `TUTOR`/`ADMIN`/no sincronizado/sin perfil, 200 con datos reales y suscripción activa o vencida).

### Contratos

| Endpoint | Seguridad | Respuesta `200` |
|---|---|---|
| `GET /api/v1/finance/me/wallet` | JWT, rol `ESTUDIANTE` | `{ "balance": 250.00, "currency": "MXN", "movements": [{ "id": 1, "type": "ABONO", "amount": 250.00, "date": "...", "paymentId": 10 }] }` (más reciente primero; `paymentId` `null` en cargos) |
| `GET /api/v1/finance/me/payments` | JWT, rol `ESTUDIANTE` | `[{ "id": 10, "membershipId": null, "amount": 250.00, "method": "STRIPE", "paidAt": "...", "status": "COMPLETADO", "currency": "MXN" }]` (más reciente primero) |
| `GET /api/v1/finance/me/subscription` | JWT, rol `ESTUDIANTE` | `{ "active": true, "membershipId": 1, "membershipName": "...", "expiresAt": "..." }` o `{ "active": false, "membershipId": null, "membershipName": null, "expiresAt": null }` |
| `GET /api/v1/finance/memberships` | Cualquier JWT | `[{ "id": 1, "name": "...", "price": 200.00, "durationDays": 30 }]` |

### Criterio de aceptación (DoD)

* [ ] Migración `V3__stripe_payments.sql` aplicada y validada con Hibernate en MySQL 8.0 (pendiente: solo se validó sobre H2).
* [x] Los endpoints de checkout devuelven `checkoutUrl`/`sessionId` y dejan el `PAGO` en `PENDIENTE` sin alterar el saldo.
* [x] `checkout.session.completed` firmado pasa el pago a `COMPLETADO`, incrementa el saldo y deja trazabilidad en `MOVIMIENTO_MONEDERO.id_pago` (probado con el puerto mockeado; falta la prueba manual con Stripe CLI).
* [x] Un reenvío del mismo evento no duplica el saldo ni genera error 500.
* [x] La recarga simulada fue retirada.

## Fase 4: Verificación Integral y Preparación para AWS

**Objetivo:** Confirmar que el sistema completo funciona sobre MySQL real, resiste concurrencia básica y está listo para desplegarse en AWS (ECS / App Runner / EC2 + Amazon RDS).

### Tareas del agente

1. **Pruebas de integración contra MySQL real:**
   * Ejecutar una prueba de integración (con Testcontainers `mysql:8.0` o contra el contenedor local) que valide de principio a fin: Flyway `V1` → `V3`, `ddl-auto=validate`, y concurrencia en webhooks duplicados + movimientos simultáneos del monedero.
2. **Auditoría de configuración para AWS:**
   * Verificar que no exista ninguna referencia a `localhost`, contraseñas quemadas o perfiles de desarrollo activos por defecto en `application.properties`.
   * Confirmar que todas las variables requeridas estén listadas en `.env.example` agrupadas por bloque: Base de datos (RDS), Auth0 (Resource Server + Management API), Stripe, Integración Interna y Negocio. **Hecho:** agrupadas y sin valores secretos.
   * Exponer un endpoint de salud (`/actuator/health` si se agrega `spring-boot-starter-actuator`) para los *health checks* del balanceador en AWS.
3. **Actualización documental:**
   * Actualizar `README.md` con las instrucciones de arranque local usando Docker (MySQL 8), Auth0 y Stripe CLI. **Hecho.**
   * Actualizar `estadoactual.md` registrando las migraciones, pruebas en MySQL/JDK 21 y el nuevo estado de identidad y pagos.

### Criterio de aceptación (DoD)

* [ ] Suite completa en verde (unitarias + integración en MySQL 8.0 real + JDK 21).
* [ ] Repositorio libre de secretos y configuraciones locales hardcodeadas.
* [x] `.env.example` y `README.md` actualizados para el arranque local (falta la guía específica de despliegue en AWS).