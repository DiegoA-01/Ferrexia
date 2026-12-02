# Plan 044

Rama `feature/categorias`, sacada de `develop`. Sin migración.

## Lo que hay hoy (revisado el 2026-12-01)
- Backend completo: `CategoriaController` (`GET /api/categorias`, `POST`, `PUT /{id}`, `PATCH /{id}/activar|desactivar`,
  permiso `CATALOGO_BASE_GESTIONAR` para escribir), `CategoriaService`.
- Frontend: solo se crea "al vuelo" desde el formulario del producto (`inventario.ts`, `crearCategoria`).
- No hay conteo de productos por categoría en la respuesta.

## Backend
1. `CategoriaResponse` suma `productosActivos` (conteo por categoría en una sola consulta).
2. Desactivar con productos activos → 409 `CATEGORIA_CON_PRODUCTOS` (si no existe ya la regla).

## Frontend
1. Ruta `/app/inventario/categorias`, opción en el menú de Inventario (`core/navegacion/menu.ts`).
2. Pantalla con lista, buscador, ventana de alta y edición, activar y desactivar según permiso.

## Pruebas
- Backend: conteo de productos y regla de desactivar; prueba de fuga entre empresas del conteo.
- Frontend: crear, renombrar, desactivar bloqueado con productos, solo lectura sin permiso.
