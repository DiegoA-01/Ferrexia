# Plan 040

Rama `feature/tablero-nuevo`, sacada de `develop` (`2d4c74c`) el 2026-12-01. Migración **V63**.

## Lo que hay hoy (revisado el 2026-12-01)
- `/app/tablero` → `features/tablero/tablero.ts` (`TableroDueno`), roles `ROLES_TABLERO` con `TABLERO_VER`.
  Consume `GET /api/reportes/tablero?sedeId` (`TableroController`, `TableroService`: gasto, inventario, rotación,
  reabastecimiento) y `GET /api/reportes/tablero/ventas` (`VentaReporteController`, `TableroVentasService`,
  `REPORTE_VENTAS_DUENO`: ventas hoy/mes, ticket, margen, top, por medio, por cajero, diferencia de caja, turnos por
  aprobar).
- `VentaReporteService`: agrupaciones DIA…MEDIO_PAGO (sin HORA); solo CONFIRMADA; totales con ventas, neto y ticket.
- Sin meta de ventas; la configuración de la empresa vive en `empresa` (`Empresa.java`) y se edita en Gestión ›
  Configuración.
- Gráficas a mano con CSS (`tablero.html` `.grafico`); sin librería de gráficas (no se agrega ninguna).

## Backend
1. **V63:** `ALTER TABLE empresa ADD meta_ventas_dia DECIMAL(18,2) NULL` (CHECK > 0 si no es NULL). Entidad, DTO y
   endpoint de configuración de la empresa que ya existen (mismo permiso que edita la configuración hoy), con auditoría.
2. **Resumen del tablero de ventas por periodo:** ampliar `GET /api/reportes/tablero/ventas` con `periodo=HOY|SEMANA|MES`
   y `medio` opcional (o un endpoint nuevo `/api/reportes/tablero/ventas/resumen`, lo que encaje mejor sin romper el
   actual) que devuelva: `neto`, `ventas`, `ticketPromedio`, `anuladas`, `meta` (o null), `promedio30`, `referencia`
   (META|PROMEDIO), `avancePct`, `serie` [{etiqueta, neto}] por hora (HOY) o por día, `porMedio` [{medio, neto}] y
   `pico`. Todo calculado en Java, filtrado por empresa (y sede si se pide). Anuladas = ventas ANULADA del periodo.
3. **Pendientes para el panel:** reutilizar lo que ya existe (turnos por aprobar del tablero de ventas, alertas de
   inventario, pendientes de compras, facturas en revisión); sumar un conteo de pedidos internos abiertos si no existe
   (endpoint liviano con `PEDIDO_INTERNO_VER_TODOS`).

## Frontend
- `features/tablero/` rehecho con el estilo del mockup: encabezado con saludo y pestañas en píldora, medidor SVG,
  barras CSS, chips de medio de pago, tarjetas de vidrio para compras e inventario, panel oscuro de pendientes. Sin
  librerías nuevas. Respeta permisos y módulos como hoy.
- Gestión › Configuración: campo "Meta de ventas diaria (opcional)".
- Tipos regenerados.

## Pruebas
- Backend: resumen HOY/SEMANA/MES con meta y sin meta (promedio 30 días); filtro por medio; anuladas; serie por hora y
  por día; pico; sin VENTAS no se pide; prueba de fuga (empresa B no suma a A; la meta es de cada empresa); V63 en
  `PermisosDeMigraciones` si siembra algo (no debería).
- Frontend: pestañas cambian el periodo; medidor dice "meta" o "promedio"; filtro de medio; panel muestra solo lo
  permitido; bloques de compras e inventario siguen; configuración guarda la meta.

Verificación final: `./mvnw verify`, `npm test`, tipos regenerados, e2e del CI y revisión en Docker.
