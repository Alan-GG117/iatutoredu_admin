# Fase 2 — Integración de Stripe (Checkout, Webhooks e idempotencia)

**Fecha:** 2026-11-28
**Punto de partida:** commit `4f7db41` (Fase 1: Integración de Auth0).
**Alcance:** solo la Fase 2. No se tocó Auth0 (salvo el `permitAll` del webhook), ni `academic`, `crm` u `operations`.
**Resultado:** `./mvnw clean test` con JDK 21.0.12.1 → **158 pruebas, 0 fallos, 0 errores** (`BUILD SUCCESS`). Antes había 138; esta fase agrega 20.
**Pendiente:** aplicar V3 y arrancar contra MySQL 8.0 real, y probar con Stripe CLI (ver §6).

## 1. Diseño

| Pieza | Decisión |
|---|---|
| SDK | `com.stripe:stripe-java` **34.2.0** (última estable). Solo lo usa `finance/adapter/out/stripe/StripePaymentAdapter`. |
| Puerto | `PaymentGatewayPort` (`finance/application/port/out`): `createCheckoutSession(CheckoutCommand)` y `verifyWebhook(payload, signature)`. Expone solo records propios (`CheckoutCommand`, `CheckoutSession`, `GatewayEvent`) y excepciones propias. Dominio y casos de uso no importan `com.stripe.*`. |
| Checkout | Sesión `mode=payment`, una partida, moneda `mxn`, monto en centavos, `client_reference_id = userId`. La metadata (`userId`, `studentId`, `tipoPago` y `membershipId` cuando aplica) viaja a la sesión **y** al PaymentIntent. |
| Montos | Siempre los calcula el backend. Membresía: `MEMBRESIA.precio`; los campos `price`/`amount` que mande el cliente se ignoran. Recarga: el monto que el estudiante quiere abonar, validado (> 0, 2 decimales, **mínimo 10.00 MXN**, que es el mínimo de Stripe en MXN, y sin rebasar el saldo máximo del monedero). |
| Orden en checkout | Primero se crea la sesión en Stripe y después se inserta `PAGO` `PENDIENTE` con `stripe_session_id`. Si la inserción fallara, la sesión huérfana expira sin cobro. **No se toca saldo ni suscripción**. |
| Webhook | `POST /api/v1/webhooks/stripe`: cuerpo crudo como `byte[]` → `String` UTF-8 (sin conversor JSON) + `Webhook.constructEvent(payload, sigHeader, webhookSecret)`. Si falta la firma, es inválida, venció (tolerancia de 300 s del SDK) o el cuerpo está malformado → **400**. |
| Idempotencia (3 barreras) | (1) `EVENTO_PROCESADO`: si el `event.getId()` ya existe → 200 `DUPLICADO`, sin efectos. (2) `SELECT … FOR UPDATE` sobre el `PAGO` de la sesión: solo un pago `PENDIENTE` cambia de estado, así que otro evento de éxito de la misma sesión se marca `IGNORADO`. (3) `MOVIMIENTO_MONEDERO.id_pago UNIQUE`. Si dos entregas simultáneas pasan el paso 1, la segunda choca con la PK de `EVENTO_PROCESADO`, se revierte toda su transacción y responde 200 `DUPLICADO`. |
| Transacción | `PaymentConfirmationService.apply` es un solo `@Transactional`: `PAGO`→`COMPLETADO`, bloqueo del `MONEDERO`, abono, `MOVIMIENTO_MONEDERO` `ABONO` enlazado a `id_pago` y registro del evento. `PaymentWebhookService` (sin transacción) verifica la firma antes de tocar la base. |
| Eventos atendidos | `checkout.session.completed` y `checkout.session.async_payment_succeeded` (solo con `payment_status=paid`) → confirman. `checkout.session.expired` y `checkout.session.async_payment_failed` → `FALLIDO`, sin abono. Cualquier otro tipo → 200 `IGNORADO` (se registra igualmente). |
| Validación cruzada | Antes de abonar se compara `amount_total`/`currency` del evento con `PAGO.monto`/`moneda`. Si no coinciden, no se aplica nada, se registra `log.error` y el evento queda `IGNORADO`. |
| Membresía | Al confirmarse, `PAGO` (con `id_membresia`) pasa a `COMPLETADO` con `fecha` = fecha de confirmación, lo que activa la suscripción (es el último pago de membresía completado). Se publica `SubscriptionActivated`, así que el relay de la fase 6 notifica al agente IA después del commit. |
| Configuración ausente | La app arranca sin llaves. Sin `STRIPE_SECRET_KEY` o sin las URLs, el checkout responde 503. Sin `STRIPE_WEBHOOK_SECRET`, el webhook responde 503. Si Stripe falla al crear la sesión → 502. |
| Seguridad | Solo se agregó `.requestMatchers(HttpMethod.POST, "/api/v1/webhooks/stripe").permitAll()` en la cadena `@Order(2)`. La cadena `@Order(1)` (`X-API-Key`) no cambió. `GET` sobre la misma ruta sigue exigiendo JWT (probado). |

## 2. Archivos

### Creados
- `src/main/resources/db/migration/V3__stripe_payments.sql`
- `finance/domain/`: `PaymentStatus`, `PaymentType`
- `finance/application/`: `CheckoutService`, `PaymentConfirmationService`, `PaymentWebhookService`, `WebhookOutcome`; `port/out/PaymentGatewayPort`, `port/out/ProcessedGatewayEventPort`
- `finance/adapter/out/stripe/StripePaymentAdapter`
- `finance/adapter/in/web/`: `PaymentCheckoutController`, `StripeWebhookController`
- Pruebas: `finance/StripePaymentsApiIntegrationTest` (14), `finance/adapter/out/stripe/StripePaymentAdapterTest` (6)
- `docs/reportes_integraciones/fase2.md` (este documento)

### Modificados
- `pom.xml`: dependencia `stripe-java` (propiedad `stripe-java.version`).
- `application.properties`: `app.stripe.secret-key`, `webhook-secret`, `success-url` y `cancel-url` ← `${STRIPE_*:}`, sin valores por defecto.
- `src/test/resources/application.properties`: valores falsos de Stripe para pruebas.
- `.env.example`: bloque Stripe con `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `STRIPE_SUCCESS_URL` y `STRIPE_CANCEL_URL`.
- `shared/security/UserApiSecurityConfiguration`: `permitAll` del webhook (constante `STRIPE_WEBHOOK_PATH`).
- `finance/domain/Payment`: agrega `status` y `currency`, con un constructor compatible de 6 argumentos (nace `COMPLETADO`, `MXN`). `PaymentMethod`: agrega `STRIPE`.
- `finance/application/port/out/PaymentPort` (`recordPending`, `lockByGatewaySessionId`, `markCompleted`, `markFailed`) y `WalletPort` (`applyMovement(..., paymentId)`).
- `finance/adapter/out/persistence/`: `PaymentEntity` (columnas nuevas y transiciones `complete`/`fail` que solo aceptan un pago `PENDIENTE`), `PaymentJpaRepository` (bloqueo por sesión; la última membresía filtra `COMPLETADO`), `WalletMovementEntity` (`id_pago`), `FinancePersistenceAdapter` (nuevos métodos e `INSERT` nativo en `EVENTO_PROCESADO`).
- `finance/adapter/in/web/`: `FinanceRequests` (`WalletCheckoutRequest`, `MembershipCheckoutRequest`) y `FinanceResponses` (`CheckoutResponse`, `WebhookResponse`; `PaymentResponse` agrega `status` y `currency`).
- `integration/adapter/out/persistence/ProcessedEventEntity`: `id_evento` con `length = 255`.

## 3. `V3__stripe_payments.sql`

```sql
ALTER TABLE PAGO
    ADD COLUMN moneda VARCHAR(10) NOT NULL DEFAULT 'MXN' AFTER monto,
    ADD COLUMN estado VARCHAR(32) NOT NULL DEFAULT 'PENDIENTE' AFTER metodo_pago,
    ADD COLUMN stripe_session_id VARCHAR(255) NULL AFTER fecha,
    ADD COLUMN stripe_payment_intent_id VARCHAR(255) NULL AFTER stripe_session_id,
    ADD CONSTRAINT uk_pago_stripe_session UNIQUE (stripe_session_id),
    ADD CONSTRAINT uk_pago_stripe_payment_intent UNIQUE (stripe_payment_intent_id),
    ADD CONSTRAINT ck_pago_estado CHECK (estado IN ('PENDIENTE', 'COMPLETADO', 'FALLIDO', 'REEMBOLSADO'));

-- Los pagos previos (monedero y recargas simuladas) ya se habian aplicado: quedan COMPLETADO.
UPDATE PAGO SET estado = 'COMPLETADO' WHERE stripe_session_id IS NULL;

ALTER TABLE MOVIMIENTO_MONEDERO
    ADD COLUMN id_pago INT NULL AFTER fecha,
    ADD CONSTRAINT uk_movimiento_pago UNIQUE (id_pago),
    ADD CONSTRAINT fk_movimiento_pago
        FOREIGN KEY (id_pago) REFERENCES PAGO(id_pago)
        ON UPDATE CASCADE ON DELETE SET NULL;

ALTER TABLE EVENTO_PROCESADO
    MODIFY COLUMN id_evento VARCHAR(255) NOT NULL;
```

(El archivo incluye además comentarios explicativos.) `EVENTO_PROCESADO.id_evento` era `VARCHAR(36)`: se amplió a 255 (1020 bytes en utf8mb4, dentro del límite de llave de InnoDB).

## 4. Endpoints y contratos

### `POST /api/v1/payments/checkout/wallet` — JWT de Auth0, rol `ESTUDIANTE`
```json
// Request
{ "amount": 250.00 }
// 201 Created
{ "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_...", "sessionId": "cs_test_..." }
```

### `POST /api/v1/payments/checkout/membership` — JWT de Auth0, rol `ESTUDIANTE`
```json
// Request (cualquier precio enviado se ignora)
{ "membershipId": 3 }
// 201 Created
{ "checkoutUrl": "https://checkout.stripe.com/c/pay/cs_test_...", "sessionId": "cs_test_..." }
```
Errores de ambos (`ProblemDetail`): 401 sin JWT · 403 si no es estudiante o no está sincronizado · 400 monto inválido o menor a 10.00 · 404 membresía inexistente · 409 la recarga rebasa el saldo máximo · 502 Stripe rechazó la sesión · 503 Stripe sin configurar.

### `POST /api/v1/webhooks/stripe` — público, cabecera `Stripe-Signature` obligatoria
```json
// 200 OK — outcome: PROCESADO | IGNORADO | DUPLICADO
{ "received": true, "outcome": "PROCESADO" }
```
400 si la firma falta o es inválida, o el cuerpo está malformado · 503 sin `STRIPE_WEBHOOK_SECRET` · 500 ante un error inesperado (Stripe reintenta, y la idempotencia evita efectos dobles).

### Cambio aditivo en uno existente
`GET /api/v1/finance/payments/{studentId}` agrega `"status"` y `"currency"` a cada pago.

## 5. Pruebas (`./mvnw clean test`, JDK 21)

`Tests run: 158, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`

- **`StripePaymentAdapterTest` (6, firma real sin red):** el payload se firma con HMAC-SHA256 en la prueba y se valida con `Webhook.constructEvent` del SDK. Se rechazan secreto incorrecto, firma alterada, payload alterado, timestamp vencido, cabecera sin formato, vacía o nula y cuerpo no JSON. También cubre eventos de otra versión de API, eventos que no son de Checkout, configuración ausente y parámetros de la sesión (`mxn`, 25050 centavos, URLs, metadata en sesión y PaymentIntent).
- **`StripePaymentsApiIntegrationTest` (14, `PaymentGatewayPort` mockeado):**
  - 401 en ambos checkouts sin JWT.
  - 403 para ADMIN y TUTOR.
  - `GET` al webhook sin JWT → 401.
  - Webhook: 400 sin firma, con firma en blanco o sin cuerpo (el puerto ni se invoca), y 400 con firma inválida sin registrar el evento.
  - Recarga: deja `PAGO` `PENDIENTE`/`STRIPE`/`MXN` con saldo 0 y la metadata correcta; los montos inválidos o `9.99` dan 400.
  - Membresía: cobra el precio del catálogo e ignora `price`/`amount` del cliente.
  - **`checkout.session.completed` enviado dos veces:** responde `PROCESADO` y luego `DUPLICADO`; saldo 250.00, un solo `ABONO` enlazado a `id_pago`, `PAGO` `COMPLETADO` con PaymentIntent y una sola fila en `EVENTO_PROCESADO`.
  - Otro evento de éxito para la misma sesión → `IGNORADO`, sin segundo abono.
  - Monto que no coincide → no se aplica.
  - `expired` → `FALLIDO`; un `completed` tardío no abona.
  - Sesión desconocida o tipo no atendido → 200 `IGNORADO`.
  - Membresía: la suscripción pasa de inactiva a activa y el monedero no cambia.

## 6. Desviaciones, decisiones y pendientes para tu auditoría

1. **Checkout en lugar de PaymentIntent + `clientSecret`.** `FLUJO_AGENTES_AUTH0_STRIPE.md` describe PaymentIntent, `V3__stripe_finance.sql` y `payment_intent.succeeded/failed`. Seguí tus instrucciones de esta iteración: Checkout, `V3__stripe_payments.sql` y eventos `checkout.session.*`. Conviene actualizar el documento para que vuelva a ser la fuente de verdad.
2. **Checkout de membresía.** El documento limita Stripe a recargas. Lo implementé porque lo pediste explícitamente. La compra de membresía con saldo (`POST /api/v1/finance/subscriptions/{id}`) sigue igual.
3. **Recarga simulada intacta.** `POST /api/v1/finance/wallet/topup` (`TARJETA_SIMULADA`) sigue activa, porque retirarla modifica funcionalidad existente y requiere tu autorización. El documento dice "reemplazar". **Decide si se retira o se restringe.**
4. **No incluido** (está en el documento pero no en tus instrucciones): `stripe_customer_id` en `ESTUDIANTE`/`USUARIO`; con Checkout no hace falta para cobros únicos. Sí incluí `MOVIMIENTO_MONEDERO.id_pago`, que el documento pide para trazabilidad.
5. **Cambios de comportamiento existente (mínimos):**
   - La suscripción vigente ahora solo considera pagos `COMPLETADO`. Si no, un checkout de membresía pendiente la activaría.
   - `MembershipService.hasPayments` sigue contando cualquier pago, incluidos los `PENDIENTE`/`FALLIDO`. Es conservador: impide borrar una membresía con intentos fallidos.
   - `PAGO.fecha` deja de ser inmutable solo en la transición `PENDIENTE`→`COMPLETADO`.
6. **Sin validar contra MySQL real.** No hay Docker en el PATH de esta sesión. Hay algo escuchando en 3306, pero no apliqué V3 sobre tu base sin tu revisión. Para validar: `./mvnw spring-boot:run` con `.env` (Flyway V1→V3 + `ddl-auto=validate`) y luego `stripe listen --forward-to localhost:8080/api/v1/webhooks/stripe` + `stripe trigger checkout.session.completed`. Ojo: un evento de `stripe trigger` trae una sesión que no existe en `PAGO`, así que se responde `IGNORADO`; para el flujo completo hay que pagar una sesión creada por el endpoint con la tarjeta `4242 4242 4242 4242`.
7. **Concurrencia real** (dos entregas simultáneas del mismo evento) está razonada y cubierta por diseño (PK + `FOR UPDATE` + `UNIQUE id_pago`), pero solo se puede probar en MySQL. Queda para la Fase 3 (Testcontainers).
8. `docs/database/schema.sql` (DDL de referencia) no se actualizó, igual que en Fase 1: el esquema vigente lo definen las migraciones Flyway.
9. Si un abono confirmado rebasara el saldo máximo del monedero (tope 99,999,999.99; el checkout ya lo valida al iniciar, así que solo puede pasar si el saldo cambió entre el checkout y el webhook), el webhook responde 500 y Stripe reintenta. Requeriría intervención manual (reembolso), que está fuera de alcance.
