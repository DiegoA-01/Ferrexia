# 043 - Productos: buscador, páginas y ventana para crear y editar

**Estado:** Propuesta (reunión 3, 2026-12-01) · **Rama:** `feature/productos-agiles` · **Depende de:** 001, 026, 028
· **Responsable:** por asignar · **Puntos de la reunión 3:** 1, 3, 4, 7, 13, 14 · **Migración:** no · **Decisión:** D26

## Objetivo
Que la lista de productos sea fácil de recorrer y que crear o editar un producto se haga en una ventana encima de la
lista, con menos campos obligatorios.

## Historias
- Como jefe de compras, quiero buscar un producto por código, nombre o código de barras sin bajar por toda la lista.
- Como jefe de compras, quiero ver los productos por páginas cuando son muchos.
- Como jefe de compras, quiero crear o editar un producto en una ventana emergente y no tener que subir hasta el
  formulario.
- Como jefe de compras, quiero crear un producto sin inventar un código.

## Comportamiento
1. **Buscador (punto 1):** campo "Buscar por código, nombre o código de barras" arriba de la lista de Productos y stock.
   Busca en el servidor mientras se escribe (con pausa corta) y se combina con el filtro de categoría y "Solo bajo el
   mínimo".
2. **Páginas (punto 13):** la lista pide al servidor **20 productos por página** (no se cargan todos, para no sobrecargar
   la base de datos) con "Anterior / Siguiente", el total y la página actual. Buscar, filtrar por categoría o "Solo bajo el
   mínimo" vuelven a la página 1. Hoy trae hasta 100 de una vez y no dice si hay más.
3. **Ventana emergente (punto 3):** "Nuevo producto" y "Editar" abren el formulario en la ventana flotante de vidrio
   compartida (`sc-ventana-vidrio`), con Guardar y Cancelar abajo. Lo de "Nueva categoría" y "Nuevo proveedor" al vuelo
   sigue dentro de la ventana.
4. **Editar arreglado (punto 14):** en la prueba del equipo (2026-12-01) **no se pudo editar un producto ya creado**. Se
   corrige la causa (ver el plan) y, además, cuando algo impide guardar, la ventana dice qué campo corregir (como en
   crear empresa, spec 036) en vez de no hacer nada. Debe funcionar con cada rol que tiene `PRODUCTO_GESTIONAR`, con
   productos generales y con variantes.
5. **Código opcional (punto 4):** si se deja vacío, el sistema lo arma al guardar (D26). Si se escribe, se valida como hoy
   (único en la empresa).
6. **Sin fecha del costo al crear (punto 7):** el campo "Fecha del costo" sale del alta; el sistema guarda la de hoy si
   hay costo. Al editar sigue visible (solo lectura) y las recepciones la siguen actualizando.

## Criterios de aceptación
- [ ] Buscar "cable" muestra solo lo que coincide, junto con la categoría elegida.
- [ ] La lista trae 20 productos por página desde el servidor; con más aparecen páginas y el total.
- [ ] Editar un producto ya creado guarda los cambios (probado con cada rol que gestiona productos).
- [ ] Si algo impide guardar, la ventana dice qué corregir.
- [ ] Crear y editar se hacen en la ventana flotante.
- [ ] Un producto creado sin código queda con uno generado y único.
- [ ] El alta ya no pide la fecha del costo.

## Fuera de alcance
- Categorías en su propio apartado (spec 044).
- Eliminar productos (spec 046).
