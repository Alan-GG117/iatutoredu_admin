# Estado actual del proyecto iaTutorEDU

**Corte de revisión:** 28 de noviembre de 2026
**Alcance:** revisión estática de la documentación, código fuente, configuración, pruebas y DDL del repositorio.  
**Propósito:** servir como insumo para definir y priorizar nuevos sprints. No reemplaza los requisitos ni aprueba cambios de alcance.

## 1. Resumen ejecutivo

El repositorio contiene el backend administrativo de iaTutorEDU, implementado como monolito modular Spring Boot con arquitectura hexagonal y seis módulos de negocio: identidad, académico, CRM, finanzas, operaciones e integración. La API REST está versionada en `/api/v1`; la persistencia objetivo es MySQL y el esquema inicial tiene 24 tablas. El esquema de ejecución se administra con Flyway (`V1` a `V3`) y Hibernate lo valida al arrancar.

Los reportes de integración registran las fases 0 a 3: plataforma/Flyway, Auth0, Stripe y consultas financieras del usuario. El reporte más reciente documenta 162 pruebas pasando con JDK 21 y H2; no acredita un arranque contra MySQL real ni una prueba de extremo a extremo con tenant Auth0 y Stripe. Stripe Checkout está implementado, pero no hay reembolsos automáticos; los enlaces de videollamada siguen simulados y los eventos salientes se escriben en log sin broker/outbox. Persisten decisiones funcionales pendientes sobre cancelaciones, disponibilidad, datos y permisos.

**Lectura para planificación:** el siguiente sprint debería comenzar por elegir y acotar una línea de trabajo con base en los riesgos y decisiones pendientes de este documento. No asumir que todos los requisitos de los documentos fuente están cubiertos ni que una fase documentada como implementada equivale a estar lista para producción.

## 2. Contexto y fuentes revisadas

El sistema aquí revisado es el backend administrativo, no el agente conversacional/RAG ni el frontend. Las fuentes funcionales y de diseño declaradas por el repositorio son `docs/Requerimientos.pdf`, `docs/Entregable 3 - Diseño.pdf`, `docs/Plan Maestro Integral de iaTutorEDU.pdf` y `docs/IPSI.pdf`. Para contrastar la implementación se revisaron `README.md`, `docs/analisis/ANALISIS_TECNICO.md`, `docs/analisis/FLUJO_TRABAJO.md`, cierres de fases 3 a 6, `docs/FLUJO_AGENTES_AUTH0_STRIPE.md`, reportes de integración 0 a 3, controladores, servicios, adaptadores, migraciones Flyway y configuración.

Las cifras de pruebas y los resultados de fases indicados aquí son los reportados en esos documentos; esta revisión no ejecutó la suite, no conectó el sistema a una base de datos ni a proveedores externos. Las observaciones sobre el código se refieren al contenido presente al momento del corte.

## 3. Estructura y arquitectura

### Estilo arquitectónico

Es un **monolito modular**, no un conjunto de microservicios desplegables por módulo. Cada área mantiene separación por dominio, aplicación y adaptadores (hexagonal / puertos y adaptadores):

- `domain`: reglas y modelos de negocio.
- `application`: casos de uso y puertos de salida.
- `adapter/in/web`: API REST, solicitudes y respuestas.
- `adapter/out`: persistencia JPA e integración con otros módulos o servicios.
- `shared`: seguridad JWT, excepciones y componentes comunes.

La documentación establece que las áreas se conectan a través de puertos y adaptadores; en el módulo de integración hay adaptadores que invocan casos de uso de otros módulos. El arranque de Spring se encuentra en `src/main/java/com/creactiva/iatutoreduadmin/IatutoreduadminApplication.java`.

### Módulos y alcance observado

| Módulo | Responsabilidad implementada |
|---|---|
| `identity` | Registro e inicio de sesión, roles, perfiles de estudiante/tutor/asesor, emisión y validación JWT, alta de tutores. |
| `academic` | Catálogo de materias, plan académico por estudiante, avance global y por materia, actividades y evaluaciones. |
| `crm` | Expediente, estados y su historial de transiciones, asesor asignado y metadatos/verificación de documentos. No almacena archivos. |
| `finance` | Catálogo de membresías, pagos Stripe, suscripción derivada, monedero y movimientos. |
| `operations` | Reservas de tutoría, sesiones, enlaces simulados, informe de cierre, tickets y métricas SLA. |
| `integration` | Contratos y recepción idempotente de eventos entrantes, endpoints internos de consulta y publicación saliente a log. |
| `shared` | Seguridad común, contexto de usuario y manejo de errores. |

### Tecnologías y configuración

- Java con nivel de compilación objetivo 21; Spring Boot y Maven Wrapper, según `pom.xml` y `README.md`.
- Spring MVC, Spring Data JPA, Spring Security, OAuth2 Resource Server, Bean Validation y Connector/J de MySQL. Pruebas con JUnit 5, Mockito, MockMvc y H2.
- Base objetivo MySQL 8.0.16 o posterior, requerida por las restricciones `CHECK` del DDL.
- Autenticación de usuarios con JWT RS256 de Auth0 (issuer, audience y claim namespaced de roles); Auth0 Management API se usa para provisionar tutores y asesores. La API interna conserva autenticación independiente mediante `X-API-Key`.
- La configuración contempla variables de MySQL, Auth0, Stripe, CORS, integración interna, tutorías y puerto. `.env` está ignorado por Git y `.env.example` documenta nombres sin valores secretos.
- `spring.flyway.enabled=true`, `spring.jpa.hibernate.ddl-auto=validate` y `spring.sql.init.mode=never`. La aplicación aplica migraciones al arrancar y Hibernate valida el mapeo; las pruebas H2 desactivan Flyway y generan el esquema desde las entidades.

## 4. Base de datos actual

### Inventario de tablas

`docs/database/schema.sql` es el DDL de referencia del diseño, pero no representa por sí solo el esquema ejecutado actual. La aplicación usa `src/main/resources/db/migration/V1__init_schema.sql`, `V2__auth0_identity.sql` y `V3__stripe_payments.sql`; ya no existe `src/main/resources/schema.sql`. V1 crea 24 tablas y V2/V3 agregan columnas, restricciones e índices sin tablas nuevas. La migración V1 elimina instrucciones destructivas del DDL de referencia.

| Área | Tablas | Papel principal |
|---|---|---|
| Identidad | `ROL`, `USUARIO`, `ESTUDIANTE`, `TUTOR`, `ASESOR_ACADEMICO` | Credenciales, rol y perfiles vinculados al usuario. |
| Académico | `MATERIA`, `PLAN_ACADEMICO`, `DETALLE_PLAN`, `PROGRESO_ACADEMICO`, `EVALUACION`, `ACTIVIDAD_TAREA` | Catálogo, plan y materias asociadas, avance, evaluaciones y actividades. |
| CRM | `CRM_EXPEDIENTE`, `CRM_TRANSICION`, `DOCUMENTO` | Estado actual, auditoría de transiciones, asignación y metadatos de documentos. |
| Finanzas | `MEMBRESIA`, `PAGO`, `MONEDERO`, `MOVIMIENTO_MONEDERO` | Catálogo, pagos con estado y datos de Stripe, saldo y ledger; `MOVIMIENTO_MONEDERO.id_pago` enlaza abonos derivados de pagos. |
| Operaciones | `RESERVA_HORA_TUTOR`, `SESION`, `REPORTE_CIERRE`, `SOPORTE` | Reservas, sesión, cierre y ticket con tiempos de SLA. |
| Integración | `EVENTO_PROCESADO` | Clave de idempotencia y resultado de eventos entrantes procesados. |
| Legado/diseño | `HISTORIAL_CHAT` | Tabla existente en el esquema; no equivale a un historial conversacional completo implementado en este servicio. |

### Relaciones funcionales principales

- `USUARIO` pertenece a `ROL`. Los perfiles `ESTUDIANTE`, `TUTOR` y `ASESOR_ACADEMICO` se asocian a un usuario.
- Un estudiante tiene planes y progreso; `DETALLE_PLAN` asocia un plan con materias y porcentaje de avance. Actividades y evaluaciones quedan ligadas al estudiante.
- El expediente CRM se asocia a estudiante y asesor opcional; sus transiciones identifican expediente y usuario actor. Los documentos registran estudiante, revisor y estado.
- Membresías se relacionan con pagos; el pago conserva usuario, membresía, monto, método y fecha. El monedero pertenece a estudiante y sus movimientos representan abonos/cargos.
- Reservas relacionan estudiante, tutor y materia. Una sesión se asocia a la reserva, estudiante y tutor; el informe de cierre corresponde a sesión y autor.
- Tickets de soporte relacionan estudiante y asesor opcional. Los registros de evento procesado usan `id_evento` como identificador de idempotencia.

### Decisiones de persistencia que afectan próximos sprints

- La suscripción no es una tabla: se calcula a partir de la última membresía comprada y la vigencia del pago. Una nueva compra reemplaza la anterior; no hay prorrateo ni reembolso.
- Los movimientos del monedero pueden enlazarse a un pago (`id_pago`, añadido por V3), pero los cargos de reserva no tienen referencia a su reserva. Los cargos por reserva son definitivos; no existe flujo de liberar o revertir una retención.
- No existen tablas de disponibilidad de tutores ni auditoría de asignaciones/reasignaciones CRM.
- Los documentos CRM son metadatos, no archivos.
- `docs/database/schema.sql` conserva instrucciones destructivas y está desactualizado frente a V1–V3; no usarlo como actualización de una base. Flyway es la fuente que ejecuta la aplicación.
- H2 prueba las entidades y flujos, pero no demuestra compatibilidad completa de migraciones, tipos, `CHECK`, enums, sensibilidad a mayúsculas ni `ddl-auto=validate` en MySQL real. El arranque real sigue pendiente según los reportes.

## 5. API y seguridad

Los controladores exponen rutas bajo `/api/v1`:

| Área | Rutas implementadas observables |
|---|---|
| Identidad | `/users/me/sync`, `/users/{id}`, `/users/tutors`, `/users/advisors` |
| Académico | `/academic/subjects`, `/academic/plans/{studentId}`, `/academic/progress/{studentId}`, `/academic/activities/...`, `/academic/evaluations/...` |
| CRM | `/crm/students/{studentId}` y subrutas `status`, `transitions`, `advisor`, `documents` |
| Finanzas | `/finance/memberships`, `/finance/me/...`, `/finance/wallet/...`, `/finance/subscriptions/...`, `/finance/payments/...`, `/payments/checkout/...`, `/webhooks/stripe` |
| Tutorías y soporte | `/tutoring/...`, `/support/tickets...`, `/support/sla` |
| Integración interna | `/internal/events`, `/internal/students/{id}/profile`, `/internal/students/{id}/subscription` |

El código configura dos cadenas de seguridad independientes:

1. API de usuarios con JWT Bearer emitido por Auth0; `POST /users/me/sync` sincroniza la identidad y el webhook firmado de Stripe es la ruta pública de pagos. Los casos de uso aplican permisos por rol y, en algunos recursos, pertenencia. Ya no existen el registro/login local ni `JWT_SECRET`.
2. API interna `/api/v1/internal/**` con cabecera `X-API-Key`, separada de JWT y comparada en tiempo constante.

Los errores comunes usan `ProblemDetail` / `application/problem+json`. Los cierres registran un caso conocido: IDs no numéricos en parámetros de ruta pueden terminar en 500 en vez de 400. La matriz de permisos requiere revisión: los cierres señalan que asesores consultan información de estudiantes fuera de sus expedientes asignados en áreas académica, financiera y operaciones.

## 6. Flujos funcionales presentes

- **Identidad:** Auth0 autentica usuarios; `POST /users/me/sync` vincula/crea la cuenta local de estudiante y sincroniza el principal. ADMIN puede provisionar tutores y asesores mediante Auth0 Management API con enlace de configuración de contraseña. La primera cuenta ADMIN debe preaprovisionarse.
- **Académico:** catálogo y CRUD de materias, creación/edición de plan, estado por materia, avance, actividades y evaluaciones. El agente puede actualizar porcentaje por materia a través del contrato de eventos.
- **CRM:** estados `NUEVO`, `EN_REVISION`, `DOCUMENTACION_PENDIENTE`, `ENTREVISTA`, `APROBADO`, `ACTIVO`, `INACTIVO`, `EGRESADO`; historial con actor/fecha/observación. Aprobar exige al menos un documento y que todos los registrados estén verificados.
- **Finanzas:** recarga de monedero y compra directa de membresía vía Stripe Checkout; `PAGO` queda `PENDIENTE` hasta webhook firmado y se confirma de forma idempotente. También se conserva compra de membresía con saldo del monedero. La suscripción vigente se deriva de una compra completada. Ya no existe el endpoint de recarga simulada.
- **Tutorías:** reserva futura, duración mínima de 15 minutos y máximo configurable (240 por defecto); validación de choques y cobertura mediante membresía o cobro al monedero. La tarifa por minuto es configuración obligatoria; se genera enlace simulado. El reporte de cierre es obligatorio para finalizar sesión/reserva.
- **Soporte:** el estudiante crea tickets; asignación, respuesta y cierre tienen permisos definidos. El SLA se calcula con umbral documentado de 24 horas y hay endpoint de reporte.
- **Eventos:** entrantes `NivelProgresoActualizado`, `TutorHumanoSolicitado` y `RiesgoAbandonoDetectado` se registran con idempotencia por `eventId`; se actualiza avance o se crean tickets. `SuscripcionActivada` se produce tras commit pero solo se escribe en log. Endpoints internos exponen perfil reducido y suscripción.

## 7. Estado de pruebas y despliegue

El reporte de integración fase 3 fechado el 28 de noviembre de 2026 reporta **162 pruebas** pasando con JDK 21.0.12.1 y H2, cubriendo dominio, servicios, integración HTTP y adaptadores Auth0/Stripe. Esta cifra es la evidencia documental más reciente, no una ejecución de esta revisión. Las pruebas no requieren MySQL y construyen el esquema desde entidades JPA. No se ha acreditado:

- arranque con migraciones V1–V3 y `ddl-auto=validate` contra MySQL 8.0.16+ real (el reporte fase 0 validó V1 en H2, no en MySQL; las fases posteriores también dejan pendiente MySQL real);
- ejecución real de Checkout/webhook con Stripe CLI y un tenant Auth0 configurado;
- pruebas de concurrencia sobre MySQL para reservas, eventos duplicados y monedero;
- pipeline de CI, imagen de contenedor, manifiestos o estrategia de despliegue y observabilidad de producción.

La documentación orienta a ejecutar `mvnw test`; esta revisión no ejecutó comandos de pruebas.

## 8. Limitaciones y riesgos abiertos observados

### Operación y producto

- Stripe Checkout y webhook están implementados, pero no hay reembolsos automáticos ni evidencia de validación de extremo a extremo con Stripe. El proveedor de videollamada sigue simulado.
- No hay cancelación de reserva, ausencia, extensión, reembolso ni liberación de cargo.
- No se modela disponibilidad declarada/bloqueo de horarios de tutor. Con membresía la cobertura de sesiones es ilimitada.
- No se guardan inicio y fin reales ni incidencias de las clases; la facturación usa minutos reservados.
- El cierre de sesión se permite una vez iniciada, sin verificar el fin real.
- El soporte almacena una respuesta, no un hilo; no hay alertas previas al vencimiento del SLA.
- No existe flujo para dar de alta otro ADMIN ni recuperar/provisionar acceso de una cuenta staff de manera autónoma desde la aplicación; el enlace de contraseña inicial para tutor/asesor depende de Auth0 Management API configurada.
- La alerta por siete días de inactividad descrita en requisitos no está implementada; tampoco se instrumenta actividad de acceso para esa regla.

### Integración

- No hay broker ni outbox, reintentos gestionados ni reconciliación de eventos salientes. Si falla el publicador después del commit, `SuscripcionActivada` queda solo en logs.
- `PreguntaRespondida` no se implementó. No hay caché Redis.
- `occurredAt` no se conserva ni se usa para ordenar; un evento de avance antiguo puede sobrescribir uno reciente.
- Riesgo de abandono repetido puede generar varios tickets abiertos si los eventos tienen distintos `eventId`.
- La API key es única/compartida, sin rotación ni identidad por consumidor, según el cierre de fase 6.

### Seguridad, datos y operación

- Los permisos de asesor no siempre restringen a sus estudiantes asignados.
- Se puede guardar contexto de conversación (hasta 2000 caracteres) en tickets. No se encuentra política de retención, eliminación o enmascaramiento definida; esto es especialmente relevante porque la plataforma atiende estudiantes posiblemente menores.
- Fechas de negocio usan `LocalDateTime` sin zona horaria explícita; despliegues con JVM/DB en zonas distintas pueden desfasar SLA y agenda.
- Historiales y listados carecen de paginación.
- El DDL tiene cascadas que pueden borrar expediente/auditoría y movimientos al eliminar estudiantes físicamente.
- Los cierres de fases reportan riesgos de creación concurrente de monedero/expediente, idempotencia concurrente de eventos y falta de pruebas de concurrencia en MySQL.

## 9. Decisiones que conviene cerrar antes de comprometer alcance

Estas preguntas derivan de inconsistencias o ambigüedades consignadas en la documentación; no se resuelven en este informe:

1. ¿Qué requisitos del Plan Maestro / Requerimientos entran en el siguiente release y cuáles quedan fuera del prototipo?
2. ¿Qué reglas comerciales se aplican a cancelación, reembolso, retención de saldo, uso de membresías y cobro por duración real?
3. ¿Cómo se declara disponibilidad de tutores y quién puede modificarla?
4. ¿Qué alcance debe tener el acceso de asesor, tutor y ADMIN a expedientes, datos académicos y financieros?
5. ¿Cuál es la política de consentimiento, minimización, retención y eliminación de datos personales y contexto conversacional de estudiantes menores?
6. ¿Cuál es el mecanismo de provisión de asesores/administradores y ciclo de credenciales?
7. ¿Se adopta un broker/outbox para eventos? ¿Cómo se gobiernan reintentos, orden, duplicados y retención de eventos procesados?
8. ¿Qué flujo de migraciones reemplaza el DDL destructivo para ambientes persistentes?

## 10. Candidatos de trabajo para nuevos sprints

La siguiente lista es un inventario para refinamiento, no una priorización aprobada ni una especificación cerrada. El equipo debe seleccionar con los responsables de producto y arquitectura:

| Línea candidata | Resultado verificable posible | Dependencias/decisiones |
|---|---|---|
| Validación técnica de plataforma | Repetir la suite con JDK 21 como validación de mantenimiento y registrar el entorno. | Versión de JDK y configuración segura. |
| Validación de persistencia | Aplicar V1–V3 en MySQL 8.0.16+ real con `ddl-auto=validate`, documentar versiones y resolver discrepancias. | Instancia MySQL de prueba y configuración segura. |
| Autorización y privacidad | Matriz de permisos revisada e implementada; política aprobada para contexto de tickets, retención y eliminación. | Decisiones de negocio/privacidad y pruebas por rol. |
| Ciclo de reserva y finanzas | Reglas definidas e implementadas para cancelación, liberación/devolución, no asistencia, medición real y trazabilidad entre cargo y reserva. | Reglas comerciales y posibles cambios de esquema. |
| Disponibilidad de tutor | Modelo y API de disponibilidad, bloqueos y validación de horarios acordes al producto. | Reglas de horario, zona horaria y edición por tutor/administrador. |
| Integración confiable | Publicación asíncrona confiable para eventos salientes y política de reintentos/orden/duplicados. | Broker objetivo, outbox, operación y contrato con agente IA. |
| Operabilidad de API | Manejo consistente de errores de parámetros, paginación y controles de consultas/historiales. | Contrato REST y compatibilidad con consumidores. |
| Provisión administrativa | Flujo controlado de alta de asesor/administrador, credenciales iniciales y recuperación/cambio. | Política de identidad y permisos administrativos. |

## 11. Mapa documental para el siguiente sprint

- Requisitos funcionales y no funcionales: `docs/Requerimientos.pdf`, `docs/IPSI.pdf`, `docs/Plan Maestro Integral de iaTutorEDU.pdf`.
- Diseño: `docs/Entregable 3 - Diseño.pdf` y `docs/analisis/ANALISIS_TECNICO.md`.
- Fases y decisiones del prototipo: `docs/analisis/FLUJO_TRABAJO.md` y `docs/analisis/CIERRE_FASE_3.md` a `CIERRE_FASE_6.md`.
- Contratos de pruebas manuales: `docs/pruebas/PRUEBAS_INSOMNIA.md`.
- Esquema de ejecución: `src/main/resources/db/migration/V1__init_schema.sql` a `V3__stripe_payments.sql`; DDL de referencia (desactualizado): `docs/database/schema.sql`.
- Reportes actuales de integración: `docs/FLUJO_AGENTES_AUTH0_STRIPE.md` y `docs/reportes_integraciones/fase0.md` a `fase3.md`.
- Instrucciones de trabajo: `AGENTS.md`.

## 12. Criterio de mantenimiento de este documento

Actualizar este estado después de cada sprint que cambie módulos, contratos, esquema, decisiones técnicas o cobertura de requisitos. Para registrar una función como terminada, contrastar el código y las pruebas con el requerimiento aplicable; para registrar compatibilidad de base/runtime, dejar evidencia de las versiones y ejecución utilizadas.
