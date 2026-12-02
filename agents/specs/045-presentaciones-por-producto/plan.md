# Plan 045

Rama `feature/presentaciones`, sacada de `develop` después de unir la spec de unidades (042). Migración: la siguiente
libre al empezar.

## Lo que hay hoy (revisado el 2026-12-01)
- `unidad_medida` es global (sin `empresa_id`) con `factor_conversion_base`; "Caja x 24" (`CAJA24`) es una unidad común.
- `precio_producto` guarda precio por lista, producto y unidad (D9); el punto de venta lee `otrasUnidades`.
- La rama de la spec de unidades (pendiente de unir) agrega la unidad por línea en el POS y el precio calculado desde la
  unidad del producto.

## Diseño (según D27)
1. Tabla `producto_presentacion` (empresa, producto, nombre, cantidad en unidades del producto, código de barras único
   en la empresa, activo), con `@TenantId`.
2. Las líneas de orden, recepción, venta y pedido de venta aceptan `presentacionId` opcional; el servidor convierte a la
   unidad del producto con su cantidad.
3. Precio por presentación en `precio_producto` (columna `presentacion_id` opcional) y cálculo del valor por unidad en
   Java (dinero con `BigDecimal`).

## Pruebas
- Conversión de cantidades y precios; venta y recepción por caja mueven el stock correcto; código de barras de la caja
  en el POS; fuga entre empresas.
