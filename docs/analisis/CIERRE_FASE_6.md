# Cierre de Fase 6 — Eventos y contratos de integración con el agente IA

**Fecha:** 13-nov-2026  
**Estado:** implementada en el prototipo, sin broker de mensajería.  
**Alcance:**
- Contratos de los eventos `SuscripcionActivada`, `NivelProgresoActualizado`, `TutorHumanoSolicitado` y `RiesgoAbandonoDetectado`.
- Publicación del evento saliente y consumo idempotente de los entrantes.
- Endpoints internos de lectura protegidos con API key de servicio.

## Trabajo completado

- Se creó el módulo `integration` con arquitectura hexagonal.
  - El dominio tiene los records de eventos (sin dependencias de frameworks), el tipo de evento con su dirección y nombre en el contrato, y los textos de los tickets.
  - Puertos de salida: `IntegrationEventPublisher`, `ProcessedEventPort`, `StudentReadPort`, `AcademicProgressGateway`, `SupportGateway` y `SubscriptionGateway`.
  - Los otros módulos se usan mediante adaptadores que llaman a sus casos de uso internos (`AcademicPlanService.applyAgentProgress`, `SupportTicketService.openFromAgent` y `openDropoutAlert`, `SubscriptionService.activeSubscription`).
- **Evento saliente `SuscripcionActivada`:**
  - `SubscriptionService.purchase` emite el hecho de dominio interno `SubscriptionActivated` (módulo `finance`).
  - `SubscriptionEventRelay` lo traduce al contrato después del commit (`@TransactionalEventListener(AFTER_COMMIT)`) y lo entrega al publicador.
  - El publicador actual (`LoggingEventPublisher`) registra el JSON del contrato en el log. Un fallo al publicar se registra y no afecta la compra.
- **Eventos entrantes** por `POST /api/v1/internal/events`:
  - Sobre `{eventId, type, occurredAt, payload}`; el contenido se interpreta y valida según el tipo (Bean Validation).
  - El `eventId` se registra en la nueva tabla `EVENTO_PROCESADO` en la misma transacción que el efecto. Un reenvío responde `DUPLICADO` sin efecto. Si el procesamiento falla no se registra, para permitir el reintento.
  - `NivelProgresoActualizado`: nueva columna `DETALLE_PLAN.porcentaje_avance` (0 a 100, con `CHECK`). El estado de la materia se deriva del porcentaje y la respuesta del plan académico incluye `progressPercent`. Responde `IGNORADO` si la materia no está en el plan.
  - `TutorHumanoSolicitado`: ticket `MEDIA` con el motivo y el contexto recortado a 2000 caracteres.
  - `RiesgoAbandonoDetectado`: ticket `ALTA` asignado al asesor del expediente CRM si existe.
- **Endpoints internos:**
  - `GET /api/v1/internal/students/{id}/profile` devuelve nombre, programa y estatus, sin correo.
  - `GET /api/v1/internal/students/{id}/subscription` indica si hay suscripción vigente, con su membresía y fechas.
- **Seguridad:**
  - Una cadena de Spring Security propia (`@Order(1)`) para `/api/v1/internal/**` autentica con `X-API-Key`, con comparación en tiempo constante y una clave de al menos 32 bytes (`INTERNAL_API_KEY`).
  - Un JWT de usuario no abre estos endpoints, y la API key no abre el resto de la API.
- Ambos `schema.sql` se actualizaron y siguen idénticos.
- Se documentaron el contrato, los endpoints y las decisiones en `FLUJO_TRABAJO.md` (sección "Implementacion de Fase 6") y en `ANALISIS_TECNICO.md` (sección 11).

## Verificación

La suite Maven pasó con **110 pruebas, 0 fallos y 0 errores** (91 previas + 19 nuevas):
- **Dominio:** resolución de tipos entrantes, recorte del contexto, derivación del estado por porcentaje, rangos inválidos, y conservación del avance al reestructurar el plan.
- **Servicios con Mockito:**
  - Evento procesado, ignorado y duplicado.
  - Estudiante inexistente sin registro del evento.
  - Rechazo de tipos salientes.
  - Traducción de `SubscriptionActivated` y tolerancia a fallos del publicador.
- **Flujos HTTP con H2 en modo MySQL:**
  - Acceso con y sin API key, y con un JWT real de usuario.
  - Perfil sin correo.
  - Publicación del evento tras una compra confirmada y ninguna publicación tras una compra revertida, incluido el formato JSON en snake_case.
  - Suscripción interna antes y después de comprar.
  - Avance por materia con reenvío idempotente y materia fuera del plan.
  - Validaciones de entrada sin registro del evento.
  - Tickets de derivación y de riesgo de abandono con asignación al asesor CRM.

Igual que en las fases anteriores, las pruebas generan el esquema desde las entidades JPA. No se validó contra MySQL real ni con JDK 21.

## Bugs y limitaciones existentes

1. **Sin broker.** `SuscripcionActivada` solo se escribe en el log: el agente no la recibe todavía. Los eventos entrantes llegan por REST síncrono, así que si el servicio administrativo está caído el agente debe reintentar por su cuenta. Esto contradice temporalmente el objetivo de desacoplamiento del diseño.
2. **Publicación sin outbox.** Con un broker real, un fallo al publicar después del commit perdería el evento (solo queda en el log de errores). No hay reintentos ni reconciliación.
3. **Estado manual frente a porcentaje del agente.** Si el asesor cambia manualmente el estado de una materia, el porcentaje no cambia; puede quedar, por ejemplo, `COMPLETADA` con 30 %. El siguiente evento del agente sobrescribe el estado manual.
4. **Sin orden de eventos.** `occurredAt` se valida pero no se guarda ni se usa. Un evento de progreso antiguo que llegue después de uno reciente sobrescribe el avance.
5. **Alertas repetidas.** Cada `RiesgoAbandonoDetectado` con un `eventId` distinto crea un ticket nuevo, aunque ya exista uno abierto para el mismo estudiante. Estos tickets también cuentan en los indicadores de SLA.
6. **El tutor humano solo se atiende por ticket.** El diseño dice que, ante `TutorHumanoSolicitado`, el servicio "ofrece agenda con tutor humano"; aquí se crea un ticket y no se proponen horarios automáticamente.
7. **`PreguntaRespondida` no se implementó** (métricas y consumo on-demand por uso del tutor IA).
8. **Sin caché.** El diseño plantea Redis para las lecturas del agente; los endpoints internos consultan la base directamente.

## Bugs potenciales y riesgos pendientes

1. **Reenvío concurrente del mismo evento.** Si dos copias con el mismo `eventId` llegan a la vez, ambas pasan la verificación previa. La segunda falla al insertar en `EVENTO_PROCESADO` (llave primaria) y su transacción se revierte, así que el efecto no se duplica, pero responde 409 en lugar de `DUPLICADO`. El agente debe tratar el 409 como "ya recibido".
2. **Actualizaciones concurrentes del plan.** Dos eventos de progreso simultáneos para el mismo plan no se serializan; gana la última escritura.
3. **Datos de menores en tickets.** El contexto de la conversación se guarda en `SOPORTE.descripcion` (hasta 2000 caracteres) sin política de retención ni enmascaramiento. Debe definirse junto con el aviso de privacidad.
4. **API key única y compartida.** No hay rotación, identidad por servicio, límite de peticiones ni restricción de red. Debe viajar solo por HTTPS en la red privada. Si la clave se filtra, permite crear tickets y modificar avances de cualquier estudiante.
5. **`EVENTO_PROCESADO` crece indefinidamente.** No hay depuración de registros antiguos.
6. **Compatibilidad MySQL sin comprobar.** Faltan la columna `porcentaje_avance`, la tabla `EVENTO_PROCESADO` y su `resultado` como `VARCHAR`. Las restricciones `CHECK` requieren MySQL 8.0.16 o posterior.
7. **Parámetros de ruta no numéricos.** El bug ya registrado en la fase 5 también afecta a `/api/v1/internal/students/{id}`: un id no numérico responde 500 en lugar de 400.
8. **Respuestas 401/403 internas armadas a mano.** El JSON de error de la cadena interna se construye como texto; solo se escapan comillas en la ruta. Conviene reemplazarlo por el serializador común si se amplía.

Son decisiones explícitas del alcance actual, no bugs: la ausencia de broker, la entrada de eventos por REST, la publicación sin outbox, el porcentaje por materia, el ticket como mecanismo de alerta y el contexto recortado en el ticket.
