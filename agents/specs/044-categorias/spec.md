# 044 - Apartado de categorías

**Estado:** Propuesta (reunión 3, 2026-12-01) · **Rama:** `feature/categorias` · **Depende de:** 001, 026
· **Responsable:** por asignar · **Puntos de la reunión 3:** 5, 6 · **Migración:** no

## Objetivo
Manejar las categorías en su propia pantalla, sin tener que estar creando un producto.

## Historias
- Como jefe de compras, quiero crear, renombrar y desactivar categorías desde un apartado propio.
- Como jefe de compras, quiero ver cuántos productos tiene cada categoría.

## Comportamiento
1. **Inventario › Categorías:** pantalla nueva con la lista de categorías (nombre, productos activos, estado), buscador y
   botón "Nueva categoría" (punto 6).
2. **Crear sin producto (punto 5):** "Nueva categoría" abre una ventana con el nombre (y, cuando esté la spec de unidades,
   qué mide su material). El botón "Nueva" del formulario del producto sigue funcionando.
3. **Renombrar y desactivar:** una categoría con productos activos no se puede desactivar (se dice cuántos tiene).
4. **Permiso:** quien tiene `CATALOGO_BASE_GESTIONAR` crea y edita; quien solo ve inventario la ve en solo lectura.

## Criterios de aceptación
- [ ] Existe Inventario › Categorías en el menú, con su lista y conteo de productos.
- [ ] Se crea una categoría sin abrir el formulario de producto y queda disponible en el producto.
- [ ] No se desactiva una categoría con productos activos.

## Fuera de alcance
- Subcategorías.
