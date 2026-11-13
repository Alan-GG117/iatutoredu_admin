# Análisis técnico — Tutor-IA / iaTutorEDU

**Estado:** análisis documental previo al desarrollo  
**Fuentes revisadas:** `docs/Requerimientos.pdf` (18-sep-2026), `docs/IPSI.pdf` (10-sep-2026) y `docs/Entregable 3 - Diseño.pdf` (06-oct-2026), además de `AGENTS.md`.  
**Alcance:** síntesis de lo documentado y de las decisiones confirmadas para este análisis: la persistencia relacional del microservicio administrativo se elaborará con MySQL; en este primer prototipo se omite el uso de Stripe y Auth0 como proveedores externos. Las demás decisiones ambiguas se señalan como pendientes.

## 1. Microservicio administrativo

El componente a construir en este repositorio es el **microservicio administrativo** de la plataforma Tutor-IA. La documentación lo describe como un servicio Spring Boot que concentra el modelo de dominio transaccional y las operaciones de gestión. No es el agente conversacional/RAG: ese componente se plantea aparte, en Python/FastAPI.

Responsabilidades administrativas documentadas:

- Identidad/perfiles y acceso por roles: registro, consulta del perfil y datos administrativos de estudiantes, tutores y asesores. Aunque el diseño documental plantea delegar autenticación en Auth0, este primer prototipo lo omite; el mecanismo de autenticación local/de prototipo no queda definido aquí.
- Catálogo de membresías, suscripciones, pagos, monedero y movimientos. Este primer prototipo omite la integración con Stripe; las operaciones de pago documentadas requieren delimitarse para esta etapa.
- Trayectoria académica: materias, planes, detalle del plan, progreso, evaluaciones y actividades.
- Expedientes CRM: solicitudes/documentos, estados del estudiante y seguimiento por asesor.
- Operación humana y soporte: citas/clases, sesiones, informe obligatorio de cierre, tickets derivados de la IA y medición de SLA.
- Recepción/publicación de eventos para sincronizar hechos del agente IA (por ejemplo, progreso, escalamiento y riesgo de abandono).

El diseño propone API REST versionada bajo `/api/v1`, por ejemplo registro, progreso, catálogo de membresías, pagos, monedero, reservas y actualización de expediente. Los endpoints de IA se atribuyen al otro microservicio. El listado de endpoints es ilustrativo/incompleto y contiene formatos dañados por maquetación; no debe tomarse como contrato implementable sin aclaración.

## 2. Reglas de negocio identificadas

### Usuarios, acceso y expedientes

- Un usuario se registra con nombre, correo y contraseña; el correo debe tener formato estándar válido, aceptar cualquier dominio/extensión y ser único en el sistema.
- El diseño de datos asigna un rol y perfiles específicos de estudiante, tutor y asesor. Un perfil especializado se relaciona con un único usuario (`UNIQUE` en `id_usuario`).
- El Plan Maestro propone para CRM los estados **Nuevo, En revisión, Documentación pendiente, Entrevista, Aprobado, Activo, Inactivo y Egresado/Finalizado**, reemplazando/ampliando la secuencia más corta del diseño previo. Se deben revisar solicitudes y documentación; las transiciones no están especificadas.
- El sistema detecta siete días consecutivos de inactividad y avisa al asesor académico.
- El asesor puede revisar diagnósticos de IA y reestructurar manualmente el plan académico.

### Aprendizaje y soporte

- El estudiante realiza diagnóstico al registrarse; el resultado determina nivel/áreas débiles y alimenta un plan personalizado. También puede definir materias/horarios de estudio.
- Las actividades actualizan el avance, al menos global y por materia/tema según los diseños de interfaz y API.
- Al cambiar de nivel se realiza una evaluación y se entrega retroalimentación.
- El agente IA responde consultas, crea ejercicios/quizzes, registra historial y procesa archivos. Se propone RAG sobre material validado, citación de fuentes, enfoque socrático y escalamiento humano cuando la confianza es baja, el material no existe o el estudiante pide ayuda.
- Al cierre de una videoconferencia el asesor debe documentar temas, obstáculos, actividades sugeridas, comprensión y continuidad; los campos son obligatorios.
- Las atenciones manuales deben responderse en menos de 24 horas y el SLA se mide desde apertura hasta cierre.

### Membresías, pagos y citas

- El estudiante elige una membresía antes de pagar. Puede cambiar su suscripción y cancelar un pago, aunque no se especifican reglas de prorrateo, reembolso ni estados de cancelación.
- El monedero permite abonar saldo y cobrar sesiones bajo demanda por minuto; el importe se retiene al reservar tutoría.
- Al agendar, se verifica la suscripción vigente. Con plan activo se descuentan las prerrogativas; en caso contrario se cobra por tiempo utilizado.
- La cita incluye asignatura, disponibilidad del tutor, duración y liga de sesión después de validar pago/beneficio.
- Deben registrarse eventos inalterables de inicio, término, duración e incidencias de las asesorías para respaldar cobros y remuneración docente.

## 3. Entidades y relaciones

El diccionario de datos del diseño propone estas entidades (los nombres/campos son los documentados, no un esquema validado):

| Área | Entidades | Relaciones señaladas o inferibles directamente del diccionario |
|---|---|---|
| Identidad | `rol`, `usuario`, `estudiante`, `tutor`, `asesor_academico` | `usuario.id_rol → rol`; cada perfil especializado tiene `id_usuario → usuario` y unicidad por usuario. |
| Finanzas | `membresia`, `pago`, `monedero`, `movimiento_monedero` | Pago referencia usuario y membresía; monedero referencia estudiante; movimiento referencia monedero. Suscripción como entidad separada no aparece claramente en el diccionario. |
| Académico | `materia`, `plan_academico`, `detalle_plan`, `progreso_academico`, `evaluacion`, `actividad_tarea` | Plan pertenece a estudiante; detalle vincula plan y materia; progreso/evaluación/actividad refieren al estudiante. |
| Operación/soporte | `soporte`, `documento`, `historial_chat` | Soporte referencia estudiante y opcionalmente asesor; documento referencia estudiante. Historial refiere al usuario/estudiante, pero el fragmento del diccionario está incompleto. |

El modelo conceptual también requiere sesiones/citas, disponibilidad de tutor, reservas/retenciones y cierre de sesión por los RF-24 a RF-27, pero esas entidades y sus relaciones no están definidas con suficiente detalle en el diccionario disponible. El agente IA posee por separado conversaciones, base de conocimiento y vectores; la propiedad de esos datos no debe duplicarse en la base administrativa sin decidir un contrato de integración.

## 4. Arquitectura propuesta

- **Estilo:** microservicios; el administrativo aplica Arquitectura Limpia/Hexagonal, con reglas de negocio aisladas de adaptadores de entrada y persistencia. El agente IA usa Pipes & Filters y Strategy para encadenar recuperación, prompts e inferencia intercambiables.
- **Administrativo:** Spring Boot, API REST y persistencia relacional con MySQL. En este primer prototipo se omiten Auth0 y Stripe como proveedores externos. La elección de MySQL y la omisión de esos proveedores quedan confirmadas para esta etapa.
- **Agente IA:** FastAPI/Python; RAG con ChromaDB en la descripción de flujo y con PostgreSQL/pgvector en la sección de datos, Claude como LLM, archivos/materiales en Amazon S3 y Redis como caché.
- **Integración:** REST síncrono solo para datos necesarios en línea (perfil/suscripción); RabbitMQ/Amazon MQ para eventos asíncronos. Se nombran eventos `SuscripcionActivada`, `PreguntaRespondida`, `NivelProgresoActualizado`, `TutorHumanoSolicitado` y `RiesgoAbandonoDetectado`.
- **Despliegue descrito:** frontend Angular como PWA en S3 + CloudFront; API Gateway; servicios en EC2 o ECS; Amazon MQ; RDS; ChromaDB en EC2; Redis/ElastiCache. El texto de la tabla de despliegue está desalineado, por lo que la correspondencia exacta de algunas filas debe verificarse en los diagramas originales.
- **Seguridad/calidad:** JWT y separación de roles; HTTPS y cifrado en reposo; consentimiento de tutor legal para menores; minimización/enmascaramiento de datos antes del LLM; moderación, límites de peticiones, protección de prompts y control de acceso a documentos. El diseño plantea no almacenar números/CVV de tarjeta y usar tokens de pasarela.

## 5. Inconsistencias y decisiones pendientes

1. **Bases de datos y alcance de la decisión:** queda confirmado que la persistencia relacional del microservicio administrativo se elaborará con MySQL, en línea con IPSI. El diseño técnico posterior propone PostgreSQL para el administrativo y PostgreSQL + pgvector para IA, mientras otras secciones indican ChromaDB; esas propuestas documentales quedan en conflicto con la decisión MySQL para el servicio administrativo. La tecnología de persistencia del agente IA y si ChromaDB o pgvector será la fuente vectorial siguen pendientes.
2. **Identidad:** este primer prototipo omite Auth0. Los requisitos piden autenticación basada en tokens y el diseño combina Auth0/OIDC/JWT con un diccionario que incluye `contraseña_hash` y un endpoint que promete token inicial. El mecanismo de autenticación del prototipo y la fuente de verdad de los roles/perfiles quedan pendientes.
3. **Alcance primera versión:** IPSI limita el MVP a web, pocas asignaturas y funciones esenciales; los requisitos enumeran pagos, CRM, monedero, tutorías, SLA, archivos y más. No hay priorización que delimite qué se construye primero.
4. **Planes y suscripciones:** “membresía”, “suscripción” y “beneficios/prerrogativas” se usan como equivalentes, pero el modelo tiene `membresia` y `pago`, sin entidad suscripción ni reglas de vigencia, renovación, cambio, cancelación, reembolso o consumo de sesiones.
5. **Pago y monedero:** requisitos mencionan proveedores alternativos (Stripe, Conekta, Mercado Pago o PayPal), diseño selecciona Stripe. No se define la autoridad final, además hay diferencia entre “cancelar pago” y cancelar suscripción. Retenciones, liberaciones, fallos y tarifa por minuto carecen de reglas.
6. **Agenda y sesiones:** se habla de clases presenciales o remotas, videollamadas, tutores y asesores, pero no se modelan disponibilidad, zona horaria, conflictos, cancelaciones, ausencias, proveedor de videoconferencia ni generación de liga.
7. **Roles:** los requisitos no funcionales listan estudiante, profesor y administrador; el diseño usa tutor/tutorado y asesor académico, y añade administrador en la API. La matriz de permisos no está definida.
8. **Integración de pagos:** este primer prototipo omite Stripe, pese a que los documentos lo seleccionan como pasarela (y los requisitos mencionan también Conekta, Mercado Pago o PayPal). Las operaciones de pago, suscripciones y monedero aparecen en los requisitos, pero no se define si en el prototipo se excluyen, se simulan o se registran sin cobro real; esto debe acotarse antes de implementarlas.
9. **CRM y estados:** la documentación enumera estados, pero no define por completo transiciones, permisos ni documentos obligatorios. Para el primer prototipo se acordó separar el estado del expediente de `ESTUDIANTE.estatus`, usar los estados del Plan Maestro, mantener un asesor asignado opcional, auditar transiciones y verificar todos los documentos registrados antes de aprobar (al menos uno). La tabla no enumera tipos documentales obligatorios.
10. **Seguimiento académico:** progreso aparece como porcentaje global en el diccionario, mientras la API y pantallas piden avance por materia/nivel/tema. No se especifica fórmula, granularidad ni evento que acredita una actividad.
11. **Diagnóstico/evaluación:** diagnóstico al registrarse, plan generado y evaluación automática al cambiar de nivel están descritos, pero no se define cómo se determina el cambio de nivel, calificación, versión de prueba ni relación entre diagnóstico/evaluación/plan.
12. **Historial y privacidad:** RF-17 permite buscar, retomar y eliminar conversaciones; monitoreo del diseño propone revisión de muestras por tutores. No hay política de retención, borrado efectivo, consentimiento ni tratamiento de datos para auditoría.
13. **Requisitos no funcionales sin parámetros:** concurrencia se expresa como “X”; disponibilidad 99.9% y primera palabra <10 s no incluyen método/ventana de medición ni presupuesto de latencia por servicio. Fallback de LLM se requiere, pero se nombra Claude sin proveedor/modelo alterno concreto.
14. **API incompleta/errónea:** tabla de endpoints mezcla métodos HTTP y rutas por maquetación; varios endpoints no cubren RF-07/08/21/22/23/24/26/28/29. El endpoint de chat se etiqueta como asíncrono en arquitectura pero promete respuesta inmediata 200; deben definirse contratos y semántica de eventos.
15. **Diccionario con errores y omisiones:** tipos/PK/FK aparecen corridos en varias tablas; hay erratas (`id_mondero`, `id_estudiate`), campos sin fechas o claves de negocio, y no se describen cita, suscripción, sesión, cierre, disponibilidad o retenciones. Se requiere normalizar el modelo antes de migraciones.
16. **Terminología y alcance institucional:** el objetivo habla de estudiantes de cualquier nivel; problemática/usuarios apuntan a bachillerato y el RNF menciona Prepa en Línea SEP/BUNAM con deslinde institucional. El alcance y los contenidos iniciales requieren definición.
17. **Documentos y versión:** IPSI (10-sep) antecede a Requerimientos (18-sep) y Diseño (06-oct); el diseño parece evolución de decisiones, pero no declara formalmente qué sustituye. Para este análisis se registran ambas variantes y no se elige una por inferencia.

## 6. Contraste de decisiones con el Plan Maestro Integral

Se revisó `docs/Plan Maestro Integral de iaTutorEDU.pdf` para comprobar si resuelve las ambigüedades anteriores. Se excluyeron del contraste las decisiones de tecnología, conforme a la instrucción del proyecto.

### Decisiones definidas o aclaradas por el Plan Maestro

- **Público inicial:** estudiantes de bachillerato en México, con contenidos inicialmente relacionados con Prepa en Línea SEP, Bachillerato Digital CDMX, BUNAM y Colegio de Bachilleres. La expansión a otros niveles queda para una etapa posterior.
- **Flujo de onboarding:** solicitud/registro y entrega de información y documentos; revisión y validación por el asesor; aprobación y activación; asignación de plan académico y membresía. El asesor crea la cuenta en el flujo descrito.
- **Estados CRM:** propone `Nuevo`, `En revisión`, `Documentación pendiente`, `Entrevista`, `Aprobado`, `Activo`, `Inactivo` y `Egresado/Finalizado`. Esto amplía y modifica la secuencia anterior, pero aún no especifica transiciones permitidas ni responsables por transición.
- **Membresías:** propone los nombres Bronce, Plata, Oro, Diamante y PLUS, con vigencia semestral. Los beneficios exactos, precios y cantidad de opciones PLUS no están resueltos.
- **Reserva:** define pasos generales: elegir materia/tutor, consultar disponibilidad, elegir horario/duración, verificar cobertura de membresía o saldo, confirmar y recibir enlace. No define las reglas operativas de disponibilidad, cancelación ni videollamada.
- **On-demand:** define un mínimo de 15 minutos y la regla inicial de calcular sobre los minutos reservados/bloqueados. El precio por minuto permanece como `$?? MXN`; el documento reconoce como pendientes las cancelaciones, ausencias y extensiones.
- **Inactividad:** confirma la alerta al asesor después de siete días sin ingreso y describe el seguimiento que debe realizar.
- **SLA de soporte:** confirma respuesta humana en menos de 24 horas y precisa registrar creación, asignación, tutor responsable, primera respuesta, resolución y cumplimiento.
- **Cierre de sesión:** amplía los datos a documentar por el tutor: trabajo realizado, dificultades, recomendaciones, tareas, dominio y necesidad de seguimiento.
- **Expediente:** amplía el expediente 360° con información personal/académica, institución, documentos, entrevista, plan, membresía, pagos, sesiones, actividad, desempeño, resultados IA, intervenciones e incidencias.
- **Privacidad y operación legal:** identifica aviso de privacidad, términos, consentimiento, retención/eliminación, manejo de datos de menores, pagos/cancelaciones/reembolsos y explicación del uso de IA como políticas necesarias; no define sus reglas concretas.

### Decisiones que continúan ambiguas

1. **Autenticación del prototipo:** registro e inicio de sesión están contemplados, y el nuevo plan agrega recuperación de contraseña, pero no define el mecanismo, gestión de credenciales, emisión/validación de tokens ni controles de acceso concretos. Auth0 sigue omitido para el primer prototipo.
2. **Roles y permisos:** aparecen estudiante, tutor, asesor y administración, pero no hay matriz de permisos ni límites de acceso a datos y acciones.
3. **Alcance funcional del prototipo:** el plan menciona un MVP amplio (onboarding, CRM, membresías/pagos, reservas, tutor humano y Tutor IA básico), pero también distribuye funciones por etapas y recomienda validar el negocio primero. No establece un alcance funcional cerrado para este repositorio.
4. **Modelo económico:** siguen sin definirse precios, beneficios y límites de cada membresía, precio por minuto, pago a tutores y economía unitaria. Son datos expresados como `??` o como entregables previos al lanzamiento.
5. **Cobros en el prototipo:** Stripe y Auth0 se omiten por decisión del proyecto; el plan enumera proveedores alternativos, pero no determina si durante el prototipo los cobros se excluyen, simulan o registran sin transacción real.
6. **Membresías y consumo:** aunque se determina periodicidad semestral y cobertura por beneficios, faltan beneficios concretos, créditos/derechos, renovación, cancelación, reembolso, prorrateo y efectos del cambio de plan.
7. **Monedero y reservas:** falta definir retención/liberación de saldo, cálculo ante cancelación, ausencia, extensión o exceso de duración, devolución/ajuste y falta de saldo. El mínimo de 15 minutos y el cobro sobre minutos bloqueados sí quedan indicados, pero el importe no.
8. **Estados CRM:** el catálogo de estados se amplía, pero no hay máquina de estados, transiciones válidas, reglas de aprobación/rechazo, documentos obligatorios ni tratamiento de entrevista y egreso.
9. **Agenda y sesiones:** falta precisar zonas horarias, conflictos, duración mínima/máxima, cancelación, inasistencia, extensión, sesiones presenciales frente a remotas y condiciones para emitir/invalidar el enlace.
10. **Seguimiento académico:** se menciona diagnóstico, plan, dominio y progreso, pero faltan fórmula y granularidad del avance, criterios de evaluación/cambio de nivel y reglas para asignar o modificar planes.
11. **Derivación humana:** se establece una cola/foro y un SLA menor de 24 horas, pero falta definir prioridad, asignación, escalamiento por vencimiento, cierre y diferencia entre atención asíncrona y reserva síncrona.
12. **Privacidad y retención:** las políticas requeridas están identificadas, pero faltan periodos y reglas de retención/borrado, consentimiento aplicable, tratamiento de historiales/documentos y condiciones de revisión humana.
13. **Contratos operativos/API:** no se especifican payloads, estados de respuesta, eventos, idempotencia, reintentos ni responsabilidades para las automatizaciones (registro, pago, reserva, sesión, alerta y derivación).
14. **Intervención del tutor/asesor:** el documento asigna tareas de onboarding, seguimiento y cierre de sesión, pero no define cuándo se asigna un asesor/tutor, carga de casos ni permisos sobre el expediente.
## 7. Conclusión para el inicio del desarrollo

La comprensión más consistente es que este repositorio debe alojar el **backend administrativo Spring Boot**, dueño de usuarios/perfiles administrativos, membresías y pagos, trayectoria, CRM, citas y soporte; el agente IA es un servicio externo que intercambia datos y eventos. La arquitectura de referencia es hexagonal; la persistencia relacional administrativa será con **MySQL**, y la integración entre servicios propuesta usa REST/RabbitMQ. Para este primer prototipo se omiten **Stripe y Auth0**; el alcance concreto de pagos y el mecanismo de autenticación del prototipo requieren definición. También conviene confirmar alcance MVP, suscripciones, agenda y contratos de integración. Esta conclusión resume los documentos y las decisiones confirmadas por el usuario; no modifica las fuentes.

## 8. Implementación CRM del primer prototipo

La fase 3 guarda metadatos de documentos solamente; la recepción y el almacenamiento de archivos con Amazon S3 se posponen. La alerta automática de siete días sin ingreso se excluye completamente: no se agrega seguimiento de acceso y `HISTORIAL_CHAT.ultima_actualizacion` no se interpreta como último inicio de sesión. El detalle de estados, transiciones, permisos y endpoints implementados está en `docs/analisis/FLUJO_TRABAJO.md`.

## 9. Implementación de finanzas del primer prototipo

Para la fase 4 se decidió que las transacciones sean simuladas, sin pasarela de pago. La suscripción no tiene tabla propia: es la membresía comprada (`PAGO` con `id_membresia`) y vigente durante `MEMBRESIA.duracion_dias`. La membresía se paga con el saldo del monedero (`MONEDERO.saldo_actual`), y la retención de saldo se representa como un `CARGO`. Comprar otra membresía reemplaza la vigente sin prorrateo. La cancelación de pagos (RF-07) y los reembolsos quedan fuera de esta fase. Esto resuelve, para el prototipo, los puntos 4, 5 y 8 de la sección 5 solo en lo relativo a cobros simulados; precios, beneficios y tarifa por minuto siguen pendientes. Detalle en `docs/analisis/FLUJO_TRABAJO.md` y `docs/analisis/CIERRE_FASE_4.md`.

## 10. Implementación de agenda y soporte del primer prototipo

Para la fase 5 se completó el modelo con los cambios mínimos indispensables:
- La reserva guarda materia, horario, duración y cobertura.
- La sesión se liga a su reserva y guarda una liga simulada.
- Se agregó `REPORTE_CIERRE`.
- `SOPORTE` guarda las marcas de tiempo necesarias para el SLA.

Reglas de agenda y cobertura:
- No se modela disponibilidad declarada del tutor: se evita el traslape con sus sesiones existentes.
- Una suscripción vigente cubre la sesión sin límite, porque los beneficios por plan siguen sin definirse.
- Sin suscripción, se retiene del monedero el precio por minuto configurado multiplicado por los minutos reservados.
- Cancelaciones, ausencias, extensiones y videoconferencia real quedan fuera.

Cierre y soporte:
- El informe de cierre lo registra el tutor de la sesión (o ADMIN), no el asesor como dice literalmente RF-24, porque el tutor es quien imparte la sesión.
- Los tickets los atiende el asesor académico, como indica el esquema.

Esto resuelve, para el prototipo, el punto 6 de la sección 5 y parte de las ambigüedades 9 y 11 de la sección 6. Zona horaria, prioridad y escalamiento siguen pendientes. Detalle en `docs/analisis/FLUJO_TRABAJO.md` y `docs/analisis/CIERRE_FASE_5.md`.

## 11. Implementación de la integración con el agente IA del primer prototipo

Para la fase 6 se definieron los contratos de eventos y los puertos, pero sin integrar RabbitMQ.
- El servicio administrativo publica `SuscripcionActivada` mediante un adaptador que solo lo registra en el log.
- Los eventos que publica el agente entran por un endpoint interno protegido con una API key de servicio, que reemplaza temporalmente la cola.
- La dirección de cada evento sigue la tabla de la sección 4 del documento de diseño.

Efectos de los eventos entrantes:
- El avance por materia que reporta el agente se guarda en `DETALLE_PLAN.porcentaje_avance` y determina el estado de la materia. Esto amplía la decisión de la fase 2 (estado por materia) sin cambiar el cálculo del avance global.
- `TutorHumanoSolicitado` (RF-28) abre un ticket de soporte.
- `RiesgoAbandonoDetectado` abre un ticket de prioridad alta asignado al asesor del expediente. Con esto, la alerta de RF-22 se cubre cuando la detección la hace el agente, sin rastrear accesos en este servicio, como se decidió en la fase 3.

Los eventos entrantes son idempotentes por `eventId`. La publicación saliente ocurre después del commit, sin outbox. El contrato y los endpoints están en `docs/analisis/FLUJO_TRABAJO.md`, y los riesgos en `docs/analisis/CIERRE_FASE_6.md`.







