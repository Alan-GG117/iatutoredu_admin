# Estado actual del proyecto iaTutorEDU

**Corte de revisión:** 27 de noviembre de 2026  
**Alcance:** revisión estática de la documentación, código fuente, configuración, pruebas y DDL del repositorio.  
**Propósito:** servir como insumo para definir y priorizar nuevos sprints. No reemplaza los requisitos ni aprueba cambios de alcance.

## 1. Resumen ejecutivo

El repositorio contiene el prototipo del microservicio administrativo de iaTutorEDU. Está implementado como un monolito modular Spring Boot con arquitectura hexagonal y seis módulos de negocio: identidad, académico, CRM, finanzas, operaciones e integración. La API REST está versionada en `/api/v1`; la persistencia objetivo es MySQL y el esquema actual tiene 24 tablas.

La documentación de cierre registra las fases 0 a 6 como implementadas en el prototipo y reporta 110 pruebas pasando al cierre de la fase 6. Esa verificación se hizo con H2 en modo MySQL, no con MySQL real ni con JDK 21. El alcance es todavía de prototipo: pagos y enlaces de videollamada simulados, publicación de eventos a log sin broker, ausencia de migraciones y decisiones funcionales pendientes alrededor de cancelaciones, disponibilidad, datos y permisos.

**Lectura para planificación:** el siguiente sprint debería comenzar por elegir y acotar una línea de trabajo con base en los riesgos y decisiones pendientes de este documento. No asumir que todos los requisitos de los documentos fuente están cubiertos ni que una fase documentada como implementada equivale a estar lista para producción.

## 2. Contexto y fuentes revisadas

El sistema aquí revisado es el backend administrativo, no el agente conversacional/RAG ni el frontend. Las fuentes funcionales y de diseño declaradas por el repositorio son `docs/Requerimientos.pdf`, `docs/Entregable 3 - Diseño.pdf`, `docs/Plan Maestro Integral de iaTutorEDU.pdf` y `docs/IPSI.pdf`. Para contrastar la implementación se revisaron `README.md`, `docs/analisis/ANALISIS_TECNICO.md`, `docs/analisis/FLUJO_TRABAJO.md`, cierres de fases 3 a 6, controladores, servicios, adaptadores de persistencia, configuración y scripts SQL.

Las cifras de pruebas y el estado de fases indicados aquí son los reportados en esos documentos; esta revisión no ejecutó la suite ni conectó el sistema a una base de datos. Las observaciones sobre el código se refieren al contenido presente al momento del corte.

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
| `finance` | Catálogo de membresías, compras/suscripción derivada, pagos simulados, monedero y movimientos. |
| `operations` | Reservas de tutoría, sesiones, enlaces simulados, informe de cierre, tickets y métricas SLA. |
| `integration` | Contratos y recepción idempotente de eventos entrantes, endpoints internos de consulta y publicación saliente a log. |
| `shared` | Seguridad común, contexto de usuario y manejo de errores. |

### Tecnologías y configuración

- Java con nivel de compilación objetivo 21; Spring Boot y Maven Wrapper, según `pom.xml` y `README.md`.
- Spring MVC, Spring Data JPA, Spring Security, OAuth2 Resource Server, Bean Validation y Connector/J de MySQL. Pruebas con JUnit 5, Mockito, MockMvc y H2.
- Base objetivo MySQL 8.0.16 o posterior, requerida por las restricciones `CHECK` del DDL.
- `spring.jpa.hibernate.ddl-auto=validate`, `spring.sql.init.mode=never` y Open Session in View desactivado. El arranque no crea ni actualiza el esquema: la base debe prepararse por separado.
- Variables de entorno documentadas: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `JWT_EXPIRATION_SECONDS`, `TUTORING_PRICE_PER_MINUTE`, `TUTORING_MAX_DURATION_MINUTES`, `SESSION_LINK_BASE_URL`, `INTERNAL_API_KEY` y `SERVER_PORT`.
- El archivo de configuración de aplicación tiene cambios locales en el árbol de trabajo al corte. Revisar la configuración de credenciales y valores por defecto antes de usarla fuera del desarrollo local; no incluir secretos en documentación ni en control de versiones.

## 4. Base de datos actual

### Inventario de tablas

`docs/database/schema.sql` se declara como DDL oficial. `src/main/resources/schema.sql` es una copia; al corte ambos archivos tienen el mismo SHA-256. El esquema contiene 24 tablas:

| Área | Tablas | Papel principal |
|---|---|---|
| Identidad | `ROL`, `USUARIO`, `ESTUDIANTE`, `TUTOR`, `ASESOR_ACADEMICO` | Credenciales, rol y perfiles vinculados al usuario. |
| Académico | `MATERIA`, `PLAN_ACADEMICO`, `DETALLE_PLAN`, `PROGRESO_ACADEMICO`, `EVALUACION`, `ACTIVIDAD_TAREA` | Catálogo, plan y materias asociadas, avance, evaluaciones y actividades. |
| CRM | `CRM_EXPEDIENTE`, `CRM_TRANSICION`, `DOCUMENTO` | Estado actual, auditoría de transiciones, asignación y metadatos de documentos. |
| Finanzas | `MEMBRESIA`, `PAGO`, `MONEDERO`, `MOVIMIENTO_MONEDERO` | Catálogo, operaciones de pago, saldo y ledger de movimientos. |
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
- Los movimientos del monedero no guardan referencia explícita a su pago o reserva de origen. Los cargos por reserva son definitivos; no existe flujo de liberar o revertir una retención.
- No existen tablas de disponibilidad de tutores ni auditoría de asignaciones/reasignaciones CRM.
- Los documentos CRM son metadatos, no archivos.
- Los scripts SQL eliminan y recrean las tablas. No son migraciones seguras para una base con datos. No se observan migraciones versionadas en el repositorio.
- El DDL y el esquema generado por Hibernate en pruebas son fuentes distintas. H2 prueba entidades y flujos, pero no asegura compatibilidad completa de tipos, `CHECK`, enums o `ddl-auto=validate` en MySQL.

## 5. API y seguridad

Los controladores exponen rutas bajo `/api/v1`:

| Área | Rutas implementadas observables |
|---|---|
| Identidad | `/auth/register`, `/auth/login`, `/users/{id}`, `/users/tutors` |
| Académico | `/academic/subjects`, `/academic/plans/{studentId}`, `/academic/progress/{studentId}`, `/academic/activities/...`, `/academic/evaluations/...` |
| CRM | `/crm/students/{studentId}` y subrutas `status`, `transitions`, `advisor`, `documents` |
| Finanzas | `/finance/memberships`, `/finance/wallet/...`, `/finance/subscriptions/...`, `/finance/payments/...` |
| Tutorías y soporte | `/tutoring/...`, `/support/tickets...`, `/support/sla` |
| Integración interna | `/internal/events`, `/internal/students/{id}/profile`, `/internal/students/{id}/subscription` |

La documentación describe dos cadenas de seguridad independientes:

1. API pública con JWT Bearer; registro e inicio de sesión son las rutas públicas. Los casos de uso aplican permisos por rol y, en algunos recursos, pertenencia.
2. API interna `/api/v1/internal/**` con cabecera `X-API-Key`, separada de JWT y comparada en tiempo constante.

Los errores comunes usan `ProblemDetail` / `application/problem+json`. Los cierres registran un caso conocido: IDs no numéricos en parámetros de ruta pueden terminar en 500 en vez de 400. La matriz de permisos requiere revisión: los cierres señalan que asesores consultan información de estudiantes fuera de sus expedientes asignados en áreas académica, financiera y operaciones.

## 6. Flujos funcionales presentes

- **Identidad:** registro/login con contraseñas hash; roles base inicializados al arrancar. No hay endpoint de alta de ADMIN o asesor; el README describe un proceso manual en base para crear el primer administrador. El alta de tutor sí existe.
- **Académico:** catálogo y CRUD de materias, creación/edición de plan, estado por materia, avance, actividades y evaluaciones. El agente puede actualizar porcentaje por materia a través del contrato de eventos.
- **CRM:** estados `NUEVO`, `EN_REVISION`, `DOCUMENTACION_PENDIENTE`, `ENTREVISTA`, `APROBADO`, `ACTIVO`, `INACTIVO`, `EGRESADO`; historial con actor/fecha/observación. Aprobar exige al menos un documento y que todos los registrados estén verificados.
- **Finanzas:** recargas simuladas siempre aprobadas; compras de membresía con saldo del monedero; suscripción vigente derivada de compra. El saldo se cambia junto con su movimiento y el código bloquea la fila para operaciones monetarias.
- **Tutorías:** reserva futura, duración mínima de 15 minutos y máximo configurable (240 por defecto); validación de choques y cobertura mediante membresía o cobro al monedero. La tarifa por minuto es configuración obligatoria; se genera enlace simulado. El reporte de cierre es obligatorio para finalizar sesión/reserva.
- **Soporte:** el estudiante crea tickets; asignación, respuesta y cierre tienen permisos definidos. El SLA se calcula con umbral documentado de 24 horas y hay endpoint de reporte.
- **Eventos:** entrantes `NivelProgresoActualizado`, `TutorHumanoSolicitado` y `RiesgoAbandonoDetectado` se registran con idempotencia por `eventId`; se actualiza avance o se crean tickets. `SuscripcionActivada` se produce tras commit pero solo se escribe en log. Endpoints internos exponen perfil reducido y suscripción.

## 7. Estado de pruebas y despliegue

`README.md` y el cierre de fase 6 reportan **110 pruebas** pasando al 13 de noviembre de 2026, cubriendo dominio, servicios con Mockito e integración HTTP con MockMvc/H2. Las pruebas no requieren una instancia MySQL y construyen el esquema desde entidades JPA. No se ha acreditado en la documentación:

- validación de arranque y `ddl-auto=validate` contra MySQL 8.0.16+ real;
- ejecución con JDK 21 (los cierres documentan que se usó JDK 26 y compilación `--release 21`);
- pruebas de concurrencia sobre MySQL para reservas, eventos duplicados y monedero;
- pipeline de CI, imagen de contenedor, manifiestos o estrategia de despliegue y observabilidad de producción.

La documentación orienta a ejecutar `mvnw test`; esta revisión no ejecutó comandos de pruebas.

## 8. Limitaciones y riesgos abiertos observados

### Operación y producto

- Pago y proveedor de videollamada son simulados; no hay Stripe ni sala real.
- No hay cancelación de reserva, ausencia, extensión, reembolso ni liberación de cargo.
- No se modela disponibilidad declarada/bloqueo de horarios de tutor. Con membresía la cobertura de sesiones es ilimitada.
- No se guardan inicio y fin reales ni incidencias de las clases; la facturación usa minutos reservados.
- El cierre de sesión se permite una vez iniciada, sin verificar el fin real.
- El soporte almacena una respuesta, no un hilo; no hay alertas previas al vencimiento del SLA.
- No existe flujo de alta de asesores ni de restablecimiento/cambio de contraseña inicial del tutor.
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
| Validación técnica de plataforma | Arranque y validación del esquema con MySQL objetivo y JDK 21; lista de incompatibilidades corregida/documentada. | Instancia MySQL de prueba, versión de JDK y configuración segura. |
| Gestión de esquema | Migraciones incrementales y procedimiento de actualización de base con datos; dejar el script recreador claramente limitado a inicialización local. | Herramienta y política de migraciones; revisión de datos preexistentes. |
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
- Esquema MySQL: `docs/database/schema.sql`; copia en recursos: `src/main/resources/schema.sql`.
- Instrucciones de trabajo: `AGENTS.md`.

## 12. Criterio de mantenimiento de este documento

Actualizar este estado después de cada sprint que cambie módulos, contratos, esquema, decisiones técnicas o cobertura de requisitos. Para registrar una función como terminada, contrastar el código y las pruebas con el requerimiento aplicable; para registrar compatibilidad de base/runtime, dejar evidencia de las versiones y ejecución utilizadas.