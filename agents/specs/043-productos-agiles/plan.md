# Plan 043

Rama `feature/productos-agiles`, sacada de `develop`. Sin migración.

## Lo que hay hoy (revisado el 2026-12-01)
- `features/inventario/inventario.ts|html`: la lista llama `InventarioService.productos({ categoriaId })` con
  `size=100`, sin texto ni páginas; el backend ya acepta `texto`, `page` y `size` (`GET /api/productos`).
- El formulario de alta y edición está en un panel arriba de la lista (`panel() === 'nuevo'`); `editar(f)` lo llena y lo
  abre, pero no lleva la vista hasta él.
- **Editar no funciona (prueba del 2026-12-01).** Causas a confirmar primero, en este orden:
  1. `crearProducto()` hace `if (this.nuevo.invalid) { markAllAsTouched(); return; }` sin ningún aviso: si un campo del
     producto guardado no pasa la validación de la pantalla, el botón "Guardar cambios" no hace nada visible. Candidatos:
     `codigo` con `maxLength(40)` en la pantalla contra 50 en el servidor; `categoriaId`/`unidadMedidaId` en 0 si la
     categoría o la unidad del producto están inactivas y no vienen en las listas; en variantes, controles heredados
     deshabilitados (`heredados()`).
  2. Respuesta del servidor (400 o 409) que no se muestre.
  3. Permisos: `PUT /api/productos/{id}` pide `PRODUCTO_GESTIONAR`; los botones salen por permiso desde el PR #67.
- `ProductoRequest.codigo` es obligatorio (`@NotBlank` + patrón). `costoReferenciaFecha` es opcional y el servicio usa
  hoy si viene vacío.
- Existe `core/ui/ventana-vidrio.ts` (ventana flotante compartida).

## Backend
1. `ProductoRequest.codigo` opcional. Si llega vacío, `ProductoService.crear` genera el código según D26 y reintenta si
   choca con uno existente.
2. Búsqueda: confirmar que `texto` busca también por código de barras; si no, sumarlo a la consulta.

## Frontend
0. Reproducir el fallo de editar en Docker con el producto de la prueba y corregir la causa; mostrar en la ventana los
   campos que impiden guardar (como `pendientes()` en crear empresa).
1. Buscador con `debounce` y páginas del servidor (`page`, `size=20`); el total sale de `totalElementos`; los filtros
   vuelven a la página 1. La pantalla nunca pide todos los productos.
2. Mover el formulario a `sc-ventana-vidrio` (alta y edición), con bloqueo de cierre mientras se guarda.
3. Quitar "Fecha del costo" del alta (se muestra solo al editar, sin editar).
4. Código: placeholder "Se genera solo si lo dejas vacío".

## Pruebas
- Backend: crear sin código genera uno único; con código repetido sigue el 409; búsqueda por código de barras.
- Frontend: buscador y páginas mandan `texto`, `page` y `size=20`; editar un producto guardado envía el `PUT` y muestra lo
  que falta si algo es inválido; el alta no tiene fecha del costo; crear sin código no lo envía.
- Backend: `GET /api/productos` limita `size` (máximo 100) para que nadie pida toda la tabla.
