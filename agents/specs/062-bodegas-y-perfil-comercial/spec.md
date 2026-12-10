# 062 - Bodegas con sus productos y perfil comercial de la empresa

**Estado:** **Aprobada (2026-12-10)** · **Rama:** `spec/plataforma-empresas-pagos-bodegas` (la construcción, en
`feature/bodegas-perfil-comercial`) · **Depende de:** 060 (nombre comercial y edición desde la consola, V75), 005
(tiquete), 028 (variantes), 032 (servicios), 035, 045, 053 · **Responsable:** por asignar · **Origen:** reunión 5
(2026-12-10), PDF punto 14 y lo dicho de viva voz sobre bodegas · **Migración:** V77 (reservada) ·
**Decisiones:** D58 y D59 tomadas (2026-12-10); falta que la persona apruebe la spec

## Objetivo
1. Que el dueño de la ferretería cree sus **bodegas** (p. ej. una bodega fuera del almacén donde guarda más mercancía)
   y les **anexe los productos** que tiene allí, de varios a la vez.
2. Que cada empresa configure su **perfil comercial** (logo, razón social y NIT, dirección, teléfonos, horarios y pie
   de factura) y que salga en su tiquete y en sus documentos.

## Lo que ya existe (no se duplica)
- **Crear bodegas:** ya existe (`/api/bodegas`, permiso `BODEGA_GESTIONAR`, módulo Inventario; Configuración ›
  Bodegas). Una bodega puede ir sin sede. No se puede desactivar con stock.
- **Stock por bodega:** `stock_producto_bodega`; solo cambia por `movimiento_inventario` (regla de oro 2).
- **Mover mercancía:** Inventario › Movimientos registra **un producto a la vez**: traslado entre bodegas, ajuste
  positivo (con motivo), ajuste negativo y salida. La pestaña de existencias ya filtra por bodega.
- **Mínimos y máximos:** por sede (`producto_sede`), no por bodega.

## Qué falta
- Ver una bodega **con sus productos** (lo que tiene y cuánto) desde la bodega, no desde el kardex.
- **Anexar varios productos a la vez** a una bodega: hoy hay que hacer un movimiento por producto.
- El tiquete y el PDF de la orden solo muestran razón social, NIT y dirección. No hay logo, teléfonos, horarios ni pie
  de factura.
- El administrador puede cambiar la razón social y el NIT de su empresa (`PUT /api/empresa`); con la 060 también lo
  hace la consola. D58 decidió que manda la consola.

## Sedes (D54 = c, spec 060)
Cada sede es una empresa del grupo, así que **las bodegas y el perfil comercial son de cada sede**: el logo, los
teléfonos, los horarios y el pie se configuran en cada una (el super administrador entra a cada sede y los sube). Pasar
mercancía de una sede a otra **no** es el lote de esta spec (que mueve entre bodegas de la misma empresa): es el
traslado entre empresas del grupo de la 035, que ya existe. Con D54 = (c) varias sedes pueden compartir el NIT (060), y
por D58 solo la consola lo cambia.

## Comportamiento

### Parte A: bodegas con sus productos (según D59)
1. Nueva pantalla **Inventario › Bodegas**: cada bodega con su sede, estado y cuántos productos tienen existencia en
   ella. Crear y editar bodegas sigue igual (Configuración › Bodegas) y desde aquí hay un acceso directo.
2. Al abrir una bodega se ve la **lista de sus productos** con su existencia (buscador y exportar a Excel con lo que ya
   existe).
3. **Anexar productos** a la bodega, varios a la vez, de dos formas:
   - **Traer de otra bodega:** se elige la bodega de origen y los productos con su cantidad. Es un traslado: baja en
     el origen y sube en esta bodega, con kardex en las dos.
   - **Registrar existencia inicial:** la mercancía ya está físicamente en la bodega y no está en el sistema. Se eligen
     los productos y sus cantidades, con un motivo obligatorio (p. ej. "inventario inicial bodega 2"). Es un ajuste
     positivo por producto (auditado como hoy).
4. Todo el lote se guarda **junto o nada**: si un producto no alcanza en el origen, no se mueve ninguno y la pantalla
   dice cuál falló.
5. No se anexan agrupadores de variantes (se anexa la variante) ni servicios (no tienen stock). Máximo 200 productos
   por lote; un producto no se repite en el mismo lote.
6. Permisos: ver, cualquier usuario interno con el módulo Inventario; anexar, `INVENTARIO_MOVER` (el mismo de los
   movimientos de hoy).

### Parte B: perfil comercial
7. En **Configuración › Datos de la empresa**, una sección **Perfil comercial**: logo, nombre comercial, dirección,
   teléfono principal y secundario, horarios de atención (texto libre, p. ej. "Lunes a sábado 7:00 a 18:00") y pie de
   factura (texto libre de hasta 6 líneas, p. ej. "Gracias por su compra. Cambios con factura dentro de 30 días").
8. **Logo:** PNG o JPG de hasta 256 KB (viaja con cada tiquete: un logo pesado hace lento el POS). Se ve la vista previa; se puede cambiar o quitar. No se aceptan SVG ni otros
   formatos (el tipo se revisa por el contenido del archivo, no por el nombre).
9. **Razón social y NIT** (según D58): los cambia solo la consola de la plataforma (060); el administrador los ve en su
   perfil con el texto "Para cambiarlos, comunícate con Ferrexia".
10. **Dónde aparece:**
    - **Tiquete del POS** (y su reimpresión): logo arriba, nombre comercial, razón social y NIT,
      dirección, teléfonos, horarios y, al final, el pie de factura.
    - **PDF de la orden de compra:** logo, razón social, NIT, dirección y teléfonos.
    - **PDF de reportes y exportaciones** (tablas): logo pequeño y nombre comercial en el encabezado.
11. Quién edita el perfil: `EMPRESA_GESTIONAR` (el Dueño la tiene). Cada cambio queda en la auditoría de la empresa (el
    logo, solo "cambió el logo").

## Decisiones

### D58 - ¿Quién cambia la razón social y el NIT? **Tomada (2026-12-10): (a)**
- **(a) Solo la consola de la plataforma; el administrador los ve (elegida).** Son los datos del contrato con
  Ferrexia y los legales del tiquete. Evita que una empresa cambie su NIT por el de otra (hoy el único lo frena, pero
  el cambio no lo ve nadie). El administrador edita todo lo demás del perfil (nombre comercial, logo, dirección,
  teléfonos, horarios, pie).
- (b) Los dos, como hoy, con auditoría en ambos lados. Más libertad, pero la consola y la empresa pueden pisarse.
- (c) Solo el administrador (la consola no los toca). Contradice el punto 4 del PDF (el dueño edita cualquier empresa).

**Decisión: (a).** El nombre comercial y la dirección los pueden cambiar los dos (no son datos legales).

### D59 - ¿Qué es "anexar productos a una bodega"? **Tomada (2026-12-10): (a)**
- **(a) Sin tabla nueva: los productos de una bodega son los que tienen existencia en ella; se anexan con movimientos
  en lote (traslado desde otra bodega o existencia inicial) (elegida).** Respeta la regla de oro 2 (el stock solo
  cambia por movimientos), no duplica información y aprovecha el kardex que ya existe.
- (b) Además, una tabla de asignación `bodega_producto` para "asignar" productos con existencia cero (catálogo de la
  bodega, con ubicación o estante). Sirve si quieren ver en la bodega productos que todavía no tienen. Suma una tabla
  de negocio, su pantalla y su prueba de fuga.

**Decisión: (a).** Si después piden ubicación por estante, se hace (b) en otra spec.

## Criterios de aceptación
Parte A:
- [ ] La lista de bodegas muestra cuántos productos tienen existencia en cada una; la de otra empresa no aparece.
- [ ] Traer 3 productos de la bodega 1 a la 2 en un lote deja 3 traslados en el kardex y el stock correcto en las dos.
- [ ] Si uno de los productos no alcanza en el origen, no se mueve ninguno (409 con el código del producto).
- [ ] La existencia inicial exige motivo y queda como ajuste positivo auditado por producto.
- [ ] Un agrupador, un servicio, un producto repetido, más de 200 líneas o origen igual a destino dan 400 / 409.
- [ ] Sin `INVENTARIO_MOVER` no se puede anexar (403) ni se ve el botón.
- [ ] Una empresa no puede anexar a una bodega ni desde una bodega de otra (404) (prueba de fuga).

Parte B:
- [ ] El administrador sube un logo PNG o JPG de hasta 256 KB; un SVG, un archivo renombrado o uno más grande dan 400.
- [ ] El tiquete muestra logo, nombre comercial, teléfonos, horarios y pie de factura; sin logo sale como hoy.
- [ ] El PDF de la orden y el de los reportes salen con el logo.
- [ ] `PUT /api/empresa` ya no cambia razón social ni NIT (D58); la consola sí.
- [ ] Una empresa nunca recibe el logo ni el perfil de otra (prueba de fuga).

## Fuera de alcance
- Mínimos y máximos por bodega (siguen por sede). Ubicación o estante dentro de la bodega (otra spec si se pide).
- Mover mercancía entre sedes (empresas del grupo) en lote: sigue siendo el traslado entre empresas de la 035.
- Un perfil comercial o un logo compartido por todas las sedes del grupo: cada sede configura el suyo.
- Cargar la existencia inicial desde Excel (la carga masiva de hoy no toca stock y así sigue).
- Factura electrónica DIAN (fase futura): el pie de factura es del tiquete POS.
- Almacenamiento de archivos por empresa con cuota (punto 11 del PDF, fase siguiente).
- Recortar o redimensionar el logo en el servidor: se muestra a un tamaño fijo.
- El logo en el recibo de abono de cartera y en el comprobante de domicilio (se suman después con el mismo dato).
