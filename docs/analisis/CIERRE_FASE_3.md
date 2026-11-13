# Cierre de Fase 3 — CRM y expedientes de estudiantes

**Fecha:** 12-nov-2026  
**Estado:** implementada en el prototipo.  
**Alcance:** expediente CRM, supervisión de asesor y ciclo de metadatos documentales.

## Trabajo completado

- Se creó el estado CRM independiente de `ESTUDIANTE.estatus`, con los estados `NUEVO`, `EN_REVISION`, `DOCUMENTACION_PENDIENTE`, `ENTREVISTA`, `APROBADO`, `ACTIVO`, `INACTIVO` y `EGRESADO`.
- Se validan las transiciones de estado y se persiste su historial con actor, fecha y observación. `EGRESADO` es terminal.
- Se agregó un asesor asignado opcional por expediente. ADMIN asigna; el asesor asignado y ADMIN pueden actualizar el expediente y verificar documentos.
- El estudiante puede consultar su propio expediente y registrar/consultar metadatos. Se guardan nombre, tipo, estado de revisión, responsable y fechas; no se almacenan archivos.
- Para aprobar se requiere al menos un documento y que todos los documentos registrados estén verificados. No se exige una categoría documental concreta porque los documentos funcionales no la especifican.
- Se agregaron los endpoints CRM descritos en `FLUJO_TRABAJO.md`.
- Se actualizaron los dos scripts SQL del prototipo y se comprobó que permanecen idénticos.
- Se excluyó por completo la alerta automática por inactividad. No se añadió registro de inicio de sesión ni se reutiliza el timestamp de chat como actividad de acceso.

## Verificación

La suite Maven pasó con **41 pruebas, 0 fallos y 0 errores**, incluyendo pruebas de dominio, autorización de estudiante/asesor y flujos HTTP con H2 en modo MySQL.

Las pruebas generan el esquema desde las entidades JPA. No validan el DDL contra una instancia MySQL real. El runtime disponible fue Java 26 y Maven compiló con `--release 21`; falta repetir la validación con una instalación Java 21 antes de producción.

## Bugs y limitaciones existentes

1. **El DDL de arranque es destructivo.** `schema.sql` desactiva claves foráneas y elimina tablas antes de recrearlas. Ejecutarlo en una base con datos los borra. No usarlo como actualización de una base existente.
2. **No hay migraciones versionadas.** Una base existente con el esquema anterior no tendrá `CRM_EXPEDIENTE`, `CRM_TRANSICION` ni los nuevos campos de `DOCUMENTO`; con `ddl-auto=validate`, la aplicación no iniciará hasta aplicar una migración equivalente.
3. **Las cascadas pueden borrar el expediente y su auditoría.** La relación del estudiante con el expediente conserva el `ON DELETE CASCADE` del modelo. Una eliminación física de estudiante también elimina sus transiciones y documentos relacionados.

## Bugs potenciales y riesgos pendientes

1. **Compatibilidad MySQL sin comprobar.** Las pruebas H2 confirman el mapeo JPA, pero no se arrancó el servicio contra MySQL con `ddl-auto=validate`. Tipos, longitudes y restricciones del script deben verificarse antes de usar la base real.
2. **Runtime Java 21 sin comprobar.** La compilación limita el bytecode a Java 21, pero esta ejecución usó Java 26. Conviene ejecutar la suite también con JDK 21.
3. **Creación diferida del expediente.** El expediente se crea al consultar por primera vez el recurso CRM o al registrar/cambiar datos CRM; el registro de identidad por sí solo no lo crea. Si el proceso de onboarding requiere expediente inmediatamente al registrar al estudiante, habrá que integrar ambos casos de uso.
4. **Documentos obligatorios no catalogados.** La regla actual verifica que exista al menos un documento y que todos los registrados estén verificados; un conjunto concreto de tipos obligatorios podría requerir una regla adicional.
5. **Cambios de asesor sin historial propio.** Se almacena el asesor actual, pero no una bitácora de asignaciones y reasignaciones. La auditoría implementada cubre transiciones del estado CRM.
6. **Creación concurrente del expediente.** Dos primeras solicitudes simultáneas podrían competir por la restricción única de un expediente por estudiante; una podría recibir conflicto y necesitar reintento.
7. **Transiciones iniciales.** La matriz implementada está documentada en `FLUJO_TRABAJO.md`; si la operación requiere transiciones adicionales, deberán aprobarse y añadirse con sus reglas.

La ausencia de alertas de inactividad y el almacenamiento exclusivo de metadatos son decisiones explícitas del alcance actual, no bugs.
