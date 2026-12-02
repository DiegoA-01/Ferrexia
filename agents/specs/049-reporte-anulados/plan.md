# Plan 049

Rama `feature/reporte-anulados`, sacada de `develop`. Sin migración.

## Lo que hay hoy (revisado el 2026-12-01)
- `venta` guarda `estado = 'ANULADA'`, `anulada_en`, `motivo_anulacion`; las anulaciones de turno cerrado (spec 029)
  quedan con su autorizador.
- `CajaReporteService` y `TableroVentasResumenService` ya cuentan anuladas por fecha de anulación; no hay listado.
- Ventas › filtro "Anuladas" existe, pero sin quién anuló ni motivo como columnas y sin totales.

## Backend
1. `GET /api/reportes/ventas/anuladas` con filtros (desde, hasta, caja, cajero, anuladoPor, sede) y página; totales en
   Java. Consulta por fecha de anulación dentro de la empresa.
2. Exportación Excel y PDF con el mismo filtro.

## Frontend
1. Pestaña o pantalla Reportes › Anulaciones con filtros rápidos, tabla, totales y detalle en ventana flotante.

## Pruebas
- Filtros por fecha de anulación (no de venta); totales; permisos; fuga entre empresas.
