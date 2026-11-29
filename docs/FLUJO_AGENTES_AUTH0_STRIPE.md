# Flujo de Trabajo para Agentes de Código: Acondicionamiento, Auth0 y Stripe

**Proyecto:** iaTutorEDU (Backend Administrativo)

**Arquitectura:** Monolito modular Spring Boot (Arquitectura Hexagonal)

**Base de datos objetivo:** MySQL 8.0.16+ (compatible con AWS RDS for MySQL)

**Contexto:** Transición de prototipo local a prototipo operativo (sin datos en producción).

## 0. Reglas Globales para los Agentes (Guardrails)

Todo agente que ejecute una fase de este plan **debe cumplir estrictamente** las siguientes reglas:

1. **Respetar la arquitectura hexagonal:** No mezclar lógica de negocio en controladores (`adapter/in/web`) ni dependencias de frameworks/SDKs (Stripe, Auth0) dentro de `domain` o `application`. Toda comunicación externa debe pasar por puertos de salida y sus adaptadores (`adapter/out`).
2. **Cero secretos en el repositorio:** Todas las credenciales, llaves y URLs de terceros deben inyectarse mediante variables de entorno en `application.yml` (ej. `${STRIPE_SECRET_KEY}`, `${AUTH0_MGMT_CLIENT_SECRET}`). Nunca quemar valores reales ni de prueba en archivos versionados.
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
   * Configurar Flyway en `application.yml` manteniendo `spring.jpa.hibernate.ddl-auto=validate` y `spring.sql.init.mode=never`.
   * Desactivar Flyway únicamente en el perfil de pruebas H2 si las pruebas unitarias siguen usando generación de esquema en memoria, o habilitarlo con compatibilidad adecuada.
3. **Validación de arranque real (MySQL + JDK 21):**
   * Arrancar la aplicación contra el contenedor de MySQL 8.0 usando JDK 21.
   * Corregir cualquier discrepancia entre las entidades JPA y el DDL oficial que falle bajo `ddl-auto=validate` (tipos de datos, longitudes, enums, restricciones `CHECK`).
4. **Saneamiento de configuración:**
   * Revisar `application.yml` y limpiar configuraciones locales residuales.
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
* Crear una aplicación **Machine to Machine (M2M)** en Auth0 autorizada para la **Auth0 Management API** con únicamente los scopes: `create:users`, `read:roles`, `update:roles` y `create:user_tickets`.
* Proveer al entorno local: `AUTH0_ISSUER_URI`, `AUTH0_AUDIENCE`, `AUTH0_MGMT_DOMAIN`, `AUTH0_MGMT_CLIENT_ID` y `AUTH0_MGMT_CLIENT_SECRET`.

### Tareas del agente

1. **Migración de base de datos (`V2__auth0_identity.sql`):**
   * Agregar columna `auth0_sub VARCHAR(128) UNIQUE` a la tabla `USUARIO`.
   * Modificar la columna de contraseña en `USUARIO` para que sea `NULL` (ya no se gestionan contraseñas locales).
   * Actualizar la entidad JPA `Usuario` y sus repositorios para soportar búsqueda por `auth0_sub`.
2. **Configuración de Seguridad (`shared`):**
   * Configurar `spring.security.oauth2.resourceserver.jwt.issuer-uri=${AUTH0_ISSUER_URI}` y validación del claim `aud` contra `${AUTH0_AUDIENCE}`.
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

## Fase 2: Integración de Stripe (`finance` e `integration`)

**Objetivo:** Reemplazar las recargas simuladas del monedero por cobros reales mediante Stripe (`PaymentIntent` + Webhooks), manteniendo intacto el resto del flujo de membresías y reservas.

> **Alcance acotado para prototipo operativo:** Stripe gestiona únicamente **recargas al monedero**. La compra de membresías y el cobro de tutorías continúan consumiendo el saldo del monedero como ya está implementado. Cancelaciones y reembolsos automáticos quedan fuera de esta fase.

### Prerrequisito manual (Humano — antes de correr al agente)

* Activar cuenta Stripe en **Modo Test**.
* Obtener `STRIPE_SECRET_KEY` (`sk_test_...`) y `STRIPE_WEBHOOK_SECRET` (`whsec_...`).
* Instalar Stripe CLI en local para pruebas de webhook (`stripe listen --forward-to localhost:8080/api/v1/webhooks/stripe`).

### Tareas del agente

1. **Dependencia y configuración:**
   * Agregar el SDK oficial `com.stripe:stripe-java` en `pom.xml`.
   * Configurar `${STRIPE_SECRET_KEY}` y `${STRIPE_WEBHOOK_SECRET}` en `application.yml` y documentarlas en `.env.example`.
2. **Migración de base de datos (`V3__stripe_finance.sql`):**
   * Agregar `stripe_customer_id VARCHAR(128) UNIQUE NULL` en `ESTUDIANTE` (o `USUARIO`).
   * En `PAGO`: agregar `stripe_payment_intent_id VARCHAR(128) UNIQUE NULL` y columna `estado` (`PENDIENTE`, `COMPLETADO`, `FALLIDO`, `REEMBOLSADO`) con su restricción `CHECK`.
   * En `MOVIMIENTO_MONEDERO`: agregar columna opcional `pago_id` (FK a `PAGO`) para trazabilidad entre el abono y el pago de Stripe.
3. **Flujo asíncrono de recarga en `finance` (`domain` y `application`):**
   * Modificar el caso de uso de recarga al monedero para operar en dos pasos:
     1. **Inicio de recarga:** Crea el `PaymentIntent` a través del puerto de salida, registra el `PAGO` en estado `PENDIENTE` y devuelve `{ paymentId, clientSecret, status }` al frontend. **No abona saldo en este paso.**
     2. **Confirmación de recarga:** Caso de uso invocado exclusivamente por el webhook cuando el pago se confirma; cambia `PAGO` a `COMPLETADO`, bloquea la fila del `MONEDERO`, incrementa el saldo y registra el `MOVIMIENTO_MONEDERO` enlazado al `pago_id`.
   * Manejar el caso de fallo actualizando `PAGO` a `FALLIDO` sin tocar el saldo.
4. **Adaptador de salida Stripe (`finance/adapter/out`):**
   * Implementar el puerto de pasarela de pagos usando `stripe-java`: crear/recuperar `Customer` en Stripe y crear el `PaymentIntent` en la moneda configurada, enviando `studentId` y `pagoId` en `metadata`.
5. **Controlador de Webhooks (`finance/adapter/in/web`):**
   * Exponer `POST /api/v1/webhooks/stripe` y permitir acceso público en Spring Security (sin JWT).
   * Leer el cuerpo crudo (*raw body*) y validar estrictamente la firma usando `Webhook.constructEvent(payload, sigHeader, webhookSecret)`. Rechazar con `400 Bad Request` si la firma falla.
   * Garantizar **idempotencia**: registrar el `event.getId()` de Stripe en `EVENTO_PROCESADO` (o validar transición de estado atómica) para que reintentos duplicados de Stripe nunca abonen saldo dos veces.
   * Atender `payment_intent.succeeded` y `payment_intent.payment_failed`.
6. **Pruebas:**
   * Pruebas unitarias y de integración MockMvc mockeando el adaptador de Stripe.
   * Pruebas específicas del webhook: firma inválida (`400`), pago exitoso (abona saldo y marca `COMPLETADO`), pago fallido (marca `FALLIDO` sin abono) y **webhook duplicado** (verifica que el saldo solo se suma una vez).

### Criterio de aceptación (DoD)

* [ ] Migración `V3__stripe_finance.sql` aplicada y validada con Hibernate en MySQL 8.0.
* [ ] El endpoint de recarga devuelve `clientSecret` y deja el pago en `PENDIENTE` sin alterar el saldo.
* [ ] Al simular `payment_intent.succeeded` con Stripe CLI, el pago pasa a `COMPLETADO`, el saldo se incrementa y existe trazabilidad en `MOVIMIENTO_MONEDERO`.
* [ ] Un reenvío del mismo evento de webhook no duplica el saldo ni genera error 500.

## Fase 3: Verificación Integral y Preparación para AWS

**Objetivo:** Confirmar que el sistema completo funciona sobre MySQL real, resiste concurrencia básica y está listo para desplegarse en AWS (ECS / App Runner / EC2 + Amazon RDS).

### Tareas del agente

1. **Pruebas de integración contra MySQL real:**
   * Ejecutar una prueba de integración (con Testcontainers `mysql:8.0` o contra el contenedor local) que valide de principio a fin: Flyway `V1` → `V3`, `ddl-auto=validate`, y concurrencia en webhooks duplicados + movimientos simultáneos del monedero.
2. **Auditoría de configuración para AWS:**
   * Verificar que no exista ninguna referencia a `localhost`, contraseñas quemadas o perfiles de desarrollo activos por defecto en `application.yml`.
   * Confirmar que todas las variables requeridas estén listadas en `.env.example` agrupadas por bloque: Base de datos (RDS), Auth0 (Resource Server + Management API), Stripe, Integración Interna y Negocio.
   * Exponer un endpoint de salud (`/actuator/health` si se agrega `spring-boot-starter-actuator`) para los *health checks* del balanceador en AWS.
3. **Actualización documental:**
   * Actualizar `README.md` con las instrucciones de arranque local usando Docker (MySQL 8), Auth0 y Stripe CLI.
   * Actualizar `estadoactual.md` registrando las migraciones, pruebas en MySQL/JDK 21 y el nuevo estado de identidad y pagos.

### Criterio de aceptación (DoD)

* [ ] Suite completa en verde (unitarias + integración en MySQL 8.0 real + JDK 21).
* [ ] Repositorio libre de secretos y configuraciones locales hardcodeadas.
* [ ] `.env.example` y `README.md` actualizados y listos para despliegue en AWS.