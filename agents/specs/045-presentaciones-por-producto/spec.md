# 045 - Presentaciones por producto (cajas) y precio por unidad

**Estado:** En construcción (2026-12-02): hecha la parte de producto y venta; la segunda parte (comprar y recibir por
presentación) aprobada el 2026-12-04 con D45 a D47 tomadas (las recomendadas), en construcción · **Ramas:** `feature/presentaciones` (primera parte),
`feature/presentaciones-compra` (segunda parte) · **Depende de:** 001, 029, 042 (no hizo falta: las presentaciones no
dependen de las unidades comunes) · **Responsable:** por asignar · **Puntos de la reunión 3:** 8, 9
· **Migraciones:** V67 (primera parte; la V66 es de la spec 051), V73 (segunda parte) · **Decisiones:** D27 (tomada),
D45, D46 y D47 (tomadas el 2026-12-04, segunda parte)

## Objetivo
Que cada producto diga cuántas unidades trae su caja (o bolsa, paquete, rollo) y que el sistema calcule solo el valor por
unidad.

## Problema de hoy
Las unidades son comunes a todas las empresas y fijas: "Caja x 24" siempre son 24. Una caja de tornillos de 50 o un
paquete de 10 no se pueden representar sin crear unidades nuevas para todos.

## Comportamiento
1. **Presentaciones del producto (punto 8):** en el producto, sección "Presentaciones": nombre (Caja, Bolsa, Paquete,
   Rollo…), cuántas unidades del producto trae y código de barras propio opcional. Ejemplo: Tornillo 1" → Caja de 50.
2. **Valor por unidad (punto 9):** al fijar el precio o el costo de una presentación, el sistema muestra el valor por
   unidad (precio de la caja ÷ unidades que trae) y, al revés, sugiere el precio de la caja desde el de la unidad.
3. **Uso:** comprar y recibir por presentación (la orden convierte a unidades del producto); vender por presentación en
   el punto de venta (la línea elige "Caja de 50" y descuenta 50 unidades); el stock siempre en la unidad del producto.
4. Las unidades comunes (UND, KG, M…) siguen como están.

### Segunda parte: comprar y recibir por presentación
5. **Solicitud (D45):** cada línea de la solicitud de compra elige la unidad (como hoy) o una presentación activa del
   producto ("2 Caja de 100"). Con presentación la cantidad va en presentaciones y es un número entero. El sistema guarda
   la cantidad en unidades del producto (200 UND) y además la presentación con una **foto** de su nombre y de cuántas
   unidades traía ese día. Presupuesto, duplicadas, contratos, reorden e indicadores siguen trabajando en unidades.
6. **RFQ y cotización:** la RFQ hereda la presentación de la solicitud y el proveedor ve "Pedimos 2 Caja de 100
   (200 UND)". El proveedor cotiza como quiera: por caja (cantidad 2, factor 100, precio de la caja) o por unidad
   (cantidad 200, factor 1). El formulario del enlace viene prellenado con la presentación. La IA solo copia lo que dice
   el documento (cantidad, presentación, factor, precio); Java calcula montos y el precio por unidad, como hoy.
7. **Orden de compra:** la línea hereda la presentación (de la RFQ, o de la solicitud en una orden por contrato) y la
   muestra así: "2 Caja de 100 (200 UND) · $ 10.000,00 la caja · $ 100,00 la unidad". La cantidad, el precio unitario y
   el subtotal de la orden siguen en unidades del producto y los calcula Java como hoy; el precio de la caja y la
   cantidad en cajas los calcula el servidor solo para mostrar. Si el proveedor ofreció una cantidad que no cierra en
   cajas (250 UND con cajas de 100) se muestra "2,5 Caja de 100 (250 UND)". La nueva versión copia la foto; sus cambios
   de cantidad siguen en unidades.
8. **Recepción (D46):** en una línea con presentación el bodeguero elige si cuenta en cajas o en unidades (por defecto
   cajas). El servidor convierte con la foto de la orden (cajas × unidades de la foto) y lo guardado en la recepción, el
   rechazo, el excedente, el faltante, el movimiento de inventario, el costo y el cruce de tres vías van siempre en
   unidades del producto. El stock sube solo por `movimiento_inventario`, como hoy.
9. **Cambios en la presentación (D47):** cambiar el nombre o la cantidad de una presentación, o desactivarla, no cambia
   las solicitudes, RFQ ni órdenes ya hechas (usan la foto). Una presentación inactiva no se puede elegir en documentos
   nuevos ni al editar una solicitud.
10. **Código de barras único:** al crear una variante, fijar el código de barras de un producto en sus datos de venta o
    restaurar un producto eliminado, el sistema rechaza un código que ya use una presentación (de cualquier producto
    vigente de la empresa); hoy solo se revisa al revés.

## Criterios de aceptación
- [x] Un producto tiene una o varias presentaciones con su cantidad propia.
- [x] El precio de una caja muestra el valor por unidad calculado por el servidor.
- [ ] Vender o recibir una caja mueve el stock en unidades del producto (vender: hecho y probado en MySQL real; recibir: pendiente).
- [ ] Una solicitud pide "2 Caja de 100" y queda guardada como 200 unidades con la foto de la presentación; con cajas
      no enteras, una presentación inactiva o de otro producto se rechaza.
- [ ] La RFQ, el enlace del proveedor y la orden (pantalla y PDF) muestran la presentación, la cantidad en cajas y el
      precio de la caja calculado por el servidor; los montos de la orden no cambian respecto a hoy.
- [ ] Recibir 2 cajas de 100 sube 200 unidades por `movimiento_inventario`; rechazar 1 caja deja 100 aceptadas; la
      factura se cruza en unidades como hoy.
- [ ] Cambiar o desactivar la presentación después de emitir la orden no cambia lo que se recibe.
- [ ] Otra empresa no puede usar la presentación en una solicitud (404) y su código de barras no choca con el de otra
      empresa.
- [ ] Un producto no puede tomar el código de barras de una presentación de la misma empresa.

## Fuera de alcance
- Presentaciones dentro de presentaciones (caja de 10 paquetes de 50).
- Leer el código de barras de la caja en la recepción para sumar cajas.
- Cambiar la cantidad de la nueva versión de una orden en cajas (sigue en unidades y muestra el equivalente).
- Sugerencias de reorden y pedidos internos en cajas (siguen en unidades).
- Pasar la presentación de la RFQ como contexto a la IA o deducir el factor por el nombre de la presentación.
- Pendientes revisados, no bloqueantes (2026-12-04):
  - La oferta de la orden directa y del contrato, y las pantallas de análisis y de extracción de cotizaciones, no
    muestran la presentación. Es solo visual: montos y cantidades quedan bien.
  - En la recepción lo pendiente se ve en unidades aunque la casilla vaya en cajas (mejora de pantalla futura). Si el
    bodeguero se equivoca, el exceso queda como excedente `EN_REVISION` y no sube stock.
  - La carga masiva por Excel no revisa el código de barras contra las presentaciones. Hoy no deja hueco, porque el
    código de barras solo se escribe por `PreciosService`, `VarianteService` y `PresentacionService`.
