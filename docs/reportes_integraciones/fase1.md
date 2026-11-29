# Fase 1 — Integración de Auth0 (`shared` e `identity`)

**Fecha:** 2026-11-28
**Punto de partida:** commit `8937c3a` (Fase 0).
**Alcance:** solo la Fase 1 de `docs/FLUJO_AGENTES_AUTH0_STRIPE.md`. No se tocó nada de Stripe ni de webhooks de pago.
**Resultado:** `./mvnw clean test` con JDK 21 → **138 pruebas, 0 fallos, 0 errores** (`BUILD SUCCESS`).
**Pendiente:** validar V2 y el arranque contra MySQL 8.0 real y contra el tenant real de Auth0 (ver §5).

## 1. Diseño en una línea por pieza

| Pieza | Decisión |
|---|---|
| Cadena interna `@Order(1)` | `InternalApiSecurityConfiguration` + `ServiceApiKeyFilter` **sin cambios** (cero líneas de diff en el módulo `integration`). Sigue acotada a `/api/v1/internal/**`. |
| Cadena de usuarios `@Order(2)` | `UserApiSecurityConfiguration`: `oauth2ResourceServer().jwt()`, `STATELESS`, CSRF desactivado, CORS para `CORS_ALLOWED_ORIGINS` (cabeceras `Authorization` y `Content-Type`), `@EnableMethodSecurity`. |
| Validación del JWT | Firma RS256 con el JWKS del tenant (`{issuer}.well-known/jwks.json`, descargado con el primer token, no al arrancar). Se validan `exp`/`nbf`, el **issuer exacto** y que el **audience** contenga `AUTH0_AUDIENCE` (`Auth0JwtSupport.validator`). |
| Roles | `JwtAuthenticationConverter` que convierte el claim `https://api.iatutoredu.com/roles` en `ROLE_ESTUDIANTE`, `ROLE_TUTOR`, `ROLE_ASESOR_ACADEMICO` y `ROLE_ADMIN`. El principal es el `sub`. |
| Usuario local | `AuthenticatedUserFilter` (dentro de la cadena de usuarios) resuelve `auth0_sub` → `id_usuario` mediante el puerto `AuthenticatedUserLookup` (definido en `shared`, implementado en `identity`) y lo adjunta al token. Así `CurrentUser.from(...)` sigue funcionando igual en academic, crm, finance y operations, **sin cambiar código de esos módulos**. Si el usuario no está sincronizado, esos endpoints responden 403. |
| Rol de asesor | `CurrentUser.ADVISOR` pasa de `"ASESOR"` a `"ASESOR_ACADEMICO"` (nombre del rol en Auth0). Los módulos usan la constante, así que no hubo que tocarlos. |
| JWT local | **Retirado**: `JwtConfiguration` (decoder/encoder HS256), `JwtTokenAdapter`, `BCryptPasswordHasher`, `/api/v1/auth/login`, `/api/v1/auth/register` y `JWT_SECRET`. Entraban en conflicto con el decoder de Auth0 (los tokens HS256 que emitían ya no serían aceptados). |
| Management API | Puerto `IdentityProviderPort` y adaptador `Auth0ManagementAdapter` (`identity/adapter/out/auth0`, con `RestClient`): token M2M en caché, `POST /api/v2/users`, búsqueda del rol por nombre, `POST /api/v2/users/{id}/roles` y `POST /api/v2/tickets/password-change`. Timeouts de 5 s de conexión y 10 s de lectura. No registra secretos ni tokens. |

## 2. Archivos creados, modificados y eliminados

### Creados
- `src/main/resources/db/migration/V2__auth0_identity.sql`
- `shared/security/`: `UserApiSecurityConfiguration`, `Auth0JwtSupport`, `Auth0Claims`, `AuthenticatedUserFilter`, `AuthenticatedUserLookup`, `LocalUserReference`
- `identity/domain/`: `StaffRole`, `StaffAccount`
- `identity/application/`: `UserSyncService`, `StaffProvisioningService`, `UserProfileService`, `IdentityClaims`, `IdentityText`; `port/out/IdentityProviderPort`
- `identity/adapter/in/web/`: `UserController` (`POST /users/me/sync`, `GET /users/{id}`), `JwtIdentityClaimsMapper`, `SyncUserResponse`, `StaffRegistrationRequest`, `StaffUserResponse`
- `identity/adapter/out/auth0/Auth0ManagementAdapter`
- `identity/adapter/out/persistence/`: `AcademicAdvisorJpaRepository`, `IdentityAuthenticatedUserLookup`
- Pruebas: `support/TestJwt`, `identity/UserSyncApiIntegrationTest` (10), `identity/StaffProvisioningApiIntegrationTest` (6), `identity/adapter/out/auth0/Auth0ManagementAdapterTest` (6), `shared/security/Auth0JwtSupportTest` (8)

### Modificados
- `src/main/resources/application.properties`: se quita `app.security.jwt.*` y se agregan `app.security.auth0.*` (issuer, audience, namespace de claims), `app.security.cors.allowed-origins` y `app.auth0.management.*`. Valores por defecto: los pedidos (issuer `https://dev-6uiton058obgdwka.us.auth0.com/`, audience `https://api.iatutoredu.com`, CORS `http://localhost:4200`). Las credenciales M2M no tienen valor por defecto.
- `.env.example`: se elimina `JWT_SECRET`; se agregan `AUTH0_ISSUER_URI`, `AUTH0_AUDIENCE`, `AUTH0_CLAIMS_NAMESPACE`, `CORS_ALLOWED_ORIGINS`, `AUTH0_MGMT_DOMAIN`, `AUTH0_MGMT_CLIENT_ID`, `AUTH0_MGMT_CLIENT_SECRET` (vacías), `AUTH0_MGMT_CONNECTION` y `AUTH0_PASSWORD_TICKET_TTL_SECONDS`.
- `shared/security/CurrentUser`: obtiene el id del usuario local adjunto (antes `Integer.valueOf(sub)`); `ADVISOR = "ASESOR_ACADEMICO"`.
- `identity`: `UserEntity` (`auth0_sub`, `contrasena_hash` nullable), `UserJpaRepository` (búsqueda por `auth0_sub`), `RoleEntity` (`nombre` único), `AcademicAdvisorEntity` (constructor), `IdentityPersistenceAdapter`, `IdentityPort`, `Account` (sin hash; con `auth0Sub`), `StaffController` (tutores y asesores con `@PreAuthorize("hasRole('ADMIN')")`), `RoleBootstrap` (`ASESOR` → `ASESOR_ACADEMICO`).
- `src/test/resources/application.properties`: propiedades de Auth0 de prueba (dominios `.invalid`, sin credenciales).
- Pruebas de academic, crm, finance, operations e integration: **solo sus helpers de autenticación** (la guía lo permite por el cambio de JWT):
  - `staff(userId, rol)` ahora delega en `TestJwt.user`.
  - `'ASESOR'` pasa a `'ASESOR_ACADEMICO'`.
  - El alta de estudiantes usa `POST /users/me/sync` en lugar de `/auth/register`.
  - Operations crea el tutor por JDBC, porque el alta por API ahora pasa por Auth0.
  - Integration fija por JDBC el nombre y el programa que verifica el API interno.
  - Las aserciones de negocio no cambian.

### Eliminados (flujo de JWT local retirado, según lo indicado)
`JwtConfiguration`, `JwtTokenAdapter`, `BCryptPasswordHasher`, `AccessTokenIssuer`, `PasswordHasher`, `AuthService`, `AuthController`, `AuthResponse`, `LoginRequest`, `RegisterRequest`, `TutorRegistrationRequest`, `TutorResponse`, `TutorAccount` y la prueba `AuthApiIntegrationTest` (probaba el login local). Las eliminaciones **no están en el índice de git**: quedan para tu commit manual.

`pom.xml` no cambia: `spring-boot-starter-oauth2-resource-server` ya estaba.

## 3. Contenido de `V2__auth0_identity.sql`

```sql
-- 1. USUARIO: vinculo con Auth0 (claim sub) y contrasena local opcional.
ALTER TABLE USUARIO
    ADD COLUMN auth0_sub VARCHAR(128) NULL AFTER id_rol,
    ADD CONSTRAINT uk_usuario_auth0_sub UNIQUE (auth0_sub),
    MODIFY COLUMN contrasena_hash VARCHAR(255) NULL;

-- 2. ROL: el rol de asesor se llama igual que en Auth0 (renombra el valor que sembraba RoleBootstrap).
UPDATE ROL SET nombre = 'ASESOR_ACADEMICO' WHERE nombre = 'ASESOR';

-- 3. ROL.nombre unico: requisito para que INSERT IGNORE sea idempotente.
ALTER TABLE ROL ADD CONSTRAINT uk_rol_nombre UNIQUE (nombre);

-- 4. Roles base (idempotente).
INSERT IGNORE INTO ROL (nombre) VALUES
    ('ESTUDIANTE'), ('TUTOR'), ('ASESOR_ACADEMICO'), ('ADMIN');
```

Dos agregados respecto a lo pedido, con su motivo:
- **`UNIQUE (nombre)` en `ROL`:** sin una llave única, `INSERT IGNORE` no ignora nada y duplicaría los roles que `RoleBootstrap` ya hubiera sembrado. Además `findByName` fallaría con resultados duplicados.
- **`UPDATE ... 'ASESOR'`:** si ya arrancaste la app sobre V1, `RoleBootstrap` dejó el rol `ASESOR`. El `UPDATE` lo convierte en `ASESOR_ACADEMICO` en lugar de dejar dos roles de asesor.

## 4. Contratos expuestos

**`POST /api/v1/users/me/sync`** (cualquier JWT válido; idempotente) → `200`
```json
{ "isNewStudent": true, "userId": 12, "name": "Ana", "email": "ana@correo.com", "role": "ESTUDIANTE" }
```

| Caso | Resultado |
|---|---|
| Ya vinculado por `auth0_sub` | `isNewStudent: false` |
| Nuevo `ESTUDIANTE` | Crea `USUARIO` + `ESTUDIANTE`; `isNewStudent: true` |
| `ADMIN` pre-creado | Crea su `USUARIO` vinculado |
| Cuenta previa con el mismo correo y sin `auth0_sub` | Se vincula **solo si `email_verified` es verdadero**; si no, `409` (evita apropiarse de una cuenta ajena registrando su correo en Auth0) |
| `TUTOR` / `ASESOR_ACADEMICO` sin alta previa | `403` |
| Token sin rol reconocido | `403` |

- Claims leídos: `email`, `email_verified` y `name`, en su forma estándar o con el prefijo `https://api.iatutoredu.com/`.
- Si el token no trae correo, se usa `<sub saneado>@sin-correo.invalid`, porque `correo` es NOT NULL y UNIQUE.
- Si dos sincronizaciones simultáneas chocan por la restricción única, se resuelve releyendo el registro.

**`POST /api/v1/users/tutors`** y **`POST /api/v1/users/advisors`** (`@PreAuthorize("hasRole('ADMIN')")`)
- Petición: `{ "name": "...", "email": "..." }` (`@NotBlank`, `@Email`, máximo 120 y 150 caracteres) → `201`:
```json
{ "userId": 30, "profileId": 7, "name": "...", "email": "...", "role": "TUTOR", "passwordSetupUrl": "https://.../lo/reset?ticket=..." }
```
- `profileId` es `id_tutor` o `id_asesor`; `passwordSetupUrl` es el ticket de Auth0 que el ADMIN entrega al usuario.
- Errores:
  - `400`: datos inválidos.
  - `401`: sin token.
  - `403`: el rol no es ADMIN.
  - `409`: el correo ya existe, local o en Auth0.
  - `502`: Auth0 falló.
  - `503`: credenciales M2M ausentes.

## 5. Resultado de pruebas y lo que queda pendiente

`./mvnw clean test` (Oracle JDK 21.0.12.1, Maven 3.10.0): **Tests run: 138, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS.**

Cobertura de lo pedido:
- **401 sin token:** `/users/me/sync`, `/users/tutors`, `/users/advisors`. También un Bearer malformado devuelve 401.
- **403 con rol incorrecto:** `ESTUDIANTE`, `TUTOR` y `ASESOR_ACADEMICO` en `/users/tutors` y `/users/advisors`. En esos casos el mock confirma que nunca se llama a Auth0.
- **Sincronización idempotente:** `isNewStudent` es `true` la primera vez y `false` la segunda; queda un solo `USUARIO` y un solo `ESTUDIANTE`, y `contrasena_hash` es NULL.
- **`X-API-Key` intacta** (`IntegrationApiIntegrationTest`, sin cambios en su lógica):
  - 401 sin clave, con clave incorrecta y con un Bearer de usuario.
  - 403 con un usuario autenticado sin rol de servicio.
  - 200 con la clave válida.
- **Alta de tutor y asesor con el puerto mockeado:** persiste `USUARIO` (con `auth0_sub` y sin contraseña) y su `TUTOR` o `ASESOR_ACADEMICO`. Después ese usuario se autentica con su `sub` y se resuelve a su id local.
- **Adicionales:**
  - Validador de JWT: rechaza audience incorrecto o ausente, issuer incorrecto y token expirado.
  - Mapeo de roles.
  - Preflight CORS: acepta el origen permitido y rechaza los ajenos.
  - Vinculación de cuentas previas solo con correo verificado.
  - Adaptador de Management API contra un servidor HTTP simulado: flujo completo, caché del token, 409 y 502.

**No verificado (requiere entorno real):**
1. **V2 contra MySQL 8.0.** Las pruebas usan H2 con el esquema generado desde las entidades y Flyway desactivado. La sintaxis de V2 es MySQL estándar, pero no se ejecutó. Además, la Fase 0 sigue sin acreditar el arranque real con V1.
2. **Tokens reales de Auth0** (firma JWKS, issuer y audience del tenant) y **llamadas reales a la Management API**.

## 6. Decisiones que conviene revisar en la auditoría

1. **Valor provisional `POR_DEFINIR`** en `ESTUDIANTE.programa_academico`, `TUTOR.especialidad` y `ASESOR_ACADEMICO.region_asignada`. Son columnas NOT NULL que ni el JWT ni el contrato `{name, email}` aportan. Opciones: dejarlo así y completarlo en un flujo posterior, hacer las columnas nullable en una migración, o ampliar el contrato con campos opcionales.
2. **Scope de la app M2M:** la guía lista `update:roles`, pero, hasta donde sé, asignar roles a un usuario (`POST /api/v2/users/{id}/roles`) requiere **`create:role_members`**. Confírmalo en tu tenant. Si falta, el alta devolverá 502 y dejará al usuario creado en Auth0 sin rol.
3. **Usuarios huérfanos en Auth0:** si falla la asignación de rol, el ticket o el guardado local después de crear la cuenta en Auth0, la cuenta queda en Auth0 y se registra un `ERROR` en el log con su `user_id`. No se compensa automáticamente porque eso requeriría el scope `delete:users`, que no está en la lista.
4. **Usuario no sincronizado:** todo endpoint que usa `CurrentUser` responde 403 hasta llamar a `/users/me/sync`. El frontend debe sincronizar justo después del login.
5. **Pruebas:** `TestJwt.LookupConfiguration` (solo en `src/test`) resuelve los `sub` con prefijo `test-user|<id>` directamente al id. Así las pruebas de los demás módulos conservan sus usuarios ficticios. La búsqueda real por `auth0_sub` se prueba en `UserSyncApiIntegrationTest` y `StaffProvisioningApiIntegrationTest`.
6. **Documentación desactualizada fuera de alcance:** `README.md`, `docs/pruebas/PRUEBAS_INSOMNIA.md`, `docs/analisis/estadoactual.md` y `docs/analisis/FLUJO_TRABAJO.md` todavía describen `/auth/login`, `/auth/register` o `JWT_SECRET`. Su actualización corresponde a la Fase 3 del plan.
7. `src/main/resources/db/migration/script.sql` (tu `CREATE DATABASE`, incluido en el commit de Fase 0) está dentro de la carpeta de migraciones. Flyway lo ignora porque no sigue el patrón `V<n>__`, pero conviene sacarlo de ahí.
