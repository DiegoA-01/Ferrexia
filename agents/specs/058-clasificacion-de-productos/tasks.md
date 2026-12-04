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
Detalle en `plan.md` › "Backend › Entrega B", puntos 10 a 13. Orden: T10-b, T11, T12, T13 (usa lo de T12), T14, T15.
- [x] T10-b: La persona toma D51 (estado de un CZ "bajo pedido") y D52 (historia de 12 meses en la demo): las dos
      tomadas el 2026-12-04 con la recomendada (a); el plan ya va escrito con ellas, no hay que corregirlo
- [x] T11: `CalculoContrato.proveedorPuedeOperar()` y `puedeEmitirse()` con el proveedor; `proveedorHabilitado` en
      `OfertaContratoResponse`; `CalculoContratoTest` (nuevo) y `ContratoServiceTest`; front: "Ruta sugerida" en el
      detalle de `aprobaciones` y `?solicitud=` en `orden-directa`; Vitest
- [x] T12: Reabastecimiento con ABC-XYZ (D48, D51): `ClasificacionService` inyectado, `seguridadPorClase`,
      `esBajoPedido`, `Parametros.bajoPedido`, CZ en `calcular`, cinco campos nuevos en `ReabastecimientoItem`
      (etiquetas solo con `KRALJIC_VER`) y `cantidadProximaCompra`; `ReabastecimientoCalculoTest` ampliado y
      `ReabastecimientoServiceTest` (nuevo); front: columnas, marca y "Elegir todos"; Vitest
- [x] T13: Cronograma: `CronogramaResponse`, `ContratoRepository.activosQueVencenEntre`,
      `ReabastecimientoService.cronograma`, `GET /api/reabastecimiento/cronograma`, pestaña; pruebas del servicio,
      403 sin `REABASTECIMIENTO_VER` y `elCronogramaDeComprasNoSeCruzaEntreEmpresas` en `AislamientoEmpresasTest`
- [ ] T14: Demo con 12 meses en `scripts/sembrar_demo.py` según D52 (los cuatro cuadrantes y AX, AZ, CZ). Hecho:
      `--historia` con salidas partidas por la API y `UPDATE` de fechas (ABC-XYZ). Falta: repartir el residuo de las
      salidas (ver plan, punto 13) y las órdenes por producto, que esperan D53 (propuesta)
- [ ] T15: `./mvnw verify` (doclint), `npm test`, `npm run api:tipos`; revisión en Docker (recalcular, ruta con un
      contrato de proveedor suspendido, plan con CZ, cronograma); criterios de la entrega B marcados; el PR lo abre el
      dueño
