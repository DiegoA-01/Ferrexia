# Plan 046

Rama `feature/eliminar-sin-perder-historial`, sacada de `develop`. Migración: la siguiente libre al empezar.

## Lo que hay hoy (revisado el 2026-12-01)
- Productos: `PATCH /api/productos/{id}/desactivar|activar` (inactivo = no se vende ni se pide, sigue visible en
  "Inactivos"). Las líneas de venta, orden y kárdex guardan `producto_id` (FK) y leen el nombre del producto.
- Proveedores: estados PENDIENTE, HABILITADO, RECHAZADO, SUSPENDIDO; no hay eliminar.

## Diseño (según D28)
1. Columna `eliminado_en` (y `eliminado_por`) en `producto` y `proveedor`; las consultas de listas, búsquedas, POS y
   formularios excluyen los eliminados; las de historial no.
2. `DELETE /api/productos/{id}` y `DELETE /api/proveedores/{id}` hacen el borrado lógico con sus reglas (409 con el
   motivo); `POST .../{id}/restaurar` para el Dueño.
3. El código de un producto eliminado se libera para reutilizarse (el único pasa a contar solo los no eliminados).

## Pruebas
- Reglas de stock y documentos abiertos; historial intacto después de eliminar; restaurar; fuga entre empresas.
