# 049 - Reporte de ventas anuladas

**Estado:** Propuesta (reunión 3, 2026-12-01) · **Rama:** `feature/reporte-anulados` · **Depende de:** 019, 029, 034
· **Responsable:** por asignar · **Puntos de la reunión 3:** 11 · **Migración:** no

## Objetivo
Tener en Reportes un historial de las ventas anuladas para revisarlas por fecha, persona y motivo.

## Comportamiento
1. **Reportes › Anulaciones:** lista de ventas anuladas con consecutivo, fecha de la venta, fecha de la anulación, caja,
   cajero, quién anuló, quién autorizó (PIN), motivo, total y si fue del mismo turno o de un turno cerrado.
2. **Filtros:** Hoy, Ayer, Esta semana, Este mes y rango de fechas; además caja, cajero, quién anuló y sede.
3. **Totales:** número de anulaciones y valor total del periodo; anulaciones por persona.
4. **Detalle:** cada fila abre la venta en la ventana flotante (como en Ventas).
5. **Exportar** a Excel y PDF como los demás reportes.
6. **Permiso:** quien tiene `REPORTE_VENTAS_DUENO` (o el permiso de reportes de ventas que corresponda).

## Criterios de aceptación
- [ ] Se listan las anulaciones del periodo con sus filtros y totales.
- [ ] Cada anulación dice quién anuló, quién autorizó y el motivo.
- [ ] Se exporta a Excel y PDF.
