# Gestión administrativa de usuarios — `/api/v1/admin/users`

**Fecha:** 2026-12-30
**Resultado:** `./mvnw clean test` con JDK 21.0.12.1 → **190 pruebas, 0 fallos, 0 errores, 0 omitidas** (27 nuevas).

## 1. Decisiones

- **Orden de escritura:** primero Auth0, después MySQL. Si MySQL falla, se intenta revertir Auth0; si tampoco se puede, se registra un error para revisión manual.
- **Cambio de rol:** quita en Auth0 los demás roles del sistema (`ESTUDIANTE`, `TUTOR`, `ASESOR_ACADEMICO`, `ADMIN`) y asigna el nuevo. No toca otros roles del tenant. Si la asignación falla, intenta restituir el anterior.
- **Perfiles:** el perfil destino se crea si falta, con `POR_DEFINIR` en su columna obligatoria. Los perfiles previos nunca se eliminan.
- **Auto-protección:** un ADMIN no puede bloquearse ni cambiar su propio rol (**409**).
- **Estado:** `V4__admin_user_status.sql` agrega `USUARIO.activo` (`DEFAULT TRUE`).
- **Sin `DELETE`:** responde 405.
- **Scopes nuevos de la app M2M:** `read:users`, `update:users` y `delete:role_members`.

## 2. Contratos

Rol `ADMIN` en todos. `UserDetail` es la respuesta de detalle, edición, estado y rol:

```json
{"userId": 12, "name": "Ana López", "email": "ana@example.com", "role": "TUTOR", "active": true,
 "studentId": null, "tutorId": 4, "advisorId": null}
```

| Método y ruta | Request | Response |
|---|---|---|
| `GET /?role=&active=&q=&page=0&size=20` | — | 200 `{"content": [{"userId", "name", "email", "role", "active"}], "page": 0, "size": 20, "totalElements": 1, "totalPages": 1}` |
| `GET /{id}` | — | 200 `UserDetail` |
| `POST /` | `{"name", "email", "role": "TUTOR" \| "ASESOR_ACADEMICO" \| "ADMIN"}` | 201 `{"user": UserDetail, "passwordSetupUrl": "https://..."}` |
| `PATCH /{id}` | `{"name"?, "email"?}` (al menos uno) | 200 `UserDetail` |
| `PATCH /{id}/status` | `{"active": true \| false}` | 200 `UserDetail` |
| `PATCH /{id}/role` | `{"role": "ESTUDIANTE" \| "TUTOR" \| "ASESOR_ACADEMICO" \| "ADMIN"}` | 200 `UserDetail` |
| `POST /{id}/password-reset` | sin cuerpo | 200 `{"passwordResetUrl": "https://..."}` |

`size` admite de 1 a 100. El listado se ordena por `userId`.

**Errores** (`application/problem+json`): 400 datos inválidos · 401 sin token · 403 sin rol ADMIN o ADMIN sin sincronizar (estado y rol) · 404 usuario inexistente · 409 correo en uso, auto-bloqueo, auto-cambio de rol, cuenta sin vincular a Auth0 o edición no permitida por Auth0 · 502/503 fallo o falta de configuración de Auth0.

## 3. Limitaciones

- El bloqueo y el cambio de rol se aplican al emitir el siguiente token: un access token ya emitido conserva acceso y roles hasta que expira. El backend no consulta `activo` en cada petición.
- Tras un cambio de rol, `/users/me/sync` y el detalle pueden devolver varios ids de perfil. El frontend debe decidir por `role`.
- Las cuentas de proveedores sociales (p. ej. Google) pueden no admitir edición de correo ni restablecimiento de contraseña en Auth0.
- `V4` no se ha ejecutado contra MySQL real, ni el adaptador contra un tenant real: las pruebas usan H2 y un servidor HTTP simulado.
