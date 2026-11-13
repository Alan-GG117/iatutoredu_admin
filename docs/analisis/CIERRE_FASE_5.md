# Cierre de Fase 5 — Operación humana, agenda y soporte

**Fecha:** 13-nov-2026  
**Estado:** implementada en el prototipo.  
**Alcance:**
- Reserva de tutorías con validación de traslapes y de cobertura (membresía o monedero).
- Informe obligatorio de cierre de sesión.
- Mesa de ayuda con medición de SLA.
- Alta de tutores por ADMIN.

## Trabajo completado

- Se implementó el módulo `operations` con arquitectura hexagonal (dominio, puertos, servicios, adaptadores web y JPA).
  - Finanzas se consume mediante el puerto `TutoringBillingPort`, cuyo adaptador usa `SubscriptionService.activeSubscription` y `WalletService.charge` de la fase 4.
  - La liga se genera mediante `SessionLinkPort`, para poder sustituirla por un proveedor real.
- **Esquema mínimo indispensable**, con ambos `schema.sql` sincronizados e idénticos:
  - `RESERVA_HORA_TUTOR` gana `id_materia`, `inicio`, `duracion_minutos`, `modalidad_cobro`, `monto` y `fecha_creacion`.
  - `SESION` gana `id_reserva` (único) y `enlace`.
  - `SOPORTE` gana `descripcion`, `respuesta`, `fecha_creacion`, `fecha_asignacion`, `fecha_primera_respuesta` y `fecha_cierre`.
  - Nueva tabla `REPORTE_CIERRE`, con un informe por sesión.
  - Restricciones `CHECK` para duración mínima, monto no negativo y `fin > inicio`.
- **Reserva (RF-25, RF-26, RF-27):**
  - El estudiante elige tutor, materia, inicio y duración (15 minutos como mínimo; máximo configurable, 240 por omisión).
  - Se rechaza un inicio pasado o con segundos (400).
  - Se rechazan los traslapes con sesiones del tutor o del propio estudiante (409). Las filas del tutor y del estudiante se bloquean, en ese orden, para serializar reservas concurrentes.
  - Con suscripción vigente, la sesión queda cubierta (`MEMBRESIA`, monto 0).
  - Sin suscripción vigente, se retiene `precio por minuto x minutos` del monedero (`MONEDERO`). Sin saldo responde 409 y no registra nada.
  - Al confirmar se crea la reserva `CONFIRMADA`, la sesión `PROGRAMADA` y una liga simulada.
- **Horarios libres:** no hay tabla de disponibilidad. El estudiante consulta los horarios ocupados del tutor en un rango de hasta 31 días.
- **Informe de cierre (RF-24):**
  - Todos los campos son obligatorios: temas, obstáculos, actividades sugeridas, grado de comprensión y continuidad.
  - Solo lo registran el tutor de la sesión o ADMIN, y una vez iniciada la sesión.
  - Registrarlo finaliza la sesión y completa la reserva. Un segundo informe responde 409. El informe no se modifica.
- **Soporte (RF-28, RF-29):**
  - El estudiante abre tickets.
  - ADMIN asigna a cualquier asesor y un asesor puede asignarse a sí mismo.
  - El asesor asignado (o ADMIN) responde y cierra. Las transiciones bloquean la fila del ticket.
  - Cada ticket muestra el tiempo transcurrido y si cumple el SLA (menos de 24 horas).
  - `GET /api/v1/support/sla` reporta, por rango, el total, los cerrados dentro y fuera de SLA, los abiertos vencidos, el promedio de resolución en horas y el porcentaje de cumplimiento.
- **Alta de tutores:** `POST /api/v1/users/tutors` (solo ADMIN) crea el usuario con rol `TUTOR` y su perfil. El tutor inicia sesión con el login existente.
- Se agregaron las propiedades `TUTORING_PRICE_PER_MINUTE` (obligatoria, sin valor por omisión), `TUTORING_MAX_DURATION_MINUTES` y `SESSION_LINK_BASE_URL`.
- Se documentaron decisiones, permisos y endpoints en `FLUJO_TRABAJO.md` (sección "Implementacion de Fase 5") y en `ANALISIS_TECNICO.md` (sección 10).

## Verificación

La suite Maven pasó con **91 pruebas, 0 fallos y 0 errores** (64 previas + 27 nuevas):
- **Dominio:** traslape de horarios, cálculo del cobro, ciclo de vida del ticket, límite exacto de 24 h e indicadores de SLA.
- **Servicios con Mockito:** cobro con y sin membresía, saldo insuficiente sin efectos, traslapes, validación de horario, permisos del informe de cierre y de tickets, y transiciones inválidas.
- **Flujos HTTP con H2 en modo MySQL:**
  - Alta e inicio de sesión de tutor.
  - Reserva con cobro y liga, conflicto de horario sin cobro y horario contiguo permitido.
  - Agenda ocupada y cierre de sesión con informe.
  - Cobertura por membresía y rechazo por saldo insuficiente.
  - Validaciones de entrada.
  - Ciclo completo de ticket e indicadores de SLA con tickets históricos.

Igual que en las fases 3 y 4, las pruebas generan el esquema desde las entidades JPA. No se validó el mapeo contra una instancia MySQL real ni con JDK 21 (la suite corrió con el JDK 26 instalado).

## Bugs y limitaciones existentes

1. **Sin cancelaciones, ausencias ni extensiones.** Una reserva no se puede cancelar y el `CARGO` retenido es definitivo. El monto queda en `RESERVA_HORA_TUTOR.monto`, pero el movimiento del monedero no apunta a la reserva (limitación heredada de la fase 4).
2. **Sin disponibilidad declarada del tutor.** Se puede reservar cualquier horario futuro sin traslape, incluso en la madrugada o cuando el tutor no trabaja. El tutor no puede bloquear horarios.
3. **Membresía sin límite.** Con suscripción vigente se puede reservar un número ilimitado de sesiones sin costo, porque los beneficios por plan no están definidos.
4. **Cobertura evaluada al reservar.** Una sesión reservada con suscripción vigente sigue cubierta aunque la suscripción venza antes de la fecha de la sesión. Esto es consistente con RF-26 ("durante la programación"), pero puede no ser la regla comercial deseada.
5. **Registro de ejecución incompleto (RNF-14).** No se registran el inicio ni el fin reales de la clase, ni sus incidencias. `EN_CURSO` no se usa y `SESION.inicio/fin` son los horarios programados. El cobro sigue la regla inicial del Plan Maestro (minutos reservados), no el tiempo utilizado que menciona RF-26.
6. **Liga simulada.** La URL no corresponde a una sala real ni tiene control de acceso.
7. **El cierre se permite una vez iniciada la sesión**, no necesariamente terminada. Así el tutor puede cerrar una sesión que acabó antes, pero la API no verifica que la clase haya concluido.
8. **Respuesta única por ticket.** `SOPORTE.respuesta` guarda la última respuesta. No hay hilo de conversación ni réplica del estudiante.
9. **Tickets solo por el estudiante.** La derivación automática desde la IA (RF-28) depende de la integración de la fase 6. No hay alertas de "SLA próximo a vencer".
10. **Alta de asesores sin endpoint.** Para asignar tickets se necesitan filas en `ASESOR_ACADEMICO`, que hoy solo se pueden crear directamente en la base. El tutor recibe una contraseña inicial y no existe un flujo para cambiarla.

## Bugs potenciales y riesgos pendientes

1. **Bloqueos de reserva sin prueba de concurrencia real.** La reserva bloquea, en orden fijo, la fila del tutor y luego la del estudiante (`SELECT ... FOR UPDATE`) antes de revisar traslapes. La compra de membresía solo bloquea el monedero, que siempre se toma después. Este orden evita interbloqueos entre reservas, pero no se probó con hilos concurrentes sobre MySQL.
2. **Compatibilidad MySQL sin comprobar.**
   - Los estados se mapean como `VARCHAR` explícito, como en la fase 4.
   - `REPORTE_CIERRE.requiere_continuidad` es `BOOLEAN` (`TINYINT(1)` en MySQL). Debe confirmarse que `ddl-auto=validate` lo acepta (Connector/J lo reporta como `BIT` por omisión).
   - Las restricciones `CHECK` requieren MySQL 8.0.16 o posterior.
3. **Zona horaria.** Las fechas de reserva, agenda y SLA son `LocalDateTime` sin zona y usan la hora de la JVM. Un cliente en otra zona o una JVM con zona distinta a MySQL desfasan horarios y mediciones.
4. **Validación de traslape solo en la aplicación.** La base no impide sesiones traslapadas. Inserciones directas o futuras rutas que no bloqueen al tutor podrían crearlas.
5. **Parámetros de ruta no numéricos.** Por revisión de código (no se probó), una ruta como `/sessions/abc` lanza `MethodArgumentTypeMismatchException`, que el `GlobalExceptionHandler` existente convierte en 500 en lugar de 400. Afecta a todos los módulos. No se modificó por estar fuera del alcance de la fase.
6. **ASESOR con acceso a todo.** Cualquier asesor consulta todas las sesiones y todos los tickets, no solo los de sus estudiantes asignados en CRM. Debe revisarse con la matriz de permisos.
7. **Tutor sin contexto académico.** El Plan Maestro indica que el tutor necesita información académica del alumno, pero `TUTOR` sigue sin acceso al módulo académico.
8. **Historiales sin paginación.** Sesiones y tickets se devuelven completos.
9. **Precio sin historial.** Cambiar `TUTORING_PRICE_PER_MINUTE` no afecta reservas previas (el monto queda guardado), pero no se registra qué tarifa se aplicó.

Son decisiones explícitas del alcance actual, no bugs: el esquema mínimo sin disponibilidad, la cobertura ilimitada por membresía, la tarifa configurable, la liga simulada, la exclusión de cancelaciones, el cierre por el tutor y la atención de tickets por el asesor.
