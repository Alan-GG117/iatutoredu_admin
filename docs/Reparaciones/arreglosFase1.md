# Arreglos Fase 1 — Diagnóstico de fallo en el arranque

**Fecha:** 11-nov-2026  
**Alcance:** diagnóstico del fallo de arranque del microservicio administrativo tras la implementación de la Fase 1 (identidad). No se modificó ningún archivo del proyecto durante el diagnóstico.

## 1. Síntoma

Al ejecutar la aplicación (`mvnw spring-boot:run` o la configuración `IatutoreduadminApplication` de IntelliJ) el contexto de Spring no termina de inicializarse:

```
HHH100046: Could not obtain connection to query JDBC database metadata
Caused by: java.sql.SQLException: Access denied for user '${DB_USERNAME}'@'localhost' (using password: YES)
...
Failed to initialize JPA EntityManagerFactory: Unable to determine Dialect without JDBC metadata
...
Error creating bean with name 'entityManagerFactory'
Application run failed
```

## 2. Causa raíz (verificada)

Las variables de entorno requeridas por `src/main/resources/application.properties` no están definidas en el entorno de ejecución: ni en el shell ni en la configuración de ejecución de IntelliJ (`.idea/workspace.xml`, que no declara variables).

Propiedades afectadas, sin valor por defecto:

```properties
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
app.security.jwt.secret=${JWT_SECRET}
```

Al no existir las variables, el marcador no se resuelve y se envía **literalmente** a MySQL: el usuario de conexión es la cadena `${DB_USERNAME}`, por lo que el servidor rechaza la autenticación.

### Cadena de fallos

1. MySQL rechaza la conexión por credenciales inválidas (`Access denied`).
2. Hibernate no puede leer los metadatos JDBC.
3. Sin metadatos no puede determinar el dialecto (`Unable to determine Dialect without JDBC metadata`).
4. Falla la creación del bean `entityManagerFactory` y el arranque se aborta.

> El mensaje sobre el dialecto es una **consecuencia** del fallo de conexión, no la causa. No es necesario configurar `hibernate.dialect`.

## 3. Fallo secundario esperado (deducido del código, no observado)

`JWT_SECRET` tampoco está definida. `shared/security/JwtConfiguration.jwtSecretKey` la obtiene con `@Value("${app.security.jwt.secret}")`:

- Si la variable no existe, el arranque fallará al resolver el marcador.
- Si existe pero mide menos de 32 bytes UTF-8, se lanzará `IllegalStateException("JWT_SECRET must contain at least 32 UTF-8 bytes.")`.

Por lo tanto, corregir solo las credenciales de base de datos no es suficiente para arrancar.

## 4. Elementos descartados

| Elemento | Resultado |
|---|---|
| Compilación (`mvnw compile`) | Correcta, sin errores. |
| Servidor MySQL en `localhost:3306` | Activo: respondió con rechazo de credenciales, no con error de conexión. |
| Mapeos JPA de identidad (`ROL`, `USUARIO`, `ESTUDIANTE`, `TUTOR`, `ASESOR_ACADEMICO`) | Tablas y columnas coinciden con `docs/database/schema.sql`; no se esperan errores de `ddl-auto=validate` en este módulo. |

## 5. Punto no verificado

Sin credenciales válidas no fue posible confirmar que la base `iatutoredu_db` exista con el esquema cargado. La aplicación no lo crea (`spring.sql.init.mode=never`). Si el DDL no se ha aplicado, una vez resuelta la conexión el siguiente fallo será de validación del esquema por tablas inexistentes.

> Recordatorio: `schema.sql` es destructivo (elimina y recrea todas las tablas). Aplicarlo solo sobre una base desechable.

## 6. Acciones requeridas para arrancar

1. Definir las variables de entorno en la configuración de ejecución de IntelliJ (*Edit Configurations → Environment variables*) o en la terminal antes de ejecutar `mvnw`:
   - `DB_USERNAME`: usuario de MySQL con permisos sobre `iatutoredu_db`.
   - `DB_PASSWORD`: contraseña de ese usuario.
   - `JWT_SECRET`: secreto aleatorio de **al menos 32 bytes**.
   - Opcionales: `DB_URL` (por defecto `jdbc:mysql://localhost:3306/iatutoredu_db`), `JWT_EXPIRATION_SECONDS` (por defecto 1800), `SERVER_PORT` (por defecto 8080).
2. Verificar que el esquema de `docs/database/schema.sql` esté aplicado en `iatutoredu_db`.
3. No registrar credenciales ni secretos en el repositorio (`AGENTS.md`, sección Calidad).

## 7. Corrección aplicada: emisión de JWT (11-nov-2026)

**Síntoma:** con la aplicación ya conectada, `POST /api/v1/auth/register` y `POST /api/v1/auth/login` respondían siempre 500 (`JwtEncodingException: Failed to select a JWK signing key`). Se detectó al escribir las pruebas de integración de la Fase 2.

**Causa:** `identity/adapter/out/security/JwtTokenAdapter` codificaba el token con `JwtEncoderParameters.from(claims)`, sin cabecera. `NimbusJwtEncoder` asume entonces RS256 y no encuentra una clave compatible con el secreto HMAC configurado en `JwtConfiguration`. Se reprodujo de forma aislada: falla sin cabecera y funciona con cabecera HS256.

**Corrección (autorizada por el usuario):** se declara el algoritmo explícitamente, coherente con el decodificador que ya exigía HS256:

```java
JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
encoder.encode(JwtEncoderParameters.from(header, claims));
```

**Verificación:** `AuthApiIntegrationTest` registra un estudiante, inicia sesión y usa el token emitido contra un endpoint protegido. Pasa junto con el resto de la suite.
