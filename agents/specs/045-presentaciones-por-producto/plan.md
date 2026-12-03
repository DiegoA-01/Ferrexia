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

## Lo que se hizo (2026-12-02, primera parte)
- **V67** `producto_presentacion` (empresa, producto, nombre único por producto, cantidad > 0, código de barras único en
  la empresa, precio propio opcional, activo) y `presentacion_id` en `venta_linea` y `pedido_venta_linea`.
- **Precio (ajuste a D27, sin tocar las listas de precios):** la presentación tiene un precio propio opcional
  (`precio_venta`, solo lo fija quien tiene `PRECIO_GESTIONAR`); si no lo tiene, se cobra el precio de la unidad en la lista
  del cliente × la cantidad que trae. El servidor calcula el precio sugerido, el valor por unidad y el costo de la
  presentación (`PresentacionService`).
- API `GET/POST /api/productos/{id}/presentaciones`, `PUT /{id}`, `PATCH /{id}/activar|desactivar`
  (`PRODUCTO_GESTIONAR` para cambiar; cualquier usuario interno la ve).
- **Venta:** `LineaVentaRequest.presentacionId`; la venta descuenta cantidad × lo que trae, cobra el precio de la
  presentación y la línea muestra su nombre ("Caja de 50") en la cotización, la venta y el pedido de venta.
- **POS:** el buscador devuelve las presentaciones con su precio; leer el código de barras de una caja la agrega ya en
  esa presentación (`presentacionLeida`); cada línea tiene el selector unidad / presentaciones; la existencia se
  compara en unidades del producto.
- **Pantalla del producto:** sección "Presentaciones" en la ventana de edición, con precio, valor por unidad y costo.

## Falta (segunda parte)
- Comprar y recibir por presentación (solicitud, orden y recepción).
- Al crear o editar un producto, revisar que su código de barras no lo use ya una presentación (hoy solo se revisa al
  revés).
