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

Diseño de las dos cosas: sección "Segunda parte" a continuación.

---

# Segunda parte: comprar y recibir por presentación (diseño del 2026-12-04)

Rama `feature/presentaciones-compra`, sacada de `develop` (8a9d0d8). Migración **V73** (reservada en el README).
Decisiones abiertas que este plan asume en su opción recomendada: **D45, D46 y D47** (ver README). Si la persona elige
otra cosa, se corrige primero este plan. No se programa hasta que la persona apruebe el plan.

## Idea central (D45)
**Las cantidades de compra siguen guardándose en la unidad del producto; la presentación es una foto que acompaña la
línea.** Hoy `solicitud_compra_linea.cantidad`, `rfq_linea.cantidad`, `orden_compra_linea.cantidad`/`precio_unitario` y
toda la recepción ya van (o se convierten) a la unidad del producto, y de ahí leen presupuesto, duplicadas, contratos
(tope), reorden (`ReordenRepository`, SQL nativo), informe de compras, indicadores de la 057, costo promedio, cruce de
tres vías y factura. Guardar la cantidad en cajas obligaría a tocar todos esos lectores; guardarla en unidades no toca
ninguno. La foto (`presentacion_id`, `presentacion_nombre`, `presentacion_unidades`) solo sirve para mostrar "2 Caja de
100" y para convertir lo que el bodeguero cuenta en cajas.

La cotización **no cambia**: `cotizacion_linea` ya tiene `unidad_ofertada` (texto del proveedor), `factor_conversion`
(unidades de la RFQ por unidad ofertada) y `precio_unitario_normalizado` calculado en Java. Como la línea de RFQ con
presentación va en la unidad del producto, una oferta "caja x100, factor 100, 2 cajas a $10.000" ya da en la orden
cantidad 200, subtotal 20.000 y precio unitario 100,0000 con el código actual (`OrdenCompraService.emitir`). La IA sigue
copiando cantidad, unidad, factor y precio; Java calcula.

## Reglas
1. **Conversión, una sola clase** `inventario/service/ConversionPresentacion.java` (final, métodos estáticos, Javadoc):
   - `aUnidades(BigDecimal presentaciones, BigDecimal unidades)`: `presentaciones × unidades`, escala 4 `HALF_UP`.
   - `enPresentaciones(BigDecimal cantidadUnidades, BigDecimal unidades)`: división a escala 4 `HALF_UP`; `null` si
     `unidades` es `null` (línea sin presentación). Solo para mostrar.
   - `precioPresentacion(BigDecimal precioUnitario, BigDecimal unidades)`: `precioUnitario × unidades`, escala 2
     `HALF_UP`; `null` si `unidades` es `null`. Solo para mostrar: **nunca** se usa para recalcular el subtotal.
   - `exigirEntera(BigDecimal presentaciones)`: `NegocioException("CANTIDAD_PRESENTACION_ENTERA", ...)` (409) si
     `stripTrailingZeros().scale() > 0`.
   La venta (`VentaService`, línea ~727) puede pasar a usar `aUnidades`; es opcional y no cambia el resultado.
2. **Elegir la presentación (solicitud).** `LineaSolicitudRequest` suma `Long presentacionId` opcional (`@Positive`).
   Con `presentacionId`:
   - Se busca con `ProductoPresentacionRepository.findById` (filtra por empresa con `@TenantId`) y debe ser del
     `productoId` de la línea; si no existe o es de otro producto: `NoEncontradoException("Presentación", id)`, 404 (A
     no distingue si el id existe en B).
   - Si está inactiva: `NegocioException("PRESENTACION_INACTIVA", ...)`, 409.
   - `unidadMedidaId` debe ser la unidad del producto; si no: `NegocioException("PRESENTACION_UNIDAD", "Con una
     presentación la unidad es la del producto")`, 409.
   - `cantidad` es el número de presentaciones y debe ser entera (`exigirEntera`).
   - Se guarda `cantidad = aUnidades(cantidad, presentacion.cantidad)`, `unidad_medida_id` = unidad del producto y la
     foto (`presentacion_id`, `presentacion_nombre`, `presentacion_unidades`).
   Sin `presentacionId` todo sigue igual que hoy (la foto queda en `null`). Para no romper a quien ya construye el
   record (`ReordenService`, `ReabastecimientoService`, pruebas), el record conserva un constructor de 3 argumentos que
   pasa `null` (con Javadoc).
3. **Arrastre de la foto; nunca se vuelve a leer la presentación:**
   - Solicitud → RFQ (`RfqService`, línea ~145): copia los tres campos.
   - RFQ → orden (`OrdenCompraService.emitir`, línea ~163): copia la foto de `cl.getRfqLinea()`.
   - Solicitud → orden directa (`OrdenDirectaService.emitir`, línea ~160): `CalculoContrato.Linea` suma el componente
     `SolicitudCompraLinea origen` (lo llena `ContratoService.calcular`, que hoy recorre las líneas de la solicitud una
     a una) y la orden copia su foto.
   - Nueva versión (`OrdenCompraService.nuevaVersion`, línea ~237): copia la foto de la línea anterior.
   Ninguno de estos pasos valida que la presentación siga activa: la foto manda (D47).
4. **Montos de la orden: sin cambios.** Cantidad, precio unitario, impuesto y subtotal se calculan como hoy. La respuesta
   suma, calculados en el servidor con `ConversionPresentacion`: `presentacionNombre`, `presentacionUnidades`,
   `cantidadPresentaciones` (puede no ser entera: "2,5 Caja de 100") y `precioPresentacion`.
5. **Recepción (D46).** `LineaRecepcionRequest` suma `Boolean enPresentaciones` opcional (`null` = `false`) y un
   constructor con la firma vieja que pasa `null`. En `RecepcionService.registrar` (línea ~165), antes de
   `CalculadoraRecepcion.repartir`:
   - Si `enPresentaciones` y la línea de la orden no tiene foto: `NegocioException("LINEA_SIN_PRESENTACION", ...)`, 409.
   - Si `enPresentaciones`: `recibida = aUnidades(lr.cantidadRecibida(), ol.presentacionUnidades)` y lo mismo con la
     rechazada. Aquí **no** se exige entera (2,5 cajas de una orden de 250 UND vale).
   - De ahí en adelante todo es el código actual en unidades: reparto, excedente (`EN_REVISION`), faltante, movimiento
     por `MovimientoInventarioService.registrarEntradaCompra`, costo promedio, costo de referencia, estado de la orden,
     evaluación del proveedor, cruce de tres vías y factura. No se guarda en qué se contó; el detalle de la auditoría
     de la recepción suma "en cajas" para esas líneas.
   - `LineaRecepcionResponse` suma `presentacionNombre` y `aceptadaPresentaciones` (`enPresentaciones` de la aceptada;
     `null` sin foto).
6. **Cambios en la presentación (D47):** `PresentacionService.actualizar` y `cambiarEstado` no cambian. Los documentos
   de compra usan la foto; la venta ya guarda `cantidad_unidad_producto`. No hay borrado de presentaciones.
7. **Código de barras (pendiente de la primera parte).** Método nuevo en `ProductoPresentacionRepository`:
   ```java
   @Query("select count(x) > 0 from ProductoPresentacion x, Producto p where p.id = x.productoId "
        + "and x.codigoBarras = :codigoBarras and p.eliminadoEn is null")
   boolean codigoBarrasEnUsoPorPresentacion(@Param("codigoBarras") String codigoBarras);
   ```
   (JPQL: Hibernate filtra las dos entidades por empresa con `@TenantId`; no es SQL nativo). Cuenta presentaciones
   activas e inactivas de productos vigentes, también las del mismo producto. Se usa en:
   - `PreciosService` (datos de venta del producto, línea ~342): `CODIGO_BARRAS_DUPLICADO`, "Una presentación ya usa el
     código de barras …".
   - `VarianteService` (validación de las filas, línea ~362): mismo código de error.
   - `ProductoService.restaurar` (línea ~494): `CODIGO_EN_USO` si el código del producto lo usa una presentación, y
     también si alguna presentación del producto que se restaura tiene un código que ya usa un producto vigente
     (`productoRepository.existsByCodigoBarras`).
   `PresentacionService.aplicar` ya revisa el sentido contrario; no cambia.
8. **Permisos:** no hay endpoints nuevos (solo campos nuevos en solicitud, RFQ, orden y recepción), así que no hay
   `@RequierePermiso` nuevo; cada endpoint conserva el suyo. La solicitud lista las presentaciones con el endpoint que
   ya existe (`GET /api/productos/{id}/presentaciones`, cualquier usuario interno).
9. **Empresa:** las tres tablas tocadas son hijas (heredan la empresa del padre, sin `empresa_id`). La presentación
   siempre se busca por repositorio JPA con `@TenantId`; no hay SQL nativo nuevo.

## V73 `V73__presentacion_en_compras.sql`
```sql
-- Spec 045, segunda parte (D45): comprar y recibir por presentación. La cantidad sigue en la unidad del producto;
-- la línea guarda una foto de la presentación (nombre y unidades que traía) para mostrar "2 Caja de 100" y convertir
-- lo que se cuenta en cajas al recibir. Cambiar la presentación después no cambia los documentos (D47).
ALTER TABLE solicitud_compra_linea
    ADD COLUMN presentacion_id       BIGINT        NULL,
    ADD COLUMN presentacion_nombre   VARCHAR(60)   NULL,
    ADD COLUMN presentacion_unidades DECIMAL(18,4) NULL,
    ADD CONSTRAINT fk_scl_presentacion FOREIGN KEY (presentacion_id) REFERENCES producto_presentacion(id),
    ADD CONSTRAINT chk_scl_presentacion CHECK ((presentacion_nombre IS NULL) = (presentacion_unidades IS NULL)
        AND (presentacion_unidades IS NULL OR presentacion_unidades > 0));
-- igual en rfq_linea (fk_rfql_presentacion, chk_rfql_presentacion)
-- e igual en orden_compra_linea (fk_ocl_presentacion, chk_ocl_presentacion)
```
El CHECK no usa `presentacion_id` (así no choca con la FK en MySQL); que el id venga con su foto lo garantiza Java.
`recepcion_linea` y `cotizacion_linea` no cambian.

## Archivos a tocar
**Backend**
- `db/migration/V73__presentacion_en_compras.sql` (nuevo).
- `inventario/service/ConversionPresentacion.java` (nuevo).
- `inventario/repository/ProductoPresentacionRepository.java`: `codigoBarrasEnUsoPorPresentacion`.
- Entidades `SolicitudCompraLinea`, `RfqLinea`, `OrdenCompraLinea`: `presentacionId`, `presentacionNombre`,
  `presentacionUnidades` con Javadoc; en `RfqLinea` y `OrdenCompraLinea` con `updatable = false` (como sus otras
  columnas).
- `compra/solicitud`: `LineaSolicitudRequest` (+`presentacionId`, constructor viejo), `LineaSolicitudResponse`
  (+`presentacionId`, `presentacionNombre`, `presentacionUnidades`, `cantidadPresentaciones`), `SolicitudService`
  (armado de líneas, línea ~431; inyecta `ProductoPresentacionRepository`).
- `compra/rfq`: `RfqService` (copia de la foto), `RfqLineaResponse` (+`presentacionNombre`, `presentacionUnidades`,
  `cantidadPresentaciones`). Así lo ven el comprador, el enlace del proveedor (`RfqPortalResponse`) y la extracción.
- `compra/orden`: `OrdenCompraService` (emitir, nueva versión, respuesta), `OrdenDirectaService`, `OrdenResponse.Linea`
  (+`presentacionNombre`, `presentacionUnidades`, `cantidadPresentaciones`, `precioPresentacion`).
- `contrato/dto/CalculoContrato.java` (+`origen`) y `contrato/service/ContratoService.calcular`.
- `recepcion`: `LineaRecepcionRequest` (+`enPresentaciones`, constructor viejo), `LineaRecepcionResponse`,
  `RecepcionService.registrar`.
- `exportacion/generador/OrdenPdfGenerador.java`: cantidad "2 Caja de 100 (200 UND)" y precio "$ 10.000,00 la caja
  ($ 100,00 c/u)" con los valores de `OrdenResponse.Linea` (no calcula).
- Código de barras: `PreciosService`, `VarianteService`, `ProductoService`.

**Frontend** (después de `npm run api:tipos`)
- `features/solicitudes/solicitud-form.*`: en cada línea el selector "unidad / presentaciones" (las activas del producto
  con `InventarioService`, como en `features/inventario/presentaciones-producto.ts`). Con presentación manda
  `presentacionId` y la unidad del producto, la cantidad con paso 1 y la etiqueta "Cantidad (Caja de 100)". No calcula
  equivalencias en el navegador; después de guardar muestra "2 Caja de 100 (200 UND)" con lo que devuelve el servidor.
  Editar una solicitud devuelta precarga `presentacionId` y `cantidadPresentaciones`.
- `features/solicitudes/aprobaciones.*` y el detalle de la solicitud: la misma etiqueta.
- `features/cotizaciones/rfq-nueva.*`, `analisis.*`, `extraccion.*`: la línea muestra la presentación.
- `features/cotizar-enlace/cotizar-enlace.*`: "Pedimos 2 Caja de 100 (200 UND)"; prellena unidad ofertada = nombre,
  factor = unidades y cantidad = `cantidadPresentaciones` (copia valores del servidor; el proveedor puede cambiarlos).
- `features/ordenes/orden-detalle.*`, `orden-directa.*`: cantidad y precio por presentación que manda el servidor.
- `features/recepcion/recepcion.*`: en líneas con presentación, conmutador "Cajas / Unidades" (por defecto cajas) que
  manda `enPresentaciones`; lo pedido y lo pendiente se muestran con los valores del servidor.

## Casos borde
- Solicitud con dos líneas del mismo producto, una en cajas y otra en unidades: se permite (hoy se puede repetir
  producto); presupuesto y duplicadas suman unidades.
- 1,5 cajas en la solicitud: 409 `CANTIDAD_PRESENTACION_ENTERA`; en la recepción sí se aceptan decimales.
- Presentación de otra empresa o de otro producto: 404; inactiva: 409 (también al editar una solicitud devuelta).
- El proveedor cotiza 250 UND para una RFQ de 2 cajas de 100: orden de 250 UND, "2,5 Caja de 100".
- La presentación pasa de 100 a 120 después de emitir la orden: recibir 2 cajas sigue subiendo 200.
- `enPresentaciones = true` en una línea sin foto: 409 `LINEA_SIN_PRESENTACION`; sin el campo, igual que hoy.
- Rechazar 1 de 2 cajas contando en cajas: recibida 200, rechazada 100, aceptada 100, movimiento de 100.
- Recibir 3 cajas de una orden de 2: aceptada 200, excedente 100 `EN_REVISION` (como hoy, en unidades).
- Precio de la caja en la orden: `precio_unitario` (4 decimales) × unidades puede diferir en centavos del precio impreso
  de la caja; es solo para mostrar y el subtotal no se recalcula.
- Pedido interno → solicitud (038), reorden y reabastecimiento → solicitud: siguen sin presentación.
- Código de barras: la presentación de un producto **eliminado** no bloquea; al restaurarlo se revisa el choque.

## Pruebas (segunda parte)
**Unitarias (Mockito, sin Spring)**
- `ConversionPresentacionTest` (nuevo): 2 × 100 = 200,0000; 250 ÷ 100 = 2,5000; 1 ÷ 3 a 4 decimales; 100,0000 × 100 =
  10.000,00 y 3.333,3333 × 3 = 10.000,00; `null` sin unidades; `exigirEntera` con 2, 2,0000 (pasan) y 1,5 (409).
- `SolicitudServiceTest`: 2 cajas de 100 → cantidad 200 en la unidad del producto con foto y monto estimado = 200 ×
  costo; presentación de otro producto → 404; inactiva → 409; unidad distinta a la del producto → 409; 1,5 → 409; sin
  presentación sigue igual.
- `RfqServiceTest`: la RFQ copia la foto de la solicitud, aunque la presentación ya esté inactiva.
- `OrdenServiceTest`: emitir desde una oferta "caja, factor 100, 2 a 10.000" → cantidad 200, precio unitario 100,0000,
  subtotal 20.000,00 (igual que sin presentación), foto copiada y respuesta con `cantidadPresentaciones` 2 y
  `precioPresentacion` 10.000,00; oferta por unidad de 250 → 2,5; la nueva versión copia la foto.
- `OrdenDirectaServiceTest` y `ContratoServiceTest`: la orden por contrato copia la foto de la línea de la solicitud.
- `RecepcionServiceTest`: 2 cajas → `registrarEntradaCompra(…, 200, …)`; 2 recibidas y 1 rechazada en cajas → aceptada
  100; usa la foto (presentación cambiada a 120 → sigue 200); `LINEA_SIN_PRESENTACION`; sin `enPresentaciones` el
  resultado es idéntico al de hoy; 3 cajas de 2 → excedente 100.
- `FacturaServiceTest`: la factura de una orden por cajas cuadra con aceptada (unidades) × precio unitario.
- Prueba de `PreciosService` (p. ej. `PreciosProductoEliminadoTest`), `VarianteServiceTest` y la de `ProductoService`
  (restaurar): `CODIGO_BARRAS_DUPLICADO` / `CODIGO_EN_USO` contra una presentación; la de un producto eliminado no
  bloquea.

**Fuga entre empresas (`AislamientoEmpresasTest`, MySQL real)**
- A crea una solicitud con el id de una presentación de B → 404; con la suya → se guarda 200 con la foto (consulta JDBC
  a `solicitud_compra_linea` de la solicitud de A).
- Recepción en cajas de una orden de A (orden y línea con foto insertadas por JDBC, o el ayudante de recepción que ya
  use la prueba): la suma de `movimiento_inventario` con `empresa_id = A` para el producto es 200; B intenta registrar
  la recepción sobre la orden de A → 404.
- Código de barras: B puede poner en un producto el código de una presentación de A; A no puede (409).
- Limpieza: antes del `DELETE FROM producto_presentacion` (línea ~4108) poner en `NULL` `presentacion_id` de
  `solicitud_compra_linea`, `rfq_linea` y `orden_compra_linea`.

**Frontend (`npm test`)**
- `solicitud-form.spec.ts`: el selector manda `presentacionId` con la unidad del producto; al editar precarga la
  presentación y las cajas.
- `recepcion` (spec nuevo o el existente): el conmutador manda `enPresentaciones: true` y arranca en cajas solo si la
  línea tiene presentación.
- `orden-detalle` y `cotizar-enlace.spec.ts`: muestran y prellenan con los valores del servidor (sin multiplicar en el
  navegador).

**Docker (T8):** crear "Caja de 100" a un producto, solicitud de 2 cajas, aprobarla, RFQ, cotizar por caja desde el
enlace, adjudicar, ver la orden y su PDF, recibir 2 cajas (stock +200), rechazar 1 caja en otra orden, registrar la
factura (cuadra), cambiar la caja a 120 y ver que la orden no cambia; intentar poner a otro producto el código de la
caja (rechazado).
