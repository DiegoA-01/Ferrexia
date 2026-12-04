# Tasks 058

Detalle de cada paso en `plan.md`. Una task a la vez; se marca `[x]` solo con sus pruebas en verde.

## Antes de programar
- [x] T0: La persona toma D39, D40, D48, D49 y D50 y aprueba la spec (2026-12-04, todas la recomendada); la V74
      queda reservada en `agents/specs/README.md`. Pendiente de esta línea: la 045 (V73) se mezcla en `develop` antes
      del PR de la entrega A

## Entrega 058-A: clasificación y riesgo visibles (V74)
- [x] T1: `V74__clasificacion_productos.sql` (tabla, umbrales en `empresa`, `producto.sin_sustituto`, permisos con
      ADMIN_SISTEMA, evento `FUENTE_UNICA`); `Permisos`, `AccionAuditoria`, `EventoNotificacion`; `./mvnw clean`
- [x] T2: `MotorClasificacionTest` con los casos de "Pruebas" (antes del motor) y `MotorClasificacion`
- [x] T3: Mover `ORDEN_NO_VALIDA` y `EMITIDA` a `reporte/service/SqlCompras` (las pruebas de la 057 siguen en verde);
      `DatosClasificacionRepository` (JDBC con `empresa_id` en cada tabla, `proveedor_categoria` por el proveedor)
- [x] T4: Entidad, repositorio y `ClasificacionService` (recálculo con `FOR UPDATE`, arrastre del manual, corrección,
      quitar corrección, umbrales, auditoría, aviso de fuente única) con `ClasificacionServiceTest`
- [x] T5: `ClasificacionJob` (`app.compras.clasificacion-cron`, apagado en `application-test.yaml`)
- [x] T6: `ClasificacionController` y exportación; pruebas de permisos y módulo
- [x] T7: `ClasificacionIntegracionTest` y la prueba de fuga en `AislamientoEmpresasTest` (puntos 1 a 7 del plan)
- [x] T8: `sin_sustituto` en producto (entidad, request, response, formulario)
- [x] T9: Front: pantalla de clasificación (matriz, lista, detalle, corrección, umbrales, recalcular, exportar), menú
      y botones por permiso, `etiqueta-cuadrante` en solicitud, aprobación y adjudicación, proveedores en riesgo;
      `npm run api:tipos` (hecho a mano en `esquema.ts` y `modelos.ts`); Vitest. Sin etiqueta en la adjudicación: ni la
      bandeja ni el análisis de la RFQ listan productos
- [x] T10: `./mvnw verify` y `ng test` (591) en verde tras mezclar develop (045, V73); revisión en Docker: V74 aplicada y recálculo de 543 productos, todos provisionales (RUTINARIO) porque la demo tiene menos de 3 compras por producto; el PR de la entrega A lo abre el dueño

## Entrega 058-B: uso de la clasificación (sin migración)
- [ ] T11: `CalculoContrato.puedeEmitirse()` exige proveedor que puede operar (`CalculoContratoTest`); ruta sugerida
      en el detalle de la solicitud aprobada
- [ ] T12: Reabastecimiento con ABC-XYZ según D48 (`ReabastecimientoServiceTest` ampliado) y columnas en el plan
- [ ] T13: Cronograma de compras (servicio, endpoint, pestaña, pruebas y caso de fuga en `AislamientoEmpresasTest`)
- [ ] T14: Demo con 12 meses de órdenes en `scripts/sembrar_demo.py` (los cuatro cuadrantes y AX, AZ, CZ)
- [ ] T15: `./mvnw verify`, `npm test`, revisión en Docker, criterios de aceptación marcados; PR de la entrega B
