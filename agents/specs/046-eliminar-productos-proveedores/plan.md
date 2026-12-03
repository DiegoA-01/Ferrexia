# Plan 046

Rama `feature/eliminar-sin-perder-historial`, sacada de `develop` (`86a1e1f`). Migración: **V68** (se reservó V66, pero la tomó la 051 en paralelo; pasó a V68 al mezclar `develop`).
Decisión D28 tomada el 2026-12-02: borrado lógico.

## Lo que hay hoy (revisado el 2026-12-02)
- Productos: `PATCH /api/productos/{id}/desactivar|activar` (`ProductoService.cambiarEstado`, desactiva también las
  variantes del agrupador). Inactivo = no se vende ni se pide; sale en el panel "Inactivos". Todas las consultas "para
  elegir algo nuevo" (buscador compartido, POS `PrecioProductoRepository`, alertas, reorden, reporte de inventario y
  tablero) ya filtran `activo = true`, y las validaciones al elegir (`@ProductoActivo`, `SolicitudService`,
  `MovimientoInventarioService`, `VentaService`, `PedidoVentaService`, `DespachoService`, `ContratoService`...) exigen
  producto activo. El historial lee el producto por su FK.
- Únicos: `uq_producto_empresa_codigo (empresa_id, codigo)` (V17) y `uq_producto_codigo_barras (empresa_id,
  codigo_barras)` (V29). Stock en `stock_producto_bodega` (`StockProductoBodegaRepository.totalDeProducto`).
- Proveedores: estados PENDIENTE, HABILITADO, RECHAZADO, SUSPENDIDO; `suspender` desactiva sus usuarios del portal. Se
  elige proveedor con `ProveedorRepository.buscar`, `findHabilitadosPorCategoria` (RFQ), `findByEstadoOrderBy...`
  (solicitud) y se valida `HABILITADO` en `OrdenDirectaService`, `RfqService`, `SolicitudService`, `ContratoService` y
  el login del portal (`AuthService.exigirPuedeEntrar`).

## Diseño (según D28)

### Migración V68
- `producto`: `eliminado_en DATETIME NULL`, `eliminado_por BIGINT NULL` (FK a `usuario`).
- `producto.codigo_vigente` columna generada `STORED` = `IF(eliminado_en IS NULL, codigo, NULL)`; se cambia
  `uq_producto_empresa_codigo` por `UNIQUE (empresa_id, codigo_vigente)` (en MySQL los NULL no chocan): el código de un
  producto eliminado queda libre. Igual para el código de barras (`codigo_barras_vigente`, reemplaza
  `uq_producto_codigo_barras`).
- `proveedor`: `eliminado_en`, `eliminado_por` (FK a `usuario`). El NIT ya admite NULL; se aplica lo mismo:
  `nit_vigente` generada y `UNIQUE (empresa_id, nit_vigente)` en lugar de `uq_proveedor_empresa_nit`.
- Sin permisos nuevos: eliminar y restaurar usan `PRODUCTO_GESTIONAR` y `PROVEEDOR_GESTIONAR` (el Dueño los tiene por
  D25).

### Producto
1. **Eliminar** `DELETE /api/productos/{id}` (`PRODUCTO_GESTIONAR`): marca `eliminado_en`, `eliminado_por` y
   `activo = false`. Así todas las consultas que ya filtran `activo = true` lo excluyen sin tocarlas.
2. **Reglas (409, nada se elimina si una falla):**
   - `PRODUCTO_CON_STOCK`: stock total mayor que cero ("ajusta el inventario primero").
   - `PRODUCTO_CON_DOCUMENTOS_ABIERTOS`, con la lista de consecutivos en el mensaje (máximo 5 y "y N más"):
     solicitudes en BORRADOR, PENDIENTE_APROBACION, DEVUELTA, APROBADA o EN_RFQ; RFQ en BORRADOR o ABIERTA; órdenes en
     EMITIDA, ACEPTADA_PROVEEDOR, EN_PREPARACION, DESPACHADA o RECIBIDA_PARCIAL; pedidos de venta PENDIENTE_COBRO;
     pedidos internos PENDIENTE o EN_GESTION; despachos BORRADOR; traslados EN_TRANSITO; contratos ACTIVO con precio
     para el producto.
   - `PRODUCTO_DEL_SISTEMA`: el producto de envío de domicilios (`DomicilioService.CODIGO_ENVIO`).
   - `PRODUCTO_YA_ELIMINADO` si ya lo estaba.
   - Un agrupador se elimina con todas sus variantes; las reglas se revisan sobre todas. Una variante sola se puede
     eliminar.
   - La revisión de documentos abiertos va en un servicio nuevo `DocumentosAbiertosService` (JdbcTemplate con
     `empresa_id` a mano, una consulta por tipo de documento), que también usa el proveedor.
3. **Quitar de listas lo eliminado:** `ProductoRepository.buscar` excluye `eliminado_en IS NOT NULL` por defecto
   (también del panel "Inactivos") y acepta `eliminados=true` para listar solo los eliminados. `activar` responde 409
   `PRODUCTO_ELIMINADO` (se usa restaurar). Unicidad: `existsByCodigoIgnoreCase`, `existsByCodigoIgnoreCaseAndIdNot`,
   `existsByCodigoBarras` y `codigoBarrasEnUso` cuentan solo los no eliminados. La carga por Excel
   (`ProductoCargaService`, `PrecioCargaService`) y los traslados entre empresas buscan por código solo entre los no
   eliminados (un código de un eliminado crea un producto nuevo). Huecos que se cierran: `PedidoInternoService:103` y
   `CatalogoService:103/125` rechazan un producto eliminado.
4. **Restaurar** `POST /api/productos/{id}/restaurar` (`PRODUCTO_GESTIONAR`): limpia la marca y vuelve activo; un
   agrupador restaura sus variantes eliminadas junto con él. 409 `CODIGO_EN_USO` si otro producto vigente ya tomó su
   código o código de barras.
5. `ProductoResponse` suma `eliminadoEn` y `eliminadoPor` (nombre).

### Proveedor
1. **Eliminar** `DELETE /api/proveedores/{id}` (`PROVEEDOR_GESTIONAR`): marca `eliminado_en`, `eliminado_por` y
   desactiva sus usuarios del portal (igual que `suspender`). No cambia el estado.
2. **Reglas (409 `PROVEEDOR_CON_DOCUMENTOS_ABIERTOS`, con consecutivos):** órdenes por recibir (mismos estados de
   arriba), RFQ en BORRADOR o ABIERTA donde está invitado, solicitudes en curso que lo eligieron, contratos ACTIVO y
   facturas por pagar (factura no ANULADA de una orden sin pago final registrado). `PROVEEDOR_YA_ELIMINADO`.
3. **Quitar de listas y bloquear uso nuevo:** `ProveedorRepository.buscar`, `findHabilitadosPorCategoria` y
   `findByEstadoOrderByRazonSocialAsc` excluyen los eliminados (`buscar` acepta `eliminados=true`). Método
   `Proveedor.puedeOperar()` (= HABILITADO y no eliminado) en lugar del `== HABILITADO` de `OrdenDirectaService`,
   `RfqService`, `SolicitudService`, `ContratoService` y `AuthService.exigirPuedeEntrar`. `existsByNitIgnoreCase`
   cuenta solo los no eliminados. El catálogo de proveedores (`CatalogoItemRepository.buscar/confirmados/ofertasDe`)
   excluye los eliminados.
4. **Restaurar** `POST /api/proveedores/{id}/restaurar` (`PROVEEDOR_GESTIONAR`): limpia la marca; si está HABILITADO
   reactiva sus usuarios del portal (como `habilitar`). 409 `NIT_EN_USO` si otro proveedor vigente tomó su NIT.
5. `ProveedorResponse` suma `eliminadoEn` y `eliminadoPor`.

### Auditoría
`PRODUCTO_ELIMINAR`, `PRODUCTO_RESTAURAR`, `PROVEEDOR_ELIMINAR`, `PROVEEDOR_RESTAURAR`, con código y nombre (y las
variantes afectadas).

### Pantallas
- **Inventario › Productos:** botón "Eliminar" en la fila (con `PRODUCTO_GESTIONAR`), confirmación en la ventana de
  vidrio: "¿Seguro deseas eliminar este producto?" con código y nombre (y "también se eliminan sus N variantes" si es
  agrupador); el 409 se muestra dentro de la ventana. Botón "Eliminados" junto a "Inactivos" que abre su panel con
  "Restaurar" por fila.
- **Proveedores:** botón "Eliminar" con la misma confirmación; pastilla "Eliminados" en el filtro con "Restaurar".
- El buscador compartido, el POS y los formularios no cambian (ya piden solo activos).

## Pruebas
- Backend unitario: eliminar con stock (409), con cada tipo de documento abierto (409 con consecutivo), producto de
  envío (409), agrupador con variantes (todo o nada), activar un eliminado (409), restaurar (y código tomado: 409),
  código liberado (se crea otro con el mismo código), carga por Excel con el código de un eliminado crea uno nuevo;
  proveedor con orden por recibir, RFQ abierta, factura por pagar (409), eliminado no se invita ni se usa en orden ni
  entra al portal, restaurar reactiva usuarios.
- Integración (`AislamientoEmpresasTest`, MySQL real): A no elimina ni restaura producto ni proveedor de B (404);
  después de eliminar, la venta anterior sigue mostrando el nombre del producto; la V68 deja crear un producto con el
  código de uno eliminado.
- Frontend: botón por permiso, confirmación, 409 en la ventana, panel de eliminados y restaurar.
- La foto `acceso-antes-022.tsv` no cambia (endpoints nuevos, sin permisos nuevos).
