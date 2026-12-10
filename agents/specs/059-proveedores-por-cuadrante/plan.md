# Plan 059

Rama de construcción por decidir, desde `develop` con la 058 ya mezclada.

## Lo que hay hoy (develop d875089)
- `config_pesos_evaluacion` + `config_pesos_evaluacion_detalle` (V1), `PesosService.vigente` usa
  `findFirstByEmpresaIdAndActivoTrueOrderByVigenteDesdeDesc` (una sola versión activa por empresa).
- `MotorComparacion` (PRECIO, ENTREGA, GARANTIA, HISTORIAL, CALIDAD, RIESGO); `AnalisisService` guarda la versión.
- `IndicadoresEvaluacion.score()`: promedio simple de 6 indicadores; `EvaluacionProveedor` guarda el score.
- `RfqService.validarInvitados` (invitación por categoría y elegidos por el solicitante), función "Quitar" (PR #88).
- `aviso_proveedor` (V66), página pública `/api/publico/cotizar/{token}`.

## Base de datos (V78 o la siguiente libre, D50)
```sql
ALTER TABLE config_pesos_evaluacion
    ADD COLUMN cuadrante ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL;  -- NULL = general
ALTER TABLE rfq ADD COLUMN cuadrante ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL;
ALTER TABLE rfq_linea ADD COLUMN precio_objetivo DECIMAL(18,4) NULL, ADD COLUMN precio_maximo DECIMAL(18,4) NULL;
CREATE TABLE pesos_calificacion_proveedor (id, empresa_id, cuadrante, puntualidad, cantidad, calidad, precio,
    respuesta, incidencias, vigente_desde, vigente_hasta, usuario_id);   -- cada fila suma 100
ALTER TABLE empresa ADD COLUMN puntaje_minimo_proveedor DECIMAL(5,2) NOT NULL DEFAULT 70.00;
ALTER TABLE evaluacion_proveedor ADD COLUMN cuadrante VARCHAR(20) NULL, ADD COLUMN ponderada TINYINT(1) NOT NULL DEFAULT 0;
ALTER TABLE proveedor ADD COLUMN en_observacion_desde DATETIME NULL, ADD COLUMN percepcion VARCHAR(20) NULL;
CREATE TABLE plan_mejora_proveedor (id, empresa_id, proveedor_id, hallazgo, accion, responsable_usuario_id,
    fecha_compromiso, estado, creado_en, cerrado_en);
CREATE TABLE checklist_negociacion (id, empresa_id, cuadrante, item, orden);             -- plantilla
CREATE TABLE rfq_checklist (id, rfq_id, item, cumplido, usuario_id, marcado_en);
-- permisos nuevos + rol_permiso (con ADMIN_SISTEMA); eventos PLAN_MEJORA_ABIERTO y PROVEEDOR_EN_OBSERVACION
```
Todas las tablas nuevas con `empresa_id` (o atadas a una RFQ de la empresa) y su llave foránea.

## Backend
1. `PesosService`: vigente por (empresa, cuadrante) con caída a la general; el análisis pasa el cuadrante de la RFQ.
2. `RfqService`: propone el cuadrante (D41) desde la 058; editable en borrador; precio objetivo y máximo por línea.
   **Revisar que `CotizacionPublicaController` y su respuesta no los expongan.**
3. `IndicadoresEvaluacion.scorePonderado(pesos)` con reparto de pesos sin datos; `score()` se queda para lo viejo.
4. `EvaluacionProveedorService`: cuadrante de la orden, puntaje ponderado, mínimo, apertura del plan.
5. `PlanMejoraService` y job de período (marca y quita "en observación"); aviso por `aviso_proveedor`.
6. `RfqService.validarInvitados`: excluye "en observación" de la automática; elegidos con permiso y justificación.
7. Solicitud: validación previa de invitables (054 T6) con la razón de cada uno.

## Frontend
- Configuración: "Pesos para comparar cotizaciones" (con cuadrante) y "Pesos para calificar proveedores".
- RFQ: cuadrante, precio objetivo y máximo, checklist. Análisis: marca de oferta sobre el máximo.
- Proveedor: plan de mejora, en observación, percepción. Solicitud: aviso de no invitables.
- Menú y botones con `conPermiso`; glosario 052.

## Pruebas
- JUnit: pesos por cuadrante con caída a la general; score ponderado con indicador sin datos; mínimo y dos períodos;
  invitación automática sin observados; precio objetivo ausente en la API pública; fuga entre empresas.
- Vitest de las pantallas; demo con un proveedor bajo el mínimo.
