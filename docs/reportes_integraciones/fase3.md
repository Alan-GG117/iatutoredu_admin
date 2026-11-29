# Fase 3 — Endpoints de consulta financiera del estudiante autenticado

**Fecha:** 2026-11-28
**Punto de partida:** commit `e0117e5` (Fase 2: Stripe).
**Resultado:** `./mvnw clean test` con JDK 21.0.12.1 → **162 pruebas, 0 fallos, 0 errores, 0 omitidas** (`BUILD SUCCESS`, 31 s). 7 de ellas son nuevas (`StudentFinanceMeApiIntegrationTest`).

## 1. Decisiones

- **Identidad sin IDOR:** los endpoints `/me/*` no reciben `studentId`. El estudiante sale de `CurrentUser.from(authentication)`, es decir, del `sub` del JWT resuelto a `USUARIO.id_usuario` por `AuthenticatedUserFilter`, y después de `FinanceAccessPolicy.currentStudentId` (`ESTUDIANTE.id_usuario`).
- **Rol:** `@PreAuthorize("hasRole('ESTUDIANTE')")` a nivel de clase, más la verificación de rol y perfil en `currentStudentId`.
- **Errores:** sin rol, usuario sin sincronizar o sin fila en `ESTUDIANTE` → **403** `application/problem+json` (lo atiende `GlobalExceptionHandler`). Sin JWT → **401**.
- **Hexagonal:** controlador → servicios de aplicación (`WalletService`, `PaymentService`, `SubscriptionService`) → puertos existentes (`WalletPort`, `PaymentPort`, `MembershipPort`). No se agregaron métodos a los puertos. El único cambio en el dominio fue agregar `paymentId` a `WalletMovement`. Ninguna entidad JPA llega al controlador.
- **`GET /me/wallet` es de solo lectura:** si el estudiante aún no tiene monedero devuelve saldo `0.00` con lista vacía y **no lo crea** (el endpoint existente `/wallet/{studentId}` sí lo crea).
- **Suscripción:** se toma el último `PAGO` `COMPLETADO` con membresía; está activa si `fecha ≤ ahora < fecha + duracion_dias`. Si no hay ninguna activa (nunca compró o ya venció), `membershipId`, `membershipName` y `expiresAt` van en `null`.
- **Catálogo:** `GET /api/v1/finance/memberships` **ya existía** (`MembershipController.list`) con el contrato pedido y abierto a cualquier JWT. No se modificó; solo se agregaron pruebas.
- **Sin cambios:** checkout de Stripe, webhook, endpoints existentes de finanzas y las dos cadenas de seguridad (`@Order(1)` X-API-Key y `@Order(2)` Auth0).

## 2. Archivos

### Creados
- `src/main/java/com/creactiva/iatutoreduadmin/finance/adapter/in/web/StudentFinanceController.java`
- `src/test/java/com/creactiva/iatutoreduadmin/finance/StudentFinanceMeApiIntegrationTest.java`
- `docs/reportes_integraciones/fase3.md`

### Modificados
- `finance/domain/WalletMovement.java`: nuevo componente `paymentId` (`MOVIMIENTO_MONEDERO.id_pago`).
- `finance/adapter/out/persistence/FinancePersistenceAdapter.java`: `toMovement` mapea `paymentId`.
- `finance/application/WalletService.java`: `myWallet(CurrentUser)`.
- `finance/application/PaymentService.java`: `myHistory(CurrentUser)`.
- `finance/application/SubscriptionService.java`: `mine(CurrentUser)`.
- `finance/adapter/in/web/FinanceResponses.java`: `MyWalletResponse`, `MyMovementResponse` y `MySubscriptionResponse`.

## 3. Contratos JSON

Fechas en `LocalDateTime` ISO-8601 (`yyyy-MM-ddTHH:mm:ss[.ffffff]`). Montos numéricos con 2 decimales.

### `GET /api/v1/finance/me/wallet` — rol `ESTUDIANTE`
Movimientos del más reciente al más antiguo. `paymentId` va en `null` en los cargos.
```json
{
  "balance": 50.00,
  "currency": "MXN",
  "movements": [
    { "id": 2, "type": "CARGO", "amount": 200.00, "date": "2026-11-28T21:40:02.123", "paymentId": null },
    { "id": 1, "type": "ABONO", "amount": 250.00, "date": "2026-11-28T21:40:01.456", "paymentId": 10 }
  ]
}
```

### `GET /api/v1/finance/me/payments` — rol `ESTUDIANTE`
Reutiliza `PaymentResponse`, del más reciente al más antiguo. Incluye pagos en cualquier estado (`PENDIENTE`, `COMPLETADO`, `FALLIDO`, `REEMBOLSADO`). `method` puede ser `STRIPE`, `MONEDERO` o `TARJETA_SIMULADA` (histórico).
```json
[
  { "id": 11, "membershipId": 1, "amount": 200.00, "method": "MONEDERO",
    "paidAt": "2026-11-28T21:40:02.123", "status": "COMPLETADO", "currency": "MXN" },
  { "id": 10, "membershipId": null, "amount": 250.00, "method": "STRIPE",
    "paidAt": "2026-11-28T21:40:01.456", "status": "COMPLETADO", "currency": "MXN" }
]
```

### `GET /api/v1/finance/me/subscription` — rol `ESTUDIANTE`
```json
{ "active": true, "membershipId": 1, "membershipName": "Plata", "expiresAt": "2026-12-28T21:40:02.123" }
```
```json
{ "active": false, "membershipId": null, "membershipName": null, "expiresAt": null }
```

### `GET /api/v1/finance/memberships` — cualquier JWT válido
```json
[ { "id": 1, "name": "Plata", "price": 200.00, "durationDays": 30 } ]
```

### Errores (`ProblemDetail`)
```json
{ "type": "about:blank", "title": "Forbidden", "status": 403,
  "detail": "No tiene permiso para esta operacion.", "instance": "/api/v1/finance/me/wallet" }
```
Sin JWT → `401` (lo emite el resource server, con `WWW-Authenticate: Bearer`).

## 4. Pruebas (`StudentFinanceMeApiIntegrationTest`, MockMvc + `jwt()`)

| Prueba | Verifica |
|---|---|
| `allEndpointsRequireJwt` | 401 sin JWT en los 4 endpoints. |
| `meEndpointsRejectTutorAndAdmin` | 403 `problem+json` con `TUTOR` y con `ADMIN` en `/me/*`. |
| `unsyncedUserOrUserWithoutStudentProfileIsForbidden` | 403 si el `sub` no está sincronizado o si el usuario no tiene perfil `ESTUDIANTE`. |
| `newStudentHasEmptyWalletNoPaymentsAndNoSubscription` | Saldo 0 en `MXN`, sin pagos y suscripción inactiva con campos en `null`. |
| `studentSeesOwnWalletPaymentsAndActiveSubscription` | Recarga real confirmada por `PaymentConfirmationService` (ABONO con `paymentId`) más compra de membresía con monedero (CARGO): saldo, orden, pagos `STRIPE`/`MONEDERO`, suscripción activa y aislamiento entre dos estudiantes. |
| `expiredMembershipIsReportedAsInactive` | Membresía comprada hace 31 días con duración de 30 → `active:false`. |
| `catalogIsAvailableToAnyAuthenticatedUser` | 200 para `ESTUDIANTE`, `TUTOR` y `ADMIN`. Cada elemento trae exactamente `id`, `name`, `price` y `durationDays`. |

## 5. Comando ejecutado
```
JAVA_HOME="C:\Program Files\Java\jdk-21.0.12.1" ./mvnw clean test
Tests run: 162, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS
```
