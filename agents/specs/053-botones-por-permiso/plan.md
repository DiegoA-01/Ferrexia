# Plan 053

Rama `feature/reunion-4`, sacada de `develop` (e63bef8) el 2026-12-02. Comparte rama con 054 y 055.

## Lo que hay hoy
- `SesionService.tieneRol(lista)`: si la lista viene de `conPermiso(roles, permiso)` decide por el permiso; si es un
  arreglo simple (`tieneRol(['COMPRADOR'])`) decide **solo por el nombre del rol**. Ese segundo uso es el problema.
- `SesionService.tienePermiso(permiso)`: permisos efectivos de la sesión (roles + permisos sueltos, spec 047).
- Backend: 222 `@RequierePermiso`, cero `hasRole`; solo 6 chequeos por rol, todos reglas del Dueño (D23, D29, D30 y
  precios delegados).
- El Dueño tiene todos los permisos del catálogo (V64, D25), salvo `PORTAL_PROVEEDOR`.

## Pasos
1. Inventario: cada `tieneRol([...])` con arreglo simple en `frontend/src/app` (sin `.spec.ts`). Por cada uno: archivo,
   línea, botón o acción, endpoint que llama, permiso de su `@RequierePermiso`, cambio propuesto. Se escribe en la
   tabla de abajo y **se revisa con el equipo antes de tocar código**.
2. Excepciones (se quedan con rol): lista con la razón de cada una.
3. Huecos: botones cuyo endpoint no tiene permiso claro o no coincide; se deciden antes de seguir.
4. Cambiar los botones a `tienePermiso(...)`, manteniendo `!soloLectura()`, `tieneModulo(...)` y las condiciones de
   estado.
5. `scripts/sembrar_demo.py`: asignar el centro de costo de la demo al Dueño (PUT del usuario administrador).
6. Pruebas (Vitest): el Dueño ve los botones clave; un rol propio con el permiso los ve y uno sin el permiso no.
7. `tsc`, `ng test`, revisión en Docker con el Dueño, el jefe de compras y el cajero; actualizar el índice.

## Inventario (paso 1, hecho el 2026-12-02)
Rutas desde `frontend/src/app/features/`. "Hoy" es el rol que se pide; "Permiso" es el del `@RequierePermiso` del
endpoint que llama el botón. Todos conservan `!soloLectura()`, `tieneModulo(...)` y las condiciones de estado.

### Compras
| Archivo:línea | Botón o acción | Hoy | Endpoint | Permiso nuevo |
|---|---|---|---|---|
| cotizaciones/rfq-lista.ts:63 | "Nueva RFQ" | COMPRADOR | `POST /api/rfqs` | `RFQ_GESTIONAR` |
| solicitudes/aprobaciones.ts:78 | "Crear RFQ" en la solicitud aprobada | COMPRADOR | `POST /api/rfqs` | `RFQ_GESTIONAR` |
| cotizaciones/analisis.ts:50 | Editar/abrir (borrador), cerrar (abierta), adjudicar (cerrada), explicar con IA | COMPRADOR | `PUT/abrir/cerrar /api/rfqs/{id}`, `POST …/adjudicacion`, `…/analisis/explicar` | `RFQ_GESTIONAR`; adjudicar `ADJUDICACION_CREAR`; IA `ANALISIS_GENERAR` (se separa en tres) |
| cotizaciones/analisis.ts:55 | Ver lo que leyó la IA | COMPRADOR, ADMIN_COMPRAS, AUDITOR | `GET …/extraccion` | `COTIZACION_LECTURA_VER` |
| cotizaciones/analisis.ts:56 | Corregir lo que leyó la IA | COMPRADOR, ADMIN_COMPRAS | `PUT/PATCH …/extraccion` | `COTIZACION_LECTURA_CONFIRMAR` |
| solicitudes/solicitud-form.ts:69 | "Crear producto nuevo" desde la solicitud | ADMIN_COMPRAS | crear producto | `PRODUCTO_GESTIONAR` |
| solicitudes/aprobaciones.ts:247 | Ver el presupuesto del centro de costo | ADMIN_COMPRAS, COMPRADOR, APROBADOR, ADMINISTRATIVO, AUDITOR | `GET /api/presupuestos` | `PRESUPUESTO_VER` |
| solicitudes/aprobaciones.ts:144 | Ver el nombre del solicitante | ADMIN_SISTEMA, AUDITOR | `GET /api/usuarios/{id}` | `USUARIO_VER` |
| ordenes/ordenes-lista.ts:22 | "Orden directa" | COMPRADOR | `POST /api/ordenes/directa` | `ORDEN_GESTIONAR` |
| ordenes/orden-detalle.ts:53 | Cancelar / nueva versión de la orden | COMPRADOR | `POST /api/ordenes/{id}/cancelar`, `…/version` | `ORDEN_GESTIONAR` |
| ordenes/orden-detalle.ts:78 | Volver a cruzar la factura | ADMINISTRATIVO | `POST /api/facturas/{id}/recruzar` | `FACTURA_REGISTRAR` |
| ordenes/orden-detalle.ts:83 | Registrar y anular pagos | ADMINISTRATIVO | `POST /api/ordenes/{id}/pagos`, `/api/pagos/{id}/anular` | `PAGO_REGISTRAR` |
| ordenes/orden-detalle.ts:88 | Registrar factura | ADMINISTRATIVO | `POST /api/ordenes/{id}/facturas` | `FACTURA_REGISTRAR` |
| pagos/pagos.ts:40 | Anular pago desde la lista | ADMINISTRATIVO | `POST /api/pagos/{id}/anular` | `PAGO_REGISTRAR` |
| recepcion/recepcion.ts:61 y .html:123 | "Registrar recepción" y su texto de ayuda | ALMACENISTA | `POST /api/ordenes/{id}/recepciones` | `RECEPCION_REGISTRAR` (el texto dice "sin permiso para registrar") |
| recepcion/recepcion.ts:54 | "Cerrar recepción" | ALMACENISTA, ADMIN_COMPRAS | `POST …/recepciones/cerrar` | `RECEPCION_CERRAR` |
| recepcion/recepcion.ts:63 | Resolver mercancía de más (y su texto) | COMPRADOR, ADMIN_COMPRAS | `POST /api/recepciones/lineas/{id}/resolver-exceso` | `RECEPCION_RESOLVER_EXCESO` |
| despachos/despachos.ts:63 | "Nuevo despacho", confirmar | ALMACENISTA | `POST /api/despachos`, `…/confirmar` | `DESPACHO_GESTIONAR` |
| despachos/despachos.ts:64 | Anular despacho | ALMACENISTA, ADMIN_COMPRAS | `POST /api/despachos/{id}/anular` | `DESPACHO_ANULAR` |
| proveedores/proveedores.ts:77 | Habilitar, rechazar, suspender y **Editar datos (categorías)** | ADMIN_COMPRAS | `PATCH /api/proveedores/{id}/…`, `PUT /api/proveedores/{id}` | `PROVEEDOR_GESTIONAR` |
| inicio/inicio.html:48 | Habilitar proveedor desde el aviso del inicio | ADMIN_COMPRAS | `PATCH /api/proveedores/{id}/habilitar` | `PROVEEDOR_GESTIONAR` |
| layout/shell/shell.ts:346 | Contador de proveedores por habilitar | ADMIN_COMPRAS | `GET /api/proveedores?estado=PENDIENTE` | `PROVEEDOR_GESTIONAR` (quien decide) |
| catalogos/catalogos.ts:49 | Aceptar o rechazar artículos del proveedor | ADMIN_COMPRAS, COMPRADOR | `PATCH /api/catalogos/{id}` | `CATALOGO_PROVEEDOR_DECIDIR` |
| informes/informes.ts:31 | Escribir y responder el informe de compras | ADMIN_COMPRAS | `POST /api/informes-compras` | `INFORME_COMPRAS_ENVIAR` |
| informes/informes.ts:30 | Pedir el informe y marcarlo leído | ADMIN_SISTEMA | `POST /api/informes-compras/pedir`, `…/leido` | `INFORME_COMPRAS_PEDIR` |

### Inventario y configuración
| Archivo:línea | Botón o acción | Hoy | Endpoint | Permiso nuevo |
|---|---|---|---|---|
| inventario/movimientos.ts:76 | Registrar movimiento | ALMACENISTA | `POST /api/inventario/movimientos` | `INVENTARIO_MOVER` |
| inventario/inventario.ts:60 | Pedir desde el inventario | SOLICITANTE | crear solicitud | `SOLICITUD_GESTIONAR` |
| inventario/inventario.ts:58 | Enlace al reporte de inventario | AUDITOR, ADMIN_COMPRAS, COMPRADOR, APROBADOR, ADMINISTRATIVO, ALMACENISTA | `GET /api/reportes/inventario` | `REPORTE_INVENTARIO` |
| inventario/reabastecimiento.ts:67 | Elegir y pedir lo que falta | SOLICITANTE | `POST /api/reabastecimiento/borrador` | `REABASTECIMIENTO_SOLICITAR` |
| inventario/reabastecimiento.ts:68 | Ajustar el plazo por producto | ADMIN_COMPRAS | por confirmar (ver huecos) | por confirmar |
| inicio/inicio.ts:142 | Cargar sugerencias de reorden | ADMIN_COMPRAS, COMPRADOR, ALMACENISTA, SOLICITANTE, AUDITOR | `GET /api/reorden/sugerencias` | `REORDEN_VER` |
| inicio/inicio.ts:145 y tablero/tablero.ts:241 | Facturas en revisión | ADMINISTRATIVO, ADMIN_COMPRAS, AUDITOR | `GET /api/facturas?estado=EN_REVISION` | `FACTURA_BUSCAR` |
| configuracion/politicas.ts:45 | Agregar, editar y activar políticas | ADMIN_COMPRAS | `/api/politicas-aprobacion` | `POLITICA_APROBACION_GESTIONAR` |
| configuracion/presupuestos.ts:51 | Nuevo presupuesto, cambiar monto | ADMIN_COMPRAS | `/api/presupuestos` | `PRESUPUESTO_GESTIONAR` |
| configuracion/pesos.ts:33 | Editar pesos de evaluación | ADMIN_COMPRAS | `POST /api/config-pesos` | `PESOS_EVALUACION_GESTIONAR` |
| configuracion/contratos.ts:68 | Nuevo contrato, vigencia, anular | ADMIN_COMPRAS | `/api/contratos` | `CONTRATO_GESTIONAR` |
| configuracion/importacion/importacion.ts:48 | Importar productos | ADMIN_COMPRAS | importación de productos | `CATALOGO_BASE_GESTIONAR` |

### Ventas y caja
| Archivo:línea | Botón o acción | Hoy | Endpoint | Permiso nuevo |
|---|---|---|---|---|
| caja/caja.ts:78 | Nueva caja, editar caja, tolerancia | ADMIN_SISTEMA | `POST/PUT /api/cajas`, `PUT /api/cajas/configuracion` | `CAJA_GESTIONAR` |
| caja/caja.ts:82 | Aprobar diferencia del turno | SUPERVISOR_VENTAS, ADMIN_SISTEMA | `POST /api/turnos/{id}/aprobar` | `TURNO_SUPERVISAR` |
| caja/categorias-caja.ts:84 | Crear y editar categorías de movimiento | ADMIN_SISTEMA, SUPERVISOR_VENTAS | `/api/cajas/categorias-movimiento` | `CAJA_CATEGORIAS_GESTIONAR` |
| cartera/cartera.ts:37 | Poner o quitar excepción de mora | SUPERVISOR_VENTAS, ADMIN_SISTEMA | `PUT/DELETE /api/cartera/clientes/{id}/excepcion` | `CARTERA_EXCEPCION` |
| clientes/clientes.ts:38 | Crear y editar clientes | CAJERO, VENDEDOR, SUPERVISOR_VENTAS, ADMIN_SISTEMA | `POST/PUT /api/clientes` | `CLIENTE_GESTIONAR` |
| clientes/clientes.ts:40 | Condiciones de crédito del cliente | SUPERVISOR_VENTAS, ADMIN_SISTEMA | por confirmar | por confirmar |
| clientes/clientes.ts:41 | Exportar clientes a Excel | ADMIN_SISTEMA, AUDITOR | por confirmar | por confirmar |
| ventas/ventas.ts:108 | Ver límites de descuento | ADMIN_SISTEMA, SUPERVISOR_VENTAS, AUDITOR | `GET /api/ventas/limites-descuento` | `VENTA_LIMITES_VER` |
| ventas/ventas.ts:107 (límites) | Guardar límites de descuento | ADMIN_SISTEMA | `PUT /api/ventas/limites-descuento` | `VENTA_LIMITES_GESTIONAR` |
| ventas/reportes-ventas.ts:73 | Ver el cuadre diario | ADMIN_SISTEMA, AUDITOR | `GET /api/reportes/cuadre` | `REPORTE_VENTAS_DUENO` |
| ventas/reportes-ventas.ts:74 | "Revisar otra vez" el cuadre | ADMIN_SISTEMA | `POST /api/reportes/cuadre/{fecha}` | `CUADRE_REVISAR` |

## Excepciones (paso 2): se quedan con rol
| Archivo:línea | Qué es | Por qué se queda |
|---|---|---|
| solicitudes/aprobaciones.ts:64 y aprobaciones.html:66 | Autoaprobación y "Tú, como dueño de la empresa" | D30: depende de que la solicitud sea **del Dueño**, no de un permiso |
| caja/caja.ts:133 (`esPropio`) | Turno propio del Dueño | D29/D23: regla de quién es el cajero del turno |
| caja/turno/movimiento-caja.ts:105 y ventas/ventas.ts:107 (anular y devolver) | El Dueño no pide PIN de supervisor | D23/D24: el PIN autoriza a otro; el Dueño es la autoridad. Por revisar si un permiso "autoriza sin PIN" lo reemplaza |
| configuracion/importacion/importacion.ts:51 y :55 | Precios por importación: el Dueño siempre; compras solo si el Dueño se lo delegó | Igual que `PreciosService` en el backend (precios delegados a compras) |
| solicitudes/aprobaciones.ts:59 (`soloPide`) | Título "Mis solicitudes" para quien solo pide | Texto de la pantalla; se puede pasar a "no tiene `SOLICITUD_APROBAR` ni ver todas", por decidir |

## Huecos de permisos (paso 3): por decidir antes de tocar código
1. `POST /api/solicitudes/{id}/decision`, `POST /api/turnos/{id}/cerrar`, `POST /api/turnos/{id}/movimientos`,
   `POST /api/exportaciones/solicitudes/correo` y `GET /api/inventario/movimientos` no tienen `@RequierePermiso`: el
   servicio decide (política de aprobación, dueño del turno…). Confirmar que es a propósito.
2. reabastecimiento.ts:68 (ajustar plazo por producto), clientes.ts:40 (condiciones de crédito) y clientes.ts:41
   (exportar): buscar el endpoint exacto y su permiso.
3. analisis.ts:50 junta tres acciones con permisos distintos (`RFQ_GESTIONAR`, `ADJUDICACION_CREAR`,
   `ANALISIS_GENERAR`): se separa en tres señales.
4. `POST /api/ventas/{id}/cambiar-pago` pide `VENTA_VER` (solo ver): revisar si debería ser un permiso de cobro.

## Lo que se hizo (2026-12-02)
- **Cómo:** cada botón usa `sesion.tieneRol(conPermiso([roles de siempre], 'PERMISO'))`, el patrón que ya usan las rutas y
  el menú (`ROLES_*`). Con los permisos de la sesión cargados decide **solo el permiso** (el Dueño, los roles propios y los
  permisos sueltos de la spec 047); el rol queda como respaldo mientras los permisos no han cargado. En las plantillas se
  usa un campo `acceso…` del componente.
- Resueltos los huecos de los botones: plazo de reabastecimiento `PRODUCTO_GESTIONAR` (`PATCH /api/productos/{id}/plazo`),
  condiciones de crédito del cliente `VENTA_SUPERVISAR` (lo exige `ClienteService`), exportar clientes `EXPORTAR_CLIENTES`.
- `analisis.ts`: `esComprador` se separó en `puedeGestionarRfq` (`RFQ_GESTIONAR`), `puedeAdjudicar`
  (`ADJUDICACION_CREAR`), `puedeEmitirOrden` (`ORDEN_GESTIONAR`) y `puedeGenerarAnalisis` (`ANALISIS_GENERAR`).
- `ventas.ts`: los límites de descuento usan `puedeLimites` (`VENTA_LIMITES_GESTIONAR`); `esDueno` queda solo para el PIN.
- Enlace "Cambiar los valores de la empresa" en reabastecimiento: `EMPRESA_GESTIONAR`.
- Textos de ayuda que nombraban roles ("Solo bodega (ALMACENISTA)…", "Solo COMPRADOR o ADMIN_COMPRAS…") ahora dicen
  "No tienes permiso para…".
- Quedan con rol solo las 5 excepciones de arriba (8 usos).
- `sembrar_demo.py` asigna el centro de costo de la demo al Dueño (`GET /api/auth/me` + `PUT /api/usuarios/{id}`).
- Pruebas nuevas: `rfq-lista.spec.ts` (Dueño, rol propio con y sin `RFQ_GESTIONAR`) y en `proveedores.spec.ts` (Dueño y rol
  propio con y sin `PROVEEDOR_GESTIONAR`). `tsc` sin errores y `ng test` 524 en verde.
- Docker: el Dueño de la demo ya ve "Nueva RFQ" y, en el proveedor, "Editar datos" y "Suspender".
  El cajero sigue viendo "Mi turno" con sus acciones (retiro, gasto, ingreso, abono, cerrar turno). El jefe de compras
  no se revisó en Docker.
- **Sin hacer (backend, fuera de esta spec):** huecos 1 (endpoints sin `@RequierePermiso` que decide el servicio) y 4
  (`cambiar-pago` con `VENTA_VER`); quedan anotados para revisarlos aparte.

