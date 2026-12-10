# Plan 062

Revisado por el arquitecto el 2026-12-10 contra `develop` 41ca780 más lo que deja la 060. Rama de construcción
`feature/bodegas-perfil-comercial`, sacada de `develop` **con la 060 mezclada** (usa `empresa.nombre_comercial` y la
edición de la consola). **Migración V77** (reservada). Decisiones tomadas el 2026-12-10: **D58 = (a)** (razón social y
NIT solo los cambia la consola) y **D59 = (a)** (anexar = movimientos en lote, sin tabla nueva). Con **D54 = (c)** (060)
cada sede es una empresa del grupo: bodegas, lote y perfil son de cada sede y nada de este plan cambia por eso.

Se puede construir en dos PR: **062-A bodegas** (sin migración; no depende de la 060) y **062-B perfil comercial**
(V77; después de la 060 y de la 061 para respetar el orden de números).

## Lo que hay hoy (develop 41ca780)
- **Bodegas:** `BodegaController` (`/api/bodegas`, `@RequiereModulo(INVENTARIO)`, `@UsuarioInterno`): GET lista y
  detalle; POST, PUT y PATCH activar/desactivar con `BODEGA_GESTIONAR`. `BodegaResponse(id, nombre, direccion,
  sedeId, sedeNombre, activo)`. Front: catálogo genérico "bodegas" en `features/configuracion/catalogos.ts` con
  `roles: ['ADMIN_SISTEMA']` (no por permiso).
- **Movimientos:** `MovimientoInventarioService` es el **único** que cambia stock. `registrar(MovimientoRequest)` →
  `aplicar(tipo, productoId, origenId, destinoId, cantidad, motivo, refTipo, refId)`: `productoActivo` (rechaza
  inactivo, agrupador y servicio), `bodegaActiva`, bloqueo `FOR UPDATE` de las filas de stock en orden de id de bodega,
  `STOCK_INSUFICIENTE`, movimiento con saldo y costo vigente, auditoría `INVENTARIO_AJUSTE` en ajustes, alerta de sede,
  regularización de faltantes (030), aviso de bajo mínimo. Todo `@Transactional`.
- `InventarioController` (`/api/inventario`): `GET /stock?productoId&bodegaId` (lista sin paginar),
  `GET /movimientos`, `POST /movimientos` con `INVENTARIO_MOVER` (ALMACENISTA y ADMIN_SISTEMA).
- `MovimientoConsistente` valida tipo y bodegas del request individual. Exportación de existencias por bodega ya
  existe (`GET /api/exportaciones/inventario/stock?bodegaId=`).
- Front: `features/inventario/movimientos.{ts,html}` (existencias por bodega y registro de un movimiento),
  `core/ui/buscador-producto` (`sc-buscador-producto`).
- **Empresa:** `EmpresaController` (`/api/empresa`, `@UsuarioInterno`): GET `/modulos`, GET, PUT con
  `EMPRESA_GESTIONAR`. `EmpresaRequest` exige `razonSocial` y `nit`; `EmpresaService.actualizar` valida NIT único
  y audita `EMPRESA_EDITAR`.
- **Archivos:** `StorageClient` (`guardar(in, ext)` → clave, `abrir`, `eliminar`), `TipoArchivo` (PNG, JPEG, WEBP...
  con firma: `coincide(cabecera)`, `BYTES_FIRMA = 12`), `DocumentoService.borrarSiSeRevierte` (patrón para no dejar
  archivos huérfanos).
- **Tiquete:** `VentaService.tiquete` → `TiqueteResponse(copia, impresion, impresoEn, empresa, nit, direccion, sede,
  venta, impuestos)`; el front arma el HTML en `features/pos/tiquete.ts` (`htmlTiquete`, con `escapar`).
- **PDF:** `OrdenPdfGenerador.generar(EmpresaResponse, orden, proveedor, usuario)` (encabezado razón social, NIT,
  dirección) y `TablaPdfGenerador.generar(titulo, periodo, EmpresaResponse, ...)` (título con la razón social). Los dos
  los llama `ExportacionService` con `empresa()` = `empresaService.obtener()`. OpenPDF **no lee WEBP**.

## Reglas que aplican
1. **Stock solo por `movimiento_inventario`:** el lote llama a `aplicar` por línea; no hay escritura directa en
   `stock_producto_bodega`. Un lote es **una** transacción (todo o nada).
2. **Empresa del JWT:** producto y bodegas se buscan con repositorios con `@TenantId`; el logo y el perfil salen de
   `EmpresaContexto.requerida()`. Pruebas de fuga.
3. **Permisos:** `POST /api/inventario/movimientos/lote` con `INVENTARIO_MOVER`; `POST`/`DELETE`/`GET
   /api/empresa/logo` con `EMPRESA_GESTIONAR`; módulos como hoy.
4. **Archivos seguros:** tipo por firma (no por nombre ni por `Content-Type`), solo PNG y JPEG, tamaño máximo antes de
   guardar, nombre interno generado, archivo borrado si la transacción se revierte, el anterior borrado después del
   commit. El texto del perfil se escapa en el HTML del tiquete (ya lo hace `escapar`).
5. **Auditoría** de cambios del perfil y del logo (sin el contenido del archivo) y del lote (resumen).
6. Javadoc en todo; doclint; sin dependencias nuevas; no se edita ninguna `V*`.

## Parte A: bodegas con sus productos (sin migración)

### A1. Conteo por bodega
- `StockProductoBodegaRepository`: `@Query("select s.bodega.id, count(s) from StockProductoBodega s where s.cantidad
  > 0 group by s.bodega.id") List<Object[]> productosConExistenciaPorBodega()` (JPQL sobre entidad con `@TenantId`:
  Hibernate agrega la empresa).
- `BodegaResponse` suma `long productosConExistencia` (Javadoc); `BodegaService.listar` arma un mapa con la consulta
  anterior (una sola consulta, no una por bodega); `obtener` usa un conteo por bodega.

### A2. Movimiento en lote
- DTO `MovimientoLoteRequest(@NotNull TipoMovimiento tipo, @Positive Long bodegaOrigenId, @NotNull @Positive Long
  bodegaDestinoId, @Size(max=250) String motivo, @NotEmpty @Size(max=200) @Valid List<Linea> lineas)` con
  `Linea(@NotNull @Positive Long productoId, @NotNull @Positive @Digits(14,4) BigDecimal cantidad)`.
- `MovimientoLoteResponse(int lineas, List<RegistroMovimientoResponse> movimientos)`.
- `MovimientoInventarioService.registrarLote(MovimientoLoteRequest)` `@Transactional`:
  1. `tipo` solo `TRASLADO` o `AJUSTE_POSITIVO` (400 `TIPO_NO_PERMITIDO_EN_LOTE`).
  2. `TRASLADO`: origen obligatorio y distinto del destino (400 `ORIGEN_IGUAL_DESTINO`). `AJUSTE_POSITIVO`: sin origen y
     motivo obligatorio (400 `MOTIVO_OBLIGATORIO`).
  3. Productos repetidos → 400 `PRODUCTO_REPETIDO` (con los ids).
  4. Ordenar las líneas por `productoId` (orden de bloqueo fijo: dos lotes cruzados no se bloquean entre sí; dentro de
     cada línea `aplicar` ya bloquea las bodegas en orden de id).
  5. Por línea: `aplicar(tipo, productoId, origen, destino, cantidad, motivo, "LOTE", null)`. Si una línea falla, la
     excepción revierte todo; envolverla para que el mensaje diga el código del producto (`STOCK_INSUFICIENTE` ya lo
     dice; `PRODUCTO_INACTIVO`, agrupador y servicio también).
  6. Auditoría `INVENTARIO_LOTE` (nueva en `AccionAuditoria`, entidad `MOVIMIENTO_INVENTARIO`, id del primero):
     `"tipo=TRASLADO; origen=1; destino=2; lineas=3; motivo=..."`.
- Avisos de bajo mínimo: `aplicar` puede avisar una vez por línea; para un lote está bien (son productos distintos).
- `InventarioController`: `POST /api/inventario/movimientos/lote` con `@RequierePermiso(Permisos.INVENTARIO_MOVER)`,
  201, Javadoc con los códigos de error.
- `movimiento_inventario.referencia_tipo` es `VARCHAR(50)` (V1): `"LOTE"` cabe sin migración. `aplicar` es privado:
  `registrarLote` va en la misma clase. Revisar que el kardex del front no dependa de una lista cerrada de
  `referenciaTipo` (si la tiene, sumar "LOTE" → "Lote").

### A3. Front: Inventario › Bodegas
- Ruta `/app/inventario/bodegas` (módulo INVENTARIO, cualquier interno) y opción en el menú de Inventario
  (`core/navegacion/menu.ts`).
- `features/inventario/bodegas.{ts,html}`: tarjetas o tabla con nombre, sede, estado y "N productos"; enlace
  "Crear o editar bodegas" a `/app/configuracion/bodegas` (solo con `BODEGA_GESTIONAR`).
- Detalle (`/app/inventario/bodegas/:id`): buscador; tabla de existencias de `GET /api/inventario/stock?bodegaId=`;
  botón Exportar (la exportación que ya existe); botón **Anexar productos** (con `conPermiso(..., 'INVENTARIO_MOVER')`
  y no en solo lectura).
- Ventana "Anexar productos" (`sc-ventana-vidrio`): dos pestañas, **Traer de otra bodega** (selector de origen,
  excluye la actual) y **Existencia inicial** (motivo obligatorio). Filas con `sc-buscador-producto` (sin agrupadores ni
  servicios) y cantidad; agregar y quitar filas; máximo 200. Guardar llama al lote; si responde error, mostrar el
  mensaje del servidor (dice qué producto). Al terminar, recargar la lista.
- `InventarioService` (front): `moverLote(req)`.
- `catalogos.ts`: el catálogo "bodegas" pasa a permiso `BODEGA_GESTIONAR` con `conPermiso` (053) en vez de
  `roles: ['ADMIN_SISTEMA']`.

## Parte B: perfil comercial (V77)

### B1. Base de datos
Archivo: `backend/src/main/resources/db/migration/V77__perfil_comercial_empresa.sql`.
```sql
-- Spec 062: perfil comercial de la empresa (logo, teléfonos, horarios y pie del tiquete).
ALTER TABLE empresa
    ADD COLUMN logo_clave          VARCHAR(500) NULL,   -- clave en el almacenamiento (StorageClient)
    ADD COLUMN logo_mime           VARCHAR(40)  NULL,
    ADD COLUMN telefono_principal  VARCHAR(20)  NULL,
    ADD COLUMN telefono_secundario VARCHAR(20)  NULL,
    ADD COLUMN horario_atencion    VARCHAR(250) NULL,
    ADD COLUMN pie_factura         VARCHAR(500) NULL;
```
Sin datos nuevos ni permisos (usa `EMPRESA_GESTIONAR`). `./mvnw clean`.

### B2. Entidad y DTO
- `Empresa`: los seis campos con Javadoc.
- `EmpresaResponse`: suma `nombreComercial`, `telefonoPrincipal`, `telefonoSecundario`, `horarioAtencion`,
  `pieFactura`, `tieneLogo` (boolean). **Nunca** la clave del archivo.
- `EmpresaRequest` (D58 = a): **quitar** `razonSocial` y `nit`; sumar `nombreComercial` (`@NotBlank @Size(max=150)`),
  `telefonoPrincipal` y `telefonoSecundario` (`@Pattern("^$|^[0-9+()\\- ]{7,20}$")`), `horarioAtencion`
  (`@Size(max=250)`), `pieFactura` (`@Size(max=500)`; además en Java: máximo 6 líneas → 400 `PIE_DEMASIADO_LARGO`).
  Jackson ignora campos desconocidos (configuración por defecto de Spring Boot): un front viejo que mande razón social
  no rompe, solo no la cambia. Verificar que `spring.jackson.deserialization.fail-on-unknown-properties` no esté en
  `true`.
- Las pruebas que hacen `PUT /api/empresa` (p. ej. `AislamientoEmpresasTest.laConfiguracionDeAnticipoYToleranciaEsDeCadaEmpresa`,
  ≈1290, que hoy manda el NIT) deben mandar `nombreComercial`; si alguna comprueba que el NIT cambió, pasa a comprobar
  que **no** cambió.
- `EmpresaService.actualizar`: deja de tocar razón social y NIT (y su validación de NIT); guarda lo nuevo; auditoría
  `EMPRESA_EDITAR` con el resumen ampliado. Javadoc: "razón social y NIT los cambia la plataforma (D58)".

### B3. Logo
- `EmpresaService` (o `LogoEmpresaService` nuevo en `empresa/service`, recomendado):
  - `subirLogo(MultipartFile)` `@Transactional`: vacío → 400; `getSize() > 262_144` → 400 `LOGO_MUY_GRANDE`; leer los
    primeros `TipoArchivo.BYTES_FIRMA` bytes y aceptar solo `PNG` o `JPEG` con `coincide` (si no, 400
    `LOGO_FORMATO`: "Suba un PNG o JPG"); `storageClient.guardar(in, tipo.extensionPrincipal())`; borrar el nuevo si la
    transacción se revierte (mismo patrón que `DocumentoService.borrarSiSeRevierte`); guardar clave y mime; borrar el
    anterior **después del commit**. Auditoría `EMPRESA_LOGO` `"subido; tipo=image/png; bytes=12345"`.
  - `quitarLogo()`: limpia y borra el archivo después del commit; auditoría `EMPRESA_LOGO` `"quitado"`. Sin logo → 204
    igual (idempotente).
  - `logo()`: `Optional<Logo(byte[] bytes, String mime)>` de la empresa del contexto (leer con `storageClient.abrir`);
    si el archivo no está (borrado a mano), `Optional.empty()` y un `log.warn`.
  - `logoDataUrl()`: `"data:" + mime + ";base64," + Base64` o `null`.
- `EmpresaController`: `POST /api/empresa/logo` (multipart `archivo`), `DELETE /api/empresa/logo`,
  `GET /api/empresa/logo` (bytes con su `Content-Type`, `Cache-Control: private, no-store` para no cruzar cachés entre
  sesiones), los tres con `@RequierePermiso(Permisos.EMPRESA_GESTIONAR)`.
- `AccionAuditoria.EMPRESA_LOGO` (la columna es `VARCHAR(80)`).

### B4. Dónde aparece
- **Tiquete:** `TiqueteResponse` suma `nombreComercial`, `telefonos` (los dos unidos con " · ", o `null`), `horario`,
  `pieFactura`, `logo` (data URL o `null`). `VentaService.tiquete` los llena desde la empresa y `logoDataUrl()`.
  Javadoc de los parámetros.
- **Front `features/pos/tiquete.ts` (`htmlTiquete`):** si `t.logo` cumple
  `/^data:image\/(png|jpeg);base64,[A-Za-z0-9+/=]+$/`, `<img class="logo" src="...">` centrado (máx. 60 mm de ancho,
  30 mm de alto) antes del nombre; si no cumple, no se pinta. Nombre comercial como `h1`, debajo la razón social (si es
  distinta), NIT, dirección, teléfonos y horario (todo con `escapar`). Al final, el pie con saltos de línea respetados
  (`escapar` y luego `\n` → `<br>`).
- **PDF de la orden (`OrdenPdfGenerador`):** nuevo parámetro `byte[] logo` (o un record `Encabezado(empresa, logo)`);
  si hay logo, `Image.getInstance(bytes)`, `scaleToFit(140, 60)`, alineado a la izquierda, antes de la razón social;
  sumar teléfonos. Si la imagen falla al leerse, seguir sin logo (log `warn`): el PDF nunca falla por el logo.
- **PDF de tablas (`TablaPdfGenerador`):** mismo encabezado con logo pequeño (`scaleToFit(90, 40)`) y el nombre
  comercial en el título.
- `ExportacionService`: obtener el logo una vez por exportación y pasarlo a los generadores. Excel sin cambios.

### B5. Consola (D58 = a)
- Nada nuevo: la 060 ya edita razón social y NIT desde la consola (con su regla de NIT compartido solo entre sedes del
  mismo grupo). Solo verificar que el `PUT /api/plataforma/empresas/{id}` sigue siendo el único que los cambia.

### B6. Front: perfil comercial
- `features/configuracion/empresa.ts`: razón social y NIT pasan a **solo lectura** con la ayuda "Para cambiarlos,
  comunícate con Ferrexia"; nueva sección **Perfil comercial**: nombre comercial, teléfonos, horarios, pie de factura
  (`textarea`, contador de líneas y caracteres que avisa, sin bloquear de más: el servidor decide), y el **logo** con
  vista previa (obtenida con `GET /api/empresa/logo` como blob → `URL.createObjectURL`, liberada al salir), botones
  "Cambiar logo" (input `accept="image/png,image/jpeg"`) y "Quitar logo".
- `core/servicios` de empresa: `subirLogo(file)`, `quitarLogo()`, `logo()`.

## Pruebas

### Parte A (backend)
- **`MovimientoInventarioServiceTest`** (ampliar) o `MovimientoLoteTest` (nuevo):
  - traslado de 3 productos de la bodega 1 a la 2 → 3 llamadas a `aplicar` en orden de `productoId`, respuesta con 3
    movimientos, una auditoría `INVENTARIO_LOTE`;
  - ajuste positivo sin motivo → 400 `MOTIVO_OBLIGATORIO`; traslado sin origen u origen = destino → 400;
  - producto repetido → 400 `PRODUCTO_REPETIDO`; tipo `SALIDA_CONSUMO` → 400 `TIPO_NO_PERMITIDO_EN_LOTE`;
  - 201 líneas → 400 por `@Size` (prueba del controlador o de validación).
- **Integración (MySQL real, en `AislamientoEmpresasTest` o una clase nueva con el mismo perfil):**
  - `elLoteEsTodoONada`: stock en origen 10 y 1; lote de 5 y 5 → 409 `STOCK_INSUFICIENTE` y **ninguna** fila de
    `movimiento_inventario` nueva; el stock de las dos bodegas no cambió.
  - Kardex: tras un lote exitoso, cada producto tiene su `TRASLADO` con saldo de origen y destino.
- **Controlador:** `POST /api/inventario/movimientos/lote` sin `INVENTARIO_MOVER` → 403; con módulo INVENTARIO apagado
  → 403 `MODULO_NO_CONTRATADO`.
- **`BodegaServiceTest`** / `ProductoYBodegaServiceTest`: `productosConExistencia` cuenta solo cantidades > 0.

### Parte A (fuga, `AislamientoEmpresasTest`)
- `elLoteNoUsaBodegasNiProductosDeOtraEmpresa`: el almacenista de A manda un lote con destino una bodega de B → 404;
  con origen de B → 404; con un producto de B → 404; el stock de B no cambia.
- `elConteoDeProductosPorBodegaEsDeSuEmpresa`: `GET /api/bodegas` de B no muestra las bodegas de A ni cuenta sus
  productos.

### Parte B (backend)
- **`LogoEmpresaServiceTest`**: PNG válido se guarda (clave y mime) y audita; un `.png` que en realidad es un PDF →
  400 `LOGO_FORMATO`; un SVG → 400; WEBP → 400; 262.145 bytes → 400 `LOGO_MUY_GRANDE`; cambiar el logo borra el anterior
  solo después del commit (verificar con `TransactionSynchronization` simulada o en integración); si falla el guardado
  de la empresa, se borra el nuevo.
- **`EmpresaServiceTest`**: `actualizar` ya no cambia razón social ni NIT aunque el JSON los traiga (prueba de
  controlador con el cuerpo viejo); pie con 7 líneas → 400 `PIE_DEMASIADO_LARGO`; auditoría con los campos nuevos.
- **`VentaServiceTest`** (tiquete): con logo trae el data URL y los campos del perfil; sin logo, `logo = null`.
- **`OrdenPdfGeneradorTest`** (o el de exportación): con un PNG pequeño genera un PDF válido (empieza con `%PDF`); con
  bytes corruptos genera el PDF sin logo.

### Parte B (fuga, `AislamientoEmpresasTest`)
- `elLogoYElPerfilSonDeCadaEmpresa`: A sube su logo y su pie; `GET /api/empresa/logo` con el Dueño de B → 404 (B no tiene
  logo), nunca los bytes de A; `GET /api/empresa` de B no trae el pie de A; el tiquete de una venta de B no trae el logo
  de A.

### Frontend (Vitest)
- `bodegas.spec.ts`: lista con el conteo tal como llega; "Anexar productos" solo con `INVENTARIO_MOVER`; la pestaña
  de existencia inicial exige motivo; un error del servidor se muestra tal cual; no se puede elegir la misma bodega como
  origen.
- `tiquete.spec.ts` (o donde se pruebe `htmlTiquete`): con logo válido pinta `<img>`; con un `logo` que no es data URL de
  PNG/JPEG no pinta nada; el pie con `<script>` sale escapado; sin perfil sale como hoy.
- `empresa` (configuración): razón social y NIT deshabilitados; subir logo llama al servicio; quitar logo pide
  confirmación.

### Cierre
- `cd backend && ./mvnw verify` (doclint) y `cd frontend && npm test`.
- Docker: crear "Bodega externa" sin sede; anexarle 3 productos trayéndolos de la principal y 2 con existencia inicial;
  ver kardex y existencias. Subir un logo, poner teléfonos, horario y pie; imprimir un tiquete (y una copia); descargar
  el PDF de una orden y un reporte en PDF.
