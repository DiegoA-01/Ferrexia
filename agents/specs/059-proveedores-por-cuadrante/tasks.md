# Tasks 059

Rama `feature/proveedores-por-cuadrante` · Migración V78 · Alcance: partes B, C y D (la parte A queda fuera, D41 no
aplica). Una task a la vez, con sus pruebas; se marca `[x]` solo si pasan.

- [x] T1 (persona, 2026-12-11: D43, D44, D60, D61 y D62 = a; spec aprobada): tomar D43, D44, D60 (pesos iniciales y cómo se guardan), D61 (mínimo 70) y D62 (qué es un
      periodo); confirmar D42 como comportamiento actual; aprobar la spec. Si alguna decisión cambia, corregir
      spec y plan antes de T2.
- [x] T2: `V78__proveedores_por_cuadrante.sql` (tablas, columnas, siembra de pesos y checklist, permisos con
      ADMIN_SISTEMA, eventos); entidades con `@TenantId` y Javadoc; `Cuadrante.criticidad()` y `masCritico`;
      constantes de permisos, eventos y auditoría; siembra en `EmpresaAltaService.sembrarAdministrador` (alta y
      "Agregar sede"). `./mvnw clean test` arranca con la V78.
- [x] T3 (Parte B): `PesosCalificacionService` (vigentes, cambiar versionado, historial, mínimo),
      `IndicadoresEvaluacion.scorePonderado`, `EvaluacionProveedorService.registrar` con productos de la orden
      (cuadrante más crítico, versión de pesos, `version_calculo = 2`), endpoints de pesos y mínimo; pruebas.
- [x] T4 (Parte C): `PeriodoProveedorService` + `PeriodoProveedorJob` (mes anterior, idempotente), apertura del plan,
      racha de dos periodos (D62), marca y salida automática; `PlanMejoraService` (manual, actualizar, comunicar por
      `AvisoProveedorService` sin datos internos, cerrar, quitar marca); endpoints; pruebas.
- [x] T5 (Parte C + 054 T6): invitación automática sin observados, alertas, autorización con permiso y
      justificación en `rfq_proveedor` y auditoría, bloqueo en `abrir`; elegibles de la solicitud con razón y
      rechazo de SIN_CATEGORIA al guardar; pruebas. Al terminar, marcar la T6 de `054-antibot-en-docker/tasks.md`
      como resuelta por la 059.
- [x] T6: calendario de evaluaciones (frecuencia por cuadrante, pendientes) y revisiones con percepción (solo
      estratégico y cuello de botella); endpoints; pruebas.
- [x] T7 (Parte D): precios objetivo y máximo en `rfq_linea` solo por `/api/rfqs/{id}/negociacion` (nunca en
      `RfqLineaResponse`), ofertas sobre el máximo con la RFQ cerrada, checklist copiado en `abrir` y marcado,
      plantilla; prueba explícita de que el enlace público y el portal no los exponen; pruebas.
- [x] T8: `AislamientoEmpresasTest`: un caso por tabla y endpoint nuevos (pesos, mínimo, periodos, planes,
      revisiones, observación, negociación, checklist, plantilla, elegibles de la solicitud, invitar observado ajeno,
      job por empresa).
- [x] T9: Front: `npm run api:tipos`; "Pesos para comparar cotizaciones" (título) y "Pesos para calificar
      proveedores" (con mínimo y plantilla); ficha del proveedor (chip, pestaña Calificación); Calendario de
      evaluaciones; Planes de mejora; RFQ (observados, justificación, tarjeta Negociación, marca en el análisis);
      solicitud con razones; `conPermiso`; términos en `agents/glosario.md`; Vitest.
- [ ] T10: demo (proveedor bajo 70 dos meses, plan comunicado, RFQ con y sin el observado); `./mvnw clean verify`
      con doclint y `npm test`; revisión en Docker con el Dueño y el jefe de compras; marcar criterios; índice y
      `PROGRESS.md`.
