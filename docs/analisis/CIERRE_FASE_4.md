# Cierre de Fase 4 — Finanzas (membresías, pagos y monedero)

**Fecha:** 12-nov-2026  
**Estado:** implementada en el prototipo.  
**Alcance:** catálogo de membresías, suscripción derivada de la compra, pagos simulados y monedero digital con abonos y cargos.

## Trabajo completado

- Se implementó el módulo `finance` con arquitectura hexagonal (dominio, puertos, servicios, adaptadores web y JPA), sin cambios al esquema: se mapearon `MEMBRESIA`, `PAGO`, `MONEDERO` y `MOVIMIENTO_MONEDERO`.
- Las transacciones son **simuladas**. Las recargas se registran como `PAGO` con `TARJETA_SIMULADA` y siempre se aprueban. No se reciben ni guardan datos de tarjeta. Stripe y su webhook quedan fuera.
- La **suscripción** es la última membresía comprada, vigente desde la fecha del pago durante `duracion_dias`. No se creó tabla `SUSCRIPCION`.
- La **membresía se paga con saldo del monedero**: un `CARGO` por el precio y un `PAGO` con método `MONEDERO`, en la misma transacción. Sin saldo suficiente responde 409 y no registra nada.
- **Cambio de suscripción (RF-08):** una nueva compra reemplaza la vigente desde ese momento, sin prorrateo ni reembolso.
- **Monedero:**
  - Se crea con saldo 0 al primer uso.
  - El saldo solo cambia junto con su movimiento (`ABONO`/`CARGO`), con la fila bloqueada (`SELECT ... FOR UPDATE`).
  - Los montos deben ser mayores que 0 y tener dos decimales como máximo.
  - El saldo nunca es negativo ni supera la capacidad de `DECIMAL(10,2)`.
  - Pagos y movimientos se mapean como no actualizables.
- **Retención de saldo:** caso de uso interno `WalletService.charge`, sin endpoint, para que la fase 5 lo use al reservar. `SubscriptionService.activeSubscription` expone la suscripción vigente para la misma fase.
- **Catálogo:** ADMIN lo gestiona. Una membresía ya comprada no se elimina ni cambia de duración (409), porque de ella depende la vigencia; nombre y precio sí son editables. No se cargaron membresías iniciales porque precios y beneficios no están definidos.
- **Permisos:** el estudiante consulta y opera solo lo suyo; ASESOR y ADMIN consultan el monedero, la suscripción y los pagos de cualquier estudiante; solo el estudiante recarga y compra.
- Se agregaron los endpoints descritos en `FLUJO_TRABAJO.md` (sección "Implementacion de Fase 4").

## Verificación

La suite Maven pasó con **64 pruebas, 0 fallos y 0 errores** (41 previas + 23 nuevas): pruebas de dominio del monedero y la vigencia, servicios con Mockito (permisos, saldo insuficiente, desbordamiento, reemplazo de suscripción, catálogo protegido) y flujos HTTP con H2 en modo MySQL (recarga, compra, historial, permisos y montos inválidos).

Igual que en la fase 3, las pruebas generan el esquema desde las entidades JPA. No se validó el mapeo contra una instancia MySQL real ni con JDK 21.

## Bugs y limitaciones existentes

1. **Cancelación de pago (RF-07) no implementada.** `PAGO` no tiene estado y no hay reglas de cancelación ni reembolso. Queda pendiente de decisión.
2. **Sin idempotencia.** Una recarga o compra reenviada (por ejemplo, un reintento del cliente) se registra dos veces. El esquema no tiene clave de idempotencia.
3. **Retención sin liberación.** `MOVIMIENTO_MONEDERO` solo admite `ABONO`/`CARGO`. Una retención es un `CARGO` definitivo; liberarla o devolverla requeriría un `ABONO` compensatorio sin vínculo con el cargo original.
4. **Movimientos sin referencia a su origen.** El movimiento no apunta al `PAGO` ni a la futura reserva que lo generó. La relación solo se puede reconstruir por fecha y monto.
5. **Cascadas del esquema.** Borrar físicamente un estudiante elimina su monedero y movimientos (`ON DELETE CASCADE`). `PAGO` sí se conserva (`RESTRICT` sobre usuario). Borrar una membresía directamente en la base pondría `id_membresia` en NULL y alteraría la suscripción calculada; la API lo impide, pero la base no.

## Bugs potenciales y riesgos pendientes

1. **Compatibilidad MySQL sin comprobar.** `tipo_movimiento` es `ENUM` nativo en MySQL y se mapea con `@Enumerated(STRING)`. `metodo_pago` es `VARCHAR(50)`, y para evitar que Hibernate espere un `ENUM` se fijó explícitamente como `VARCHAR`. Debe confirmarse que el servicio arranca con `ddl-auto=validate` contra MySQL. El módulo CRM usa `@Enumerated(STRING)` sobre `VARCHAR` sin esa precisión y conviene verificarlo en la misma prueba.
2. **Zona horaria.** La vigencia y las fechas de pago usan la hora local de la JVM (`LocalDateTime`). Si la JVM y MySQL corren con zonas distintas, la vigencia mostrada puede desfasarse.
3. **Creación concurrente del monedero.** Dos primeras operaciones simultáneas del mismo estudiante pueden competir por la restricción única de `MONEDERO.id_estudiante`; una recibiría conflicto y tendría que reintentar. Una vez creado, el bloqueo de fila serializa las variaciones de saldo.
4. **Consulta que crea datos.** `GET /wallet/{studentId}` crea el monedero si no existe, aunque lo consulte ASESOR o ADMIN. Esto es consistente con la creación al primer uso, pero no es una lectura pura.
5. **Edición de precio.** Cambiar el precio no afecta compras previas (`PAGO.monto` conserva lo pagado), pero no hay historial de precios del catálogo.
6. **Historiales sin paginación.** Movimientos y pagos se devuelven completos. Con volumen real hará falta paginar.
7. **ASESOR con acceso a todos los estudiantes.** Igual que en el módulo académico, cualquier asesor consulta la información financiera de cualquier estudiante, no solo la de sus asignados en CRM. Debe revisarse cuando se defina la matriz de permisos.

Que los pagos sean simulados, la exclusión de RF-07 y el reemplazo de suscripción sin prorrateo son decisiones explícitas del alcance actual, no bugs.
