# 046 - Eliminar productos y proveedores sin perder el historial

**Estado:** Aprobada (2026-12-02) · **Rama:** `feature/eliminar-sin-perder-historial` · **Depende de:** 001,
031 · **Responsable:** DiegoA-01 · **Puntos de la reunión 3:** 15, 16, 17 · **Migración:** V68
· **Decisión:** D28 (tomada 2026-12-02: borrado lógico)

## Objetivo
Poder quitar un producto o un proveedor que ya no se usa sin borrar su rastro en ventas, compras e inventario.

## Comportamiento
1. **Eliminar producto (puntos 15 y 16):** botón "Eliminar" en el producto, con confirmación "¿Seguro deseas eliminar este
   producto?". El producto queda marcado como eliminado (D28): desaparece de listas, búsquedas, punto de venta y
   formularios, pero las ventas, devoluciones, órdenes, recepciones y el kárdex lo siguen mostrando con su código y nombre.
2. **Reglas del producto:** no se elimina con stock mayor que cero (se pide ajustar primero), ni si está en una
   solicitud, RFQ, orden o pedido de venta abiertos (se dice cuál). Un producto general con variantes elimina también sus
   variantes, con las mismas reglas.
3. **Eliminar proveedor (punto 17):** igual: queda eliminado, no se puede invitar ni comprar, y su historial (órdenes,
   facturas, evaluaciones) se conserva. No se elimina con órdenes abiertas, facturas por pagar o RFQ abiertas.
4. **Quién:** quien tiene `PRODUCTO_GESTIONAR` o `PROVEEDOR_GESTIONAR`; queda en la auditoría.
5. **Recuperar:** quien tiene el permiso de gestionar (el Dueño siempre, D25) ve los eliminados en un filtro y puede
   restaurarlos.

## Criterios de aceptación
- [x] Un producto eliminado no aparece para vender ni comprar, y sus ventas anteriores siguen mostrando su nombre.
- [x] No se elimina un producto con stock o con documentos abiertos.
- [x] Un proveedor eliminado no se puede invitar ni usar en órdenes nuevas; su historial sigue.
- [x] Todo queda en la auditoría y se puede restaurar.

## Fuera de alcance
- Borrado físico de la base de datos (ver D28).
