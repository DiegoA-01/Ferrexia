# Plan 039

Rama `feature/pedido-varios-productos`, sacada de `feature/pedido-crear-solicitud` (`c6a1c09`, spec 038 sin mezclar aún)
el 2026-11-30: cuando la 038 entre a `develop`, se actualiza la rama desde `develop`. Migración **V62**.

## Lo que hay hoy (revisado el 2026-11-30)
- `pedido_interno` (V28, V60): `producto_id`, `descripcion`, `cantidad` en el mismo pedido (uno de producto o descripción
  obligatorio por CHECK), `solicitud_compra_id` (038). Campos de creación `updatable=false`.
- `PedidoInternoRequest {productoId, descripcion, cantidad, sedeId, nota}`; respuesta con `producto`, `descripcion`,
  `cantidad`, `unidad`. Avisos y auditoría usan `PedidoInternoService.que(p)` para describir el pedido.
- 038: `PedidoSolicitudService.crearSolicitud` recibe el `SolicitudRequest` del formulario; el formulario se prellena con
  el pedido (estado de navegación o recorriendo el listado).
- Buscador: `core/ui/buscador-producto.ts` (clase con señales, `<datalist>`), búsqueda desde 2 caracteres contra
  `InventarioService.productos({texto})`; el backend busca con `LIKE %texto%` en código y nombre
  (`ProductoRepository` línea ~75), sin orden por "empieza por". Usos con `list=`: `pedidos.html`, `movimientos.html`
  (formulario y kardex).

## Backend
1. **V62:** tabla `pedido_interno_linea` (id, `pedido_interno_id` FK, `producto_id` NULL FK, `descripcion` VARCHAR(300)
   NULL, `cantidad` DECIMAL(18,4) NULL, `orden` INT; CHECK producto o descripción; único (pedido, producto) cuando hay
   producto). Copiar cada pedido existente a su primera línea. Quitar el CHECK viejo y dejar `producto_id`, `descripcion`
   y `cantidad` del pedido como NULL (no se borran en esta migración, para no romper una vuelta atrás; quedan sin uso).
   La línea hereda la empresa del pedido (tabla hija, como las demás).
2. **Entidad:** `PedidoInternoLinea` (`@OneToMany` desde `PedidoInterno`, orden por `orden`).
3. **Request:** `PedidoInternoRequest {lineas: [{productoId, descripcion, cantidad}] (1 a 20), sedeId, nota}`; validar
   producto o descripción por línea, productos de la empresa y sin repetir.
4. **Respuesta:** `lineas: [{productoId, producto (código - nombre), descripcion, cantidad, unidad}]`; `que(p)` resume las
   líneas ("BRK-20 Breaker 20 A × 50 y 2 más").
5. Avisos, auditoría y listado con las líneas. `PedidoSolicitudService` no cambia (recibe el `SolicitudRequest` armado en
   el formulario).
6. **Búsqueda de productos:** ordenar primero los que empiezan por el texto (código o nombre) y luego los que lo contienen
   (`ORDER BY CASE ...`), sin cambiar el endpoint.

## Frontend
- **Componente `sc-buscador-producto`** (`core/ui/`): input + lista desplegable propia (combobox accesible), se abre al
  enfocar, busca desde 1 carácter con espera de 250 ms, teclado (flechas, Enter, Escape), muestra código, nombre y
  unidad; emite el producto elegido; se puede limpiar. Reemplaza el `<datalist>`; la clase `BuscadorProducto` se reusa o
  se absorbe en el componente.
- **Pedidos internos:** formulario con líneas ("Agregar producto", quitar, máximo 20, sin repetidos), cada línea con el
  buscador o la descripción y la cantidad; tabla con el resumen de líneas ("+N más").
- **Solicitud desde pedido (038):** prellenar todas las líneas con producto y su cantidad; mostrar las de descripción
  como referencia.
- **Movimientos:** formulario y kardex con el componente.
- Tipos regenerados.

## Pruebas
- Backend: crear con varias líneas; línea sin producto ni descripción → 400; producto repetido → 400; más de 20 → 400;
  producto de otra empresa → 404; migración: un pedido viejo queda con una línea (prueba en `AislamientoEmpresasTest` o
  de migración con MySQL real); `que(p)` resume; búsqueda ordena "empieza por" primero.
- `AislamientoEmpresasTest`: líneas de un pedido de A no se ven desde B; no se crea un pedido de A con producto de B.
- Frontend: componente buscador (abre al enfocar, sugiere, teclado, elige, limpia); formulario de pedido con varias
  líneas; tabla con "+N más"; solicitud prellenada con varias líneas; Movimientos usa el componente.

Verificación final: `./mvnw verify`, `npm test`, tipos regenerados, e2e del CI y revisión en Docker.
