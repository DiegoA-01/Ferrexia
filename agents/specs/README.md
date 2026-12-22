# Specs

Una carpeta por cambio, numerada para conservar el orden: `NNN-nombre/` con `spec.md` (qué y por qué, sin tecnología),
`plan.md` (cómo: tablas, endpoints, pantallas y pruebas) y `tasks.md` (pasos T1, T2… que se marcan con `[x]` solo si sus
pruebas pasan). El flujo está en `AGENTS.md`.

Estados de una spec: **Propuesta** (en revisión) → **Aprobada** (se puede planear y construir) → **En construcción** →
**Hecha** (criterios de aceptación verificados).

> **Revisión del 2026-11-20 (rama `fix/ventas-pos-revision`, sobre `feature/ventas-pos`).** Las specs 004 a 008 se
> construyeron juntas en `feature/ventas-pos`. La revisión corrigió: la devolución de una venta a crédito rebaja primero
> su deuda (no saca efectivo ni crea saldo a favor mientras se deba); la venta devuelta del todo devuelve también el
> redondeo; el reintento con la misma clave ve la venta ya creada y rechaza otro carrito (`CLAVE_REPETIDA`); el turno se
> bloquea en la primera lectura (venta, devolución y abono, mismo orden de bloqueo); el permiso de descuento no pasa el
> límite de quien lo da; el pedido se cobra con sus mismos productos (`PEDIDO_DISTINTO`); una venta de menos de $25 no se
> redondea a cero; el costo promedio parte del costo vigente y no cuenta la bodega de averías; el abono con tarjeta o
> transferencia pide referencia; la cartera entrega `vencido`; y el POS fija el carrito mientras la venta va en camino,
> no vacía el carrito con Esc desde un campo ni sin preguntar, F9 en el cobro confirma y descarta cotizaciones viejas.

## Índice

| Spec | Fase de la spec original | Qué entrega | Rama | Depende de | Estado |
|---|---|---|---|---|---|
| [000-ci-github-actions](000-ci-github-actions/spec.md) | F0 | CI con GitHub Actions, Dependency Review y CodeQL | `feature/ci-github-actions` | — | Hecha (PR #26) |
| [001-ventas-catalogo](001-ventas-catalogo/spec.md) | F1 | Módulos, roles, impuestos, código de barras, listas y precios con historial | `feature/ventas-catalogo` | 000 | Hecha (V29 + V31, PR #28) |
| [002-ventas-clientes](002-ventas-clientes/spec.md) | F2 | Clientes, consumidor final, autorización de datos | `feature/ventas-clientes` | 001 | Hecha (V32, PR #29) |
| [003-caja-turnos](003-caja-turnos/spec.md) | F3 | Cajas, turnos, libro de caja, PIN de supervisor, cierre ciego | `feature/caja-turnos` | 001 | Hecha (V33, PR #30) |
| [004-venta-backend](004-venta-backend/spec.md) | F4 | La venta en una sola transacción: precios, descuentos, impuestos, pagos, stock, caja, idempotencia | `feature/ventas-pos` | 002, 003 | Hecha (V34, PR #32) |
| [005-pos-frontend](005-pos-frontend/spec.md) | F5 | POS con lector y atajos, cobro, tiquete de 80 mm, mi turno | `feature/ventas-pos` | 004 | Hecha (PR #32; falta prueba en Docker) |
| [006-anulacion-devolucion](006-anulacion-devolucion/spec.md) | F6 | Anulación en el turno y devolución de cliente | `feature/ventas-pos` | 004 | Hecha (V35, PR #32) |
| [007-cartera](007-cartera/spec.md) | F7 | Crédito, cupos, abonos y edades | `feature/ventas-pos` | 004 | Hecha (V37, PR #32) |
| [008-costo-promedio-margen](008-costo-promedio-margen/spec.md) | F8 | Costo promedio ponderado y margen real | `feature/ventas-pos` | 004 | Hecha (V36, PR #32) |
| [009-reportes-cuadre](009-reportes-cuadre/spec.md) | F9 | Reportes de ventas y caja, tablero, cuadre diario automático | `feature/ventas-reportes` | 006, 008 | Hecha (V38) |
| [010-endurecimiento-e2e](010-endurecimiento-e2e/spec.md) | F10 | Alertas, pruebas de punta a punta en el CI, prueba de carga | `feature/ventas-endurecimiento` | 009 | Hecha (V39; falta ver el `e2e` del CI en GitHub) |
| [011-menu-por-categorias](011-menu-por-categorias/spec.md) | — | Menú lateral en siete grupos: Ventas, Compras, Inventario, Reportes, Gestión humana y Gestión | `feature/menu-por-categorias` | — | Hecha (PR #12) |
| [012-inicio-categorias](012-inicio-categorias/spec.md) | — | Tablero de categorías con icono en la página de Inicio | `feature/inicio-categorias` | 011 | Hecha (PR #13) |
| [013-menu-desplegable](013-menu-desplegable/spec.md) | — | Barra lateral con categorías desplegables y tarjetas de Inicio que entran directo a su categoría | `feature/menu-desplegable` | 011, 012 | Hecha (PR #14; la regla de varias categorías abiertas la reemplaza la 017) |
| [014-pestanas-categoria](014-pestanas-categoria/spec.md) | — | Fila de pestañas con las pantallas de la categoría actual en cada pantalla | `feature/pestanas-categoria` | 011, 013 | Hecha (PR #15) |
| [015-cajas-ocupadas](015-cajas-ocupadas/spec.md) | — | "Mi turno" muestra qué cajas están ocupadas, por quién y desde cuándo | `feature/cajas-ocupadas` | 003, 005 | Hecha (PR #16) |

### Reunión N.° 2 (2026-11-23)
Specs que salen de los 55 puntos de la reunión N.° 2. El agrupado por tema, el reparto entre dos personas y las fases
están en [`../plan-reunion-2.md`](../plan-reunion-2.md). Todas están en **Propuesta**: se revisan, se toman sus
decisiones y se aprueban antes de escribir el plan.

| Spec | Fase | Qué entrega | Rama | Depende de | Responsable | Estado |
|---|---|---|---|---|---|---|
| [016-pos-ajustes-rapidos](016-pos-ajustes-rapidos/spec.md) | 1 | Sin últimos 4 dígitos, voucher opcional, método de pago obligatorio, pedidos eliminados visibles | `feature/pos-ajustes-rapidos` | 005, 006 | Persona 1 | Hecha (V40, PR #19) |
| [017-interfaz-general](017-interfaz-general/spec.md) | 1 | Punto de miles, sin flechas en números, sin scroll horizontal, pestañas fijas, una categoría abierta | `feature/interfaz-general` | 013, 014 | Persona 2 | Hecha (PR #20; arreglo de pestañas en #22) |
| [018-mi-turno-claro](018-mi-turno-claro/spec.md) | 1 | "Mi turno" sin "crear turno" con turno abierto, botón de cerrar, acciones en menú, revisión del flujo de cajas | `feature/mi-turno-claro` | 003, 015 | Persona 1 | Hecha (PR #22; falta revisión en Docker con el cajero) |
| [019-reorganizar-menu](019-reorganizar-menu/spec.md) | 1 | Reportes en su categoría (con el informe de compras) e Importación de datos en Configuración | `feature/reorganizar-menu` | 011, 013 | Persona 2 | Hecha (PR #23) |
| [020-empresa-sedes-simples](020-empresa-sedes-simples/spec.md) | 1 | Código de ingreso automático y sede con enlace de Google Maps | `feature/empresa-sedes-simples` | SaaS 2 | Persona 2 | Hecha (V41, PR #24) |
| [021-mi-turno-movimientos](021-mi-turno-movimientos/spec.md) | 2 | Facturas del turno con paginación, ingresos y egresos con categoría, esperado antes de cerrar | `feature/mi-turno-movimientos` | 018 | Persona 1 | Hecha (V42, PR #26) |
| [022-permisos-plantillas-rol](022-permisos-plantillas-rol/spec.md) | 2 | Permisos por acción, plantillas de rol, permisos sueltos y clave corta del personal | `feature/permisos-plantillas-rol` | SaaS 3 | Persona 2 | Hecha (V43 y V44, PR #27 y #28) |
| [023-cierre-por-denominacion](023-cierre-por-denominacion/spec.md) | 2 | Cierre contando billetes y monedas, vista de ventas por turno | `feature/cierre-por-denominacion` | 021 | Persona 1 | Mezclada (V45, PR #29); falta revisión en Docker |
| [024-planes-simbolicos](024-planes-simbolicos/spec.md) | 2 | Sin planes: los módulos se eligen al crear la empresa; las existentes con todos | `feature/cierre-por-denominacion` (con la 023 y la 027) | SaaS 2 | Persona 2 | Mezclada (V46, PR #29); falta revisión en Docker |
| [025-caja-con-permisos](025-caja-con-permisos/spec.md) | 3 | El dueño vende, cajas por persona, retiro y gasto sin PIN con permiso | `feature/cierre-por-denominacion` (con la 023, 024 y 027) | 022 | Persona 1 | Mezclada (V47 y V48, PR #29); revisada en Docker, falta aprobación |
| [026-producto-completo](026-producto-completo/spec.md) | 3 | Categoría y proveedor al vuelo, impuesto, unidad ajustable, stock máximo, proveedor y fecha del costo | `feature/cierre-por-denominacion` | 001 | Persona 2 | Mezclada (V49, PR #29); falta decidir la unidad con movimientos |
| [027-venta-agil](027-venta-agil/spec.md) | 3 | Categorías en el pedido y el POS, cliente y pago en un paso | `feature/cierre-por-denominacion` (con la 023) | 005, 016 | Persona 1 | Mezclada (PR #29); falta revisión en Docker |
| [028-variantes-producto](028-variantes-producto/spec.md) | 3 | Atributos y variantes con código, precio y stock propios | `feature/variantes-producto` | 026 | Persona 2 | Hecha (V50); falta revisión en Docker |
| [029-anular-factura-metodo-pago](029-anular-factura-metodo-pago/spec.md) | 3 | Anular factura de un turno cerrado y cambiar el método de pago | `feature/anular-factura-metodo-pago` | 006, 022 | Persona 1 | Hecha (V51); falta revisión en Docker |
| [030-venta-sin-stock](030-venta-sin-stock/spec.md) | 4 | Vender sin existencia con permiso, aviso y reporte | `feature/venta-sin-stock` | 004, 022 | Persona 1 | Hecha (V52); falta revisión en Docker |
| [031-proveedor-sin-perfil](031-proveedor-sin-perfil/spec.md) | 4 | Proveedor sin cuenta que cotiza con un enlace de un solo uso y anti-bot | `feature/proveedor-sin-perfil` | — | Persona 2 | Hecha (V54); falta revisión en Docker |
| [032-domicilios](032-domicilios/spec.md) | 4 | Venta a domicilio, domiciliarios, estados y dinero contraentrega | `feature/domicilios` | 004, 021 | Persona 1 | Hecha (V53); falta revisión en Docker |
| [033-solicitudes-compra-mejoradas](033-solicitudes-compra-mejoradas/spec.md) | 4 | Proveedor específico o abierta, historial y edición, alertas que bloquean | `fix/ajustes-prueba-usuarios` (por pedido del usuario) | — | Persona 2 | Hecha (V55; aprobada en Docker 2026-11-26) |
| [034-reportes-ventas-ampliados](034-reportes-ventas-ampliados/spec.md) | 4 | Ventas por categoría, empleado, producto, medio de pago, tipo de servicio y caja | `feature/reportes-ventas-ampliados` | 009, 019, 023, 032 | Persona 1 | Hecha (V56); falta revisión en Docker |
| [035-sedes-super-admin](035-sedes-super-admin/spec.md) | 4 | Grupo de empresas con un super administrador | `feature/sedes-super-admin` | 020, 022 | Persona 2 | Hecha (V57); falta revisión en Docker |
| [036-ajustes-prueba-usuarios](036-ajustes-prueba-usuarios/spec.md) | 4 | Ajustes de la prueba con usuarios: avisos al crear empresa, cantidad y existencia en el POS, detalle de venta en su fila, Inicio solo con categorías y pendientes | `fix/ajustes-prueba-usuarios` | 005, 012, 020, 024 | Persona 1 | Hecha (sin migración; aprobada en Docker 2026-11-26) |
| [037-ingreso-sin-codigo](037-ingreso-sin-codigo/spec.md) | 4 | Ingreso solo con correo y contraseña, sin código de empresa; correo único en todo el sistema | `feature/ingreso-sin-codigo` | 020, 035 | Persona 1 | Hecha (V58, PR #40); falta revisión en Docker |
| [038-pedido-crear-solicitud](038-pedido-crear-solicitud/spec.md) | 4 | Crear la solicitud de compra desde un pedido interno; el pedido se cierra solo al recibir la mercancía | `feature/pedido-crear-solicitud` | 022, V59 | Persona 1 | Hecha (V60, V61); falta revisión en Docker |
| [039-pedido-varios-productos](039-pedido-varios-productos/spec.md) | 4 | Pedido interno con varios productos y buscador de productos con lista desplegable (Pedidos y Movimientos) | `feature/pedido-varios-productos` | 038 | Persona 1 | Hecha (V62); falta revisión en Docker |
| [040-tablero-nuevo](040-tablero-nuevo/spec.md) | 4 | Tablero nuevo en Reportes: medidor de meta diaria, ventas por hora o día con filtro por medio, compras e inventario y panel de pendientes | `feature/tablero-nuevo` | 009, 034, 036 | Persona 1 | Hecha (V63); falta revisión en Docker |
| [041-riel-y-barra](041-riel-y-barra/spec.md) | 4 | Menú en riel de íconos y barra superior en píldora en toda la app | `feature/riel-y-barra` | 011, 014, 017, 040 | Persona 1 | Hecha (sin migración); falta revisión en Docker |
| [043-productos-agiles](043-productos-agiles/spec.md) | 5 | Productos: buscador, 20 por página desde el servidor, editar arreglado, ventana flotante, código opcional, sin fecha del costo al crear | `feature/productos-agiles` | 001, 026, 028 | DiegoA-01 | Hecha (PR #72), revisada en Docker 2026-12-02 |
| [044-categorias](044-categorias/spec.md) | 5 | Apartado de categorías: crear sin producto, renombrar, desactivar y conteo de productos | `feature/categorias` | 001, 026 | DiegoA-01 | Hecha (PR #73), revisada en Docker 2026-12-02 |
| [045-presentaciones-por-producto](045-presentaciones-por-producto/spec.md) | 5 | Presentaciones por producto (caja de N) y valor por unidad calculado | `feature/presentaciones`, `feature/presentaciones-compra` | 001, 029, 042 | por asignar | Hecha (V67 y V73; comprar y recibir mezclado en #92); D45 a D47 tomadas; falta revisión en Docker (orden con presentación y recepción en cajas) y marcar criterios |
| [046-eliminar-productos-proveedores](046-eliminar-productos-proveedores/spec.md) | 5 | Eliminar productos y proveedores sin perder el historial (borrado lógico) | `feature/eliminar-sin-perder-historial` | 001, 031 | DiegoA-01 | Hecha (V68), revisada en Docker 2026-12-02 |
| [047-permisos-por-modulo](047-permisos-por-modulo/spec.md) | 5 | Permisos: "Todos" por módulo en roles y por persona | `feature/permisos-por-modulo` | 022 | DiegoA-01 | Hecha (PR #71), revisada en Docker 2026-12-02 |
| [048-cajas-del-dueno](048-cajas-del-dueno/spec.md) | 5 | Cerrar cualquier turno y operar cajas abiertas con permiso (por defecto el Dueño) | `feature/cerrar-cualquier-turno` | 003, 021, 023, 025 | DiegoA-01 | Hecha (V65, PR #70), revisada en Docker 2026-12-02 |
| [049-reporte-anulados](049-reporte-anulados/spec.md) | 5 | Reporte de ventas anuladas con filtros de fecha, persona y motivo | `feature/reporte-anulados` | 019, 029, 034 | DiegoA-01 | Hecha (PR #76), revisada en Docker 2026-12-02 |
| [050-dueno-aprueba-su-solicitud](050-dueno-aprueba-su-solicitud/spec.md) | 5 | El Dueño aprueba su propia solicitud como autoaprobación | `feature/dueno-aprueba-su-solicitud` | 033 | DiegoA-01 | Hecha (PR #75), revisada en Docker 2026-12-02 |
| [051-cotizaciones-y-avisos-al-proveedor](051-cotizaciones-y-avisos-al-proveedor/spec.md) | 5 | Flujo de cotizaciones revisado y avisos al proveedor (invitación, cancelación, adjudicación) | `feature/cotizaciones-avisos` | 031, 033 | por asignar | Hecha (V66); falta revisión en Docker |
| [052-lexico](052-lexico/spec.md) | 5 | Léxico de indicadores, balances y títulos con glosario | `fix/lexico-indicadores` | 009, 019, 034, 040 | por asignar | Hecha (sin migración); falta revisión en Docker |
| [053-botones-por-permiso](053-botones-por-permiso/spec.md) | 5 | Botones y acciones por permiso, no por nombre de rol (reunión 4, punto 2) | `feature/reunion-4` | 022, 047, 050 | por asignar | Hecha (sin migración), revisada en Docker 2026-12-02 |
| [054-antibot-en-docker](054-antibot-en-docker/spec.md) | 5 | Anti-bot del enlace del proveedor configurado en Docker y la demo | `feature/reunion-4` | 031, 051 | por asignar | Hecha (sin migración), probada en Docker 2026-12-02; falta decidir T6 |
| [055-correo-y-whatsapp](055-correo-y-whatsapp/spec.md) | 5 | Correo y WhatsApp reales para los avisos (reunión 4, punto 1) | `feature/reunion-4` | 051 | por asignar | Por aprobar (D34). Va de última; toma la **V82 o la siguiente libre** al empezar (la V78 es de la 059, la V79 del ajuste de pagos, la V80 de la 063 y la V81 de la 065; la V69 no sirve, D50) |
| [056-dueno-aprueba-adjudicacion](056-dueno-aprueba-adjudicacion/spec.md) | 5 | El Dueño aprueba su propia adjudicación como autoaprobación y termina la compra (pago, orden por contrato, factura) | `feature/dueno-aprueba-adjudicacion` | 050, 051 | DiegoA-01 | Aprobada (D35 y D36 tomadas; sin migración) |
| [057-indicadores-de-compras](057-indicadores-de-compras/spec.md) | 5 | Indicadores de compras con metas y semáforo, entregas atrasadas y calendario de pagos (guía de compras estratégicas) | `spec/compras-estrategicas` | 040, 051 | Martin (Advilmar24) | En construcción (V70, mezclada en #91); T9 y T10 (exportar, glosario y demo) en la rama `feature/indicadores-compras-cierre` (`1315d7e`), sin PR todavía |
| [058-clasificacion-de-productos](058-clasificacion-de-productos/spec.md) | 5 | Kraljic, ABC-XYZ, fuente única, riesgo de proveedor y ruta de compra sugerida (guía de compras estratégicas); en dos entregas: 058-A clasificación y riesgo, 058-B ruta, reabastecimiento y cronograma | `feature/clasificacion-productos` (A), `feature/clasificacion-productos-b` (B) | 026, 028, 033, 046, 057 | por asignar | Aprobada (2026-12-04; D39, D40, D48 a D53 tomadas); A (V74, #93) y B (#94) mezcladas en `develop`; falta solo T14 (demo con 12 meses de historia: `scripts/sembrar_demo.py --historia`, D53; sin ejecutar: necesita Python y reiniciar la base de Docker con `docker compose down -v`) |
| [059-proveedores-por-cuadrante](059-proveedores-por-cuadrante/spec.md) | 5 | Calificación ponderada de proveedores por cuadrante, puntaje mínimo, plan de mejora, proveedores en observación (cierra 054 T6), calendario de evaluaciones y percepción, precio objetivo y máximo internos y checklist de negociación (guía de compras estratégicas). Alcance recortado el 2026-12-11: los pesos para comparar cotizaciones por cuadrante (parte A, D41) quedan para una fase siguiente porque chocan con la matriz única de `PesosService` | `feature/proveedores-por-cuadrante` | 058, 051, 054 | DiegoA-01 (antes Martin) | **Hecha (V78), mezclada (#100, ccf26ce)**; D42, D43, D44 y D60 a D62 tomadas (2026-12-11); falta T10 (Docker) |

### Reunión N.° 5 (2026-12-10)
Specs que salen de la reunión 5 (PDF "creación y gestión de empresas, suscripción y pagos" y lo dicho de viva voz).
Las tres están **Aprobadas (2026-12-10)**, con sus decisiones (D54 a D59) tomadas el mismo día y la regla del NIT
repetido solo dentro de un grupo confirmada. Orden de construcción: 060 → 061 → 062 (la 062-A, bodegas, puede ir antes: no lleva
migración). Con D54 = (c), **una sede es una empresa del grupo del cliente** (035): la consola la abre con "Agregar
sede" y el dueño entra a todas con el super administrador del grupo. Requisito previo de las pruebas manuales de la
060: revisar la 035 en Docker.

**Estado al 2026-12-10:** la 060 (#97) y la 061 (#98) están mezcladas en `develop` (`7e94888`); la 062 se mezcló en el
#99 (`a146b3f`). A las tres les falta su revisión en Docker (T12 de la 060, T10 de la 061, T11 de la 062), después de la de la 035.

| Spec | Qué entrega | Rama | Depende de | Responsable | Estado |
|---|---|---|---|---|---|
| [060-empresas-y-sedes-desde-la-plataforma](060-empresas-y-sedes-desde-la-plataforma/spec.md) | Alta con nombre comercial, correos, teléfono, subdominio, dirección, confirmación de correo y clave, inicio del periodo y días de prueba; editar empresa; restablecer la clave (y el MFA) del administrador; "Agregar sede" = empresa nueva en el grupo del cliente (crea el grupo y su super administrador si falta), NIT repetido solo dentro del grupo; el administrador ya no crea sedes físicas | `feature/plataforma-empresas` | SaaS 2, 020, 024, 035, 037 | por asignar | **Hecha (V75, #97, con T11-bis de la revisión)**; falta T12 (Docker), después de revisar la 035 en Docker |
| [061-suscripcion-pagos-y-vencimiento](061-suscripcion-pagos-y-vencimiento/spec.md) | Pagos de la suscripción (solo registro), vencimiento que calcula Java, aviso 3 días antes y gracia de 4 días solo al Dueño, suspensión automática, sección Pagos en la consola; módulo apagado desaparece del menú | `feature/suscripcion-pagos` | 060 | por asignar | **Hecha (V76, #98, con T9-bis)**; falta T10 (Docker) |
| [062-bodegas-y-perfil-comercial](062-bodegas-y-perfil-comercial/spec.md) | Bodegas con sus productos y anexar varios a la vez (traslado o existencia inicial, todo o nada); perfil comercial (logo, teléfonos, horarios, pie) en el tiquete y los PDF | `feature/bodegas-perfil-comercial` | 060 (parte B), 005, 028, 053 | por asignar | **Hecha (V77, con T10-bis), mezclada (#99, a146b3f)**; falta T11 (Docker) |

### Ajustes después de la reunión 5 (2026-12-16)

| Spec | Qué entrega | Rama | Depende de | Responsable | Estado |
|---|---|---|---|---|---|
| [063-centro-costo-general](063-centro-costo-general/spec.md) | Centro de costo "General" (`GEN`) en cada empresa, protegido (no se desactiva ni cambia su código); quien puede hacer solicitudes queda en él por defecto (alta de empresa y sede, usuarios nuevos, permiso suelto o rol propio, migración); el campo "Centro de costo" de Usuarios solo para quien puede solicitar | `spec/centro-costo-general` (construcción en `feature/centro-costo-general`) | 018-a, 022, 033, 038, 060 | DiegoA-01 | **Hecha y mezclada (#108, 2026-12-17)** (V80; D63 a D67 en (a)); falta T9 en Docker con la sesión de la persona |
| [064-grupos-mantenimiento](064-grupos-mantenimiento/spec.md) | Pantalla Grupos de la consola para consultar y mantener: sin "Crear grupo", buscador, estado y vencimiento de cada sede, renombrar, eliminar grupos vacíos y agregar dueño con correo y clave dos veces | `feature/grupos-mantenimiento` | 035, 060, 061 | DiegoA-01 | **Hecha y mezclada (#112, 2026-12-18)** (sin migración); falta T7 en Docker |
| [065-un-solo-dueno](065-un-solo-dueno/spec.md) | Una persona, una cuenta, todas sus sedes: el alta crea al "Dueño de la empresa" (cuenta de grupo vinculada; toda empresa nace con su grupo); "Agregar sede" ya no pide administrador; el dueño entra por `/ingreso`, elige sede y cambia sin volver a escribir la clave; rol visible "Dueño"; correo de la empresa opcional; migración de los dueños existentes | `spec/un-solo-dueno` (construcción en `feature/un-solo-dueno`) | 035, 037, 060, 064 | DiegoA-01 | **Hecha y mezclada (#114, 2026-12-18)** (V81; D68 a D74 en (a)); falta T18 en Docker con la sesión de la persona |

**Reunión 5, fase siguiente (sin spec todavía):**
- Punto 11, almacenamiento por empresa (cuota y carpeta por empresa; hoy `StorageClient` guarda todo junto con claves
  al azar). Va con el paso 19 del backend.
- Punto 12, paginación de la auditoría global: **ya está hecha** (`PlataformaAuditoriaController` con
  `PageResponse` de 20 y filtro por empresa; la pantalla tiene Anterior/Siguiente). Falta solo, si se pide, filtrar por
  acción y por fechas.
- Punto 13, alertas de errores del servidor al dueño del software (errores 5xx y procesos que fallan, por correo cuando
  llegue la 055).
- Punto 15, integraciones: WhatsApp (spec 055), DIAN (**fase futura**, después del cierre del backend, según
  `CLAUDE.md`), OCR, impresión directa de tirillas y página web de la empresa.
- Punto 16, canal de comunicaciones y novedades del dueño del software a las empresas.

Al terminar la 006 el negocio ya puede **vender y cuadrar caja**. De la 007 en adelante se suman crédito, márgenes y
control fino.

**Futuro (sin spec todavía):** factura electrónica DIAN; repuestos: compatibilidad por marca y modelo de vehículo y
referencias cruzadas; catálogos de proveedor en PDF leídos con IA; correo real por SMTP.

## Decisiones

| # | Pregunta | Decisión | Estado | Spec |
|---|---|---|---|---|
| D1 | ¿Se permite vender sin stock (stock negativo)? | **No.** Es la principal fuente de descuadres. | **Tomada** (2026-11-20, construida en V34) | 004 |
| D2 | ¿El precio de mostrador incluye IVA? | **Sí**, como es costumbre en Colombia; Java separa base e impuesto. | **Tomada** (construida en V29) | 001 |
| D3 | ¿Redondear el total en efectivo a $50? | **Sí**, guardando la diferencia en `redondeo` para que cuadre. | **Tomada** (2026-11-20, construida en V34) | 004 |
| D4 | ¿Crédito a clientes en la primera versión? | **Sí, con la 007**: clientes registrados, sin pasar el cupo, bloqueo por mora con excepción manual. | **Tomada** (2026-11-20) | 007 |
| D5 | ¿Roles nuevos `SUPERVISOR_VENTAS` y `VENDEDOR`? | **Sí**; el dueño puede asignar los dos a la misma persona en negocios pequeños. | **Tomada** (2026-11-19) | 001 |
| D6 | ¿Tolerancia de diferencia de caja sin aprobación? | $2.000, configurable por empresa. | **Tomada** (2026-11-19) | 003 |
| D7 | ¿Una caja puede descontar de varias bodegas? | **No**: una caja, una bodega. Los traslados ya existen. | **Tomada** (2026-11-19) | 003 |
| D8 | ¿Quién fija precios: solo el dueño o también el jefe de compras? | El dueño, con opción de delegarlo a `ADMIN_COMPRAS`. | **Tomada** (construida en V29) | 001 |
| D9 | ¿Precio distinto por caja y por unidad del mismo producto? | **Sí**, como pedía la spec original; hoy el precio se guarda solo en la unidad del producto. | **Tomada** (2026-11-19) | 001 |
| D10 | ¿Cómo son las contraseñas del personal y quién las ve? | Dueño y administradores: clave fuerte (12+, mayúscula, número, símbolo) y MFA. Personal: clave corta o PIN de 6 dígitos que asigna el jefe. Nadie **ve** una clave (se guardan cifradas): se **restablece** y queda auditado. | Tomada (2026-11-25, tal como está; se construye en la Parte B de la 022) | 022 |
| D11 | ¿Qué pasa con los planes? | Se quitan los planes. Al crear una empresa, el dueño de la plataforma marca en un panel los módulos que necesita; después los prende o apaga uno por uno. Las empresas que ya existían quedan con todos los módulos. Las tablas de planes se conservan sin uso. | Tomada (2026-11-25, por el equipo: sin planes, módulos por empresa) | 024 |
| D12 | ¿Las sedes pasan a ser empresas separadas con un super administrador? | Grupo de empresas aisladas con un super administrador que cambia de empresa sin volver a ingresar. Faltan las tres preguntas de la spec 035. | Tomada (2026-11-27: empresas aparte en un grupo con super administrador; productos y precios propios; traslados entre empresas por código con recepción en la destino) | 035 |
| D13 | ¿Se permite vender sin existencia? (revisa D1) | Sí, solo con permiso y motivo, con aviso y reporte. Falta elegir: stock negativo marcado o faltante pendiente sin bajar de cero. | Tomada (2026-11-26: faltante pendiente, el stock nunca baja de cero; permiso para Dueño, Administrador y Supervisor) | 030 |
| D14 | ¿El proveedor deja de tener cuenta? | Sí: cotiza con un enlace de un solo uso, solo el nombre obligatorio, límite de peticiones y anti-bot. El portal se deja de usar. | Tomada (2026-11-26: tal como está, portal retirado; anti-bot con Turnstile por HTTP; no espera a la 033) | 031 |
| D15 | ¿Retiros y gastos sin PIN? | Con el permiso, sin PIN; sin el permiso, PIN del supervisor como hoy. | Tomada (2026-11-25, tal como está) | 025 |
| D16 | ¿Se puede cambiar el método de pago de una factura? | Sí en facturas POS, con permiso y motivo, ajustando la caja; nunca en facturas electrónicas DIAN. | Tomada (2026-11-26, tal como está; permisos para Dueño, Administrador y Supervisor, el cajero con PIN) | 029 |
| D17 | ¿Se puede superar el stock máximo? | Sí, con alerta; no bloquea. | Tomada (2026-11-25, tal como está) | 026 |
| D18 | ¿Qué roles quedan? | Permisos por acción con plantillas: Dueño, Administrador, Cajero, Vendedor, Supervisor de ventas, Bodega, Compras y Contador/Auditor; cada usuario migra sin ganar ni perder acceso. | Tomada (2026-11-25, tal como está) | 022 |
| D19 | ¿Qué alcance tiene domicilios? | Venta tipo domicilio con dirección y envío, domiciliario, estados y pago contraentrega en la caja; sin mapa en vivo ni app. | Tomada (2026-11-26: tal como está; contraentrega como venta al despachar; envío como producto servicio) | 032 |
| D20 | ¿El cajero ve lo esperado antes de cerrar? (revisa el cierre ciego de la 003) | Cuenta primero y después ve lo esperado y la diferencia; quien tenga el permiso "ver esperado" lo ve siempre. | Tomada (2026-11-25, opción A: cierre ciego; mientras llega la 022 ven lo esperado SUPERVISOR_VENTAS y ADMIN_SISTEMA) | 021 |
| D21 | ¿Las alertas de presupuesto excedido y solicitud duplicada se pueden saltar con justificación? (revisa la 18-a) | Solo quien tenga el permiso `SOLICITUD_EXCEPCION` (por defecto el Dueño); los demás quedan bloqueados. | Tomada (2026-11-26: opción recomendada, se aplicó al empezar la 033; se puede cambiar a bloquear siempre) | 033 |
| D22 | ¿Cómo se pasa de un pedido interno a una compra? | Botón "Crear solicitud" en el pedido (con `PEDIDO_INTERNO_GESTIONAR`): formulario prellenado, la solicitud queda a nombre de quien pulsa, el pedido sin producto elige uno del catálogo, y el pedido se cierra solo con la recepción total (vuelve a Pendiente si la solicitud se rechaza o cancela). | Tomada (2026-11-30) | 038 |
| D23 | ¿Quién aprueba la diferencia del turno del Dueño? (revisa la regla "nadie aprueba lo suyo" de la 003) | El Dueño (`ADMIN_SISTEMA`) aprueba la diferencia de su propio turno con observación obligatoria; queda en auditoría como autoaprobación. Los demás siguen sin poder aprobar lo suyo. | Tomada (2026-11-30, pedida por el dueño del negocio) | 003 |
| D24 | ¿El Dueño necesita el PIN de otro supervisor para sus propias acciones de caja? (revisa la regla "nadie autoriza lo suyo" de la 006) | No: si la sesión es el Dueño (`ADMIN_SISTEMA`), las acciones que piden supervisor (anular, devolver, cambiar pago, retiros y gastos, descuentos sobre el límite) se hacen sin pedir PIN y quedan en auditoría como autorizadas por el Dueño. Los demás siguen necesitando el PIN de otro supervisor. | Tomada (2026-12-01, pedida por el dueño del negocio) | 006 |
| D25 | ¿Qué permisos tiene el Dueño? | Todos los del catálogo (V64), salvo `PORTAL_PROVEEDOR`. Las reglas de control siguen: nadie aprueba su propia solicitud; las excepciones del Dueño son D23, D24, D30, D35 y D36. Toda migración que cree un permiso nuevo debe dárselo también a ADMIN_SISTEMA. |
| D26 | ¿Cómo se arma el código de un producto creado sin código? (043) | Prefijo de 3 letras de la categoría + consecutivo de 4 cifras por empresa (CON-0001); si choca se toma el siguiente. | Tomada (2026-12-02) | 043 |
| D27 | ¿Las cajas, bolsas y paquetes son por producto o unidades comunes? (045) | Por producto: cada producto define sus presentaciones con su cantidad y código de barras; las unidades comunes (UND, KG, M) no cambian. | Tomada (2026-12-02; precio propio opcional en la presentación o unidad × cantidad) | 045 |
| D28 | ¿Eliminar borra de verdad? (046) | No: borrado lógico. Desaparece de listas, búsquedas y documentos nuevos; el historial lo sigue mostrando; el Dueño puede restaurar. No se elimina con stock ni con documentos abiertos. | Tomada (2026-12-02) | 046 |
| D29 | ¿Quién cierra turnos que no son suyos? (048) | Quien tenga el permiso nuevo "Cerrar y operar turnos de otros" (`TURNO_OPERAR_AJENO`) cierra el turno que sea y registra movimientos en cajas abiertas; por defecto solo el Dueño; el Administrador no lo tiene por defecto y se le puede dar. | Tomada (2026-12-01) | 048 |
| D30 | ¿El Dueño puede aprobar su propia solicitud? (revisa D25) (050) | Sí: si el Dueño hace la solicitud, la aprueba él mismo, como autoaprobación con observación y registro en la auditoría (igual que D23); los demás siguen sin aprobar lo suyo. | Tomada (2026-12-01) | 050 |
| D31 | ¿Qué avisos le llegan al proveedor? (051) | Correo y texto para WhatsApp al invitarlo (ya existe), al cancelar la RFQ o su solicitud (el enlace deja de servir) y al adjudicar (ganó / no seleccionado). | Tomada (2026-12-02; además los avisos de órdenes, que iban al portal desactivado) | 051 |
| D32 | ¿Qué léxico se corrige? (052) | El de indicadores, balances y títulos (tablero, reportes, caja y ventas), con un glosario único; ver la tabla de la spec 052. | Tomada (2026-12-01) | 052 |
| D33 | ¿Los botones se muestran por rol o por permiso? (053) | Por el permiso que exige el endpoint que llaman; solo se quedan con rol las reglas de quién es el usuario (D23, D24, D29, D30) y los textos que dependen de eso. | Tomada (2026-12-02) | 053 |
| D34 | ¿Con qué servicio salen el correo y WhatsApp? (055) | Correo por SMTP estándar (sirve con Gmail, Brevo, SendGrid, SES); WhatsApp por la Cloud API de Meta con plantillas; sin credenciales sigue simulado. | Abierta | 055 |
| D35 | ¿Cómo aprueba el Dueño su propia adjudicación? (revisa D25) (056) | Recomendada: (b) queda pendiente y el Dueño la aprueba con un clic y observación desde la bandeja o desde el análisis de la RFQ, como autoaprobación auditada (igual que D30). Alternativa (a): nace APROBADA al adjudicar. | **Tomada (2026-12-03): (b), un clic con observación** | 056 |
| D36 | ¿La excepción del Dueño a la segregación se extiende a pago, orden por contrato y aprobación de factura? (revisa D25) (056) | Recomendada: sí, a los tres, auditado (`porDueno` / `autoaprobacion`); los demás siguen sin hacer lo suyo. | **Tomada (2026-12-03): sí, a los tres** | 056 |
| D37 | ¿Contra qué se mide el ahorro en compras? (057) | Recomendada: contra la mediana de las ofertas válidas de cada línea de la RFQ y, como segundo dato, contra el último precio pagado; no contra la "primera oferta" (hay una sola por proveedor). | Tomada (2026-12-03): mediana de las ofertas válidas + último precio pagado | 057 |
| D38 | ¿Qué fecha esperada cuenta para las entregas a tiempo y completas? (057) | Recomendada: la de la última versión aceptada de la orden; sin órdenes rechazadas por el proveedor ni anuladas. | Tomada (2026-12-03): la de la versión recibida (la última aceptada) | 057 |
| D39 | ¿Qué se clasifica en Kraljic y ABC-XYZ? (058) | Recomendada: (a) Kraljic por agrupador de variantes (suma su gasto) y ABC-XYZ por producto con stock (simple o variante); la variante muestra el cuadrante de su agrupador. Alternativas: (b) todo por producto con stock (el gasto se reparte entre medidas y lo estratégico sale rutinario); (c) todo por agrupador (se pierde el ABC-XYZ de cada medida, que usa el reabastecimiento). | **Tomada (2026-12-04): la recomendada** | 058 |
| D40 | ¿Umbrales iniciales de la clasificación? (058) | Recomendada: impacto 80 % del gasto, riesgo 50, X < 0,5, Z > 1; mínimo de proveedores: estratégicos 2, apalancados 3, cuello de botella 2, rutinarios 1; editables por empresa con `KRALJIC_GESTIONAR`, auditados y aplicados en el siguiente recálculo; ABC 80/95 fijo. Alternativa: fijos en el código. | **Tomada (2026-12-04): la recomendada** | 058 |
| D41 | ¿Qué cuadrante tiene una RFQ con varios productos? (059) | Recomendada: el de la línea de mayor valor estimado, desempate por la más crítica, editable en borrador. | **No aplica en esta entrega** (2026-12-11): sale con la parte A (pesos de cotizaciones por cuadrante), que choca con la matriz única de `PesosService` | 059 (fase siguiente) |
| D42 | ¿El puntaje ponderado de proveedores recalcula el pasado? (059) | Recomendada: no, solo hacia adelante; los análisis publicados guardan su versión. | **Tomada (2026-12-11):** ya es el comportamiento (la evaluación guarda su puntaje al registrarse, `EvaluacionProveedorService.registrar`) | 059 |
| D43 | ¿"En observación" es un estado o una marca del proveedor? (059) | Recomendada: (a) marca (sigue HABILITADO; la invitación automática lo salta e incluirlo exige permiso y justificación auditada). Alternativa: (b) estado nuevo `EN_OBSERVACION` (toca toda consulta por estado, órdenes y contratos). | **Tomada (2026-12-11): (a)** | 059 |
| D44 | ¿Segunda ronda de negociación en la RFQ? (059) | Recomendada: (a) no en esta spec; sería una spec aparte (enlaces nuevos solo para finalistas). Alternativa: (b) sí, con un enlace nuevo por finalista. | **Tomada (2026-12-11): (a)** | 059 |
| D45 | ¿Dónde se elige la presentación al comprar y cómo se guarda? (045) | Recomendada: en la línea de la solicitud (número entero de presentaciones) y se arrastra a la RFQ y a la orden. La cantidad se sigue guardando en la unidad del producto (presupuesto, contratos, reorden, recepción, cruce de tres vías e indicadores no cambian) y la línea guarda además una foto de la presentación (nombre y unidades). El proveedor cotiza por caja o por unidad con el factor que ya existe. Alternativa: guardar la cantidad en cajas y convertir en cada lector (toca unos diez servicios y consultas nativas). | **Tomada (2026-12-04): la recomendada** | 045 |
| D46 | ¿En qué cuenta el bodeguero al recibir una línea comprada por caja? (045) | Recomendada: elige por línea cajas o unidades (por defecto cajas); el servidor convierte con la foto de la orden y la recepción se guarda siempre en unidades. Alternativa: solo en unidades, mostrando el equivalente en cajas. | **Tomada (2026-12-04): la recomendada** | 045 |
| D47 | ¿Qué pasa con las compras abiertas si se cambia o desactiva una presentación? (045) | Recomendada: nada; solicitudes, RFQ y órdenes usan la foto guardada y se reciben con ella; la presentación inactiva solo deja de ofrecerse en documentos nuevos. Alternativa: no dejar cambiar la cantidad de una presentación ya usada (hay que crear otra). | **Tomada (2026-12-04): la recomendada** | 045 |
| D48 | ¿Cuánta seguridad da cada clase ABC-XYZ en el reabastecimiento? (058) | Recomendada: (a) multiplicar los días de seguridad de la empresa: AY y BZ × 1,5, AZ × 2, el resto × 1 (hacia arriba); CZ "bajo pedido" (solo repone hasta el mínimo y "Elegir todos" lo salta); el producto con días propios y el sin clasificar no cambian. Alternativas: (b) días extra fijos; (c) tabla 3×3 por empresa. | **Tomada (2026-12-04): la recomendada** | 058 |
| D49 | ¿Qué vale un dato que falta en el riesgo? (058) | Recomendada: producto sin evaluaciones = 10 de 20 puntos de cumplimiento (neutral); proveedor sin evaluaciones = probabilidad 2. Alternativas: 0 (no suma riesgo; un producto nuevo de un solo proveedor no sale crítico) o 20 (lo desconocido es riesgoso). | **Tomada (2026-12-04): la recomendada** | 058 |
| D50 | ¿Cómo se numeran las migraciones de ramas en paralelo? (058, 059, 055) | Recomendada: renumerar al construir a un número mayor que cualquiera ya aplicado (058 → V74; 059 y 055 toman la siguiente libre al empezar) y mezclar la 045 (V73) antes que la 058; no activar `outOfOrder` de Flyway. Ver la nota de la reserva de migraciones. | **Tomada (2026-12-04): la recomendada** | 058 |
| D51 | ¿Cómo queda el estado de un CZ "bajo pedido" en el reabastecimiento? (058-B) | Recomendada: (a) no se proyecta por consumo: `PEDIR_YA` solo bajo el mínimo (pide hasta el mínimo), si no `OK` con "comprar bajo pedido"; así no entra en el aviso diario ni sale urgente en el tablero. Alternativas: (b) conservar el estado por consumo y cambiar solo la cantidad (urgente con cantidad 0); (c) estado nuevo `BAJO_PEDIDO` (toca resumen, tablero, catálogo y front). | Tomada (2026-12-04): la recomendada: (a) | 058 |
| D52 | ¿Cómo se siembran 12 meses de historia en la demo? (058-B) | Recomendada: (a) crear por la API y, con `--historia`, mover solo las fechas hacia atrás por `UPDATE` en la base de Docker de la demo (sin insertar filas ni tocar cantidades). Alternativas: (b) insertar órdenes y movimientos por SQL (el stock puede no cuadrar); (c) sin historia, ABC-XYZ solo en pruebas de integración. | Tomada (2026-12-04): la recomendada: (a) | 058 |
| D53 | ¿Cómo tiene la demo al menos 3 órdenes por producto en 12 meses, para que Kraljic no salga todo provisional? (058-B) | Recomendada: (a) `sembrar_demo.py --historia` crea por la API 2 o 3 proveedores más (uno solo en Eléctrico, tres en Construcción y Herramientas), un contrato por proveedor con precios pactados y, por cada producto de la demo, 3 a 5 órdenes directas desde solicitudes aprobadas, con recepción total (sube el stock por `movimiento_inventario`) y evaluación; después los `UPDATE` de D52 (a) reparten esas órdenes, recepciones, evaluaciones y sus entradas en las 52 semanas. Con cantidades y `sin_sustituto`/plazo elegidos para que salgan los cuatro cuadrantes. Alternativas: (b) el ciclo completo por RFQ (solicitud, RFQ, cotización del proveedor en el portal, análisis, adjudicación, orden, recepción): más fiel pero mucho más largo y frágil (cuenta y MFA del proveedor, IA apagada); (c) dejar Kraljic provisional en la demo (solo ABC-XYZ se ve con datos) y revisar los cuatro cuadrantes solo con `ClasificacionIntegracionTest`; se cambia el último criterio de la entrega B. | **Tomada (2026-12-04): la recomendada** | 058 |
| D54 | ¿Qué puede hacer el administrador de la empresa con las sedes? (060) | Opciones: (a) la consola crea sedes físicas dentro de un cupo de "sedes contratadas"; (b) la consola fija el cupo y el administrador crea dentro de él; (c) sede = una empresa más del grupo del cliente (035). | **Tomada (2026-12-10): (c).** Cada sede es negocio y precio aparte y la abre el dueño del software ("Agregar sede" = empresa nueva vinculada al grupo del cliente; si no tiene grupo, se crea con su super administrador en el mismo paso). El dueño de la ferretería entra a todas con un solo login (super administrador del grupo, `/grupo/ingreso`) y en cada una actúa como Dueño; tablero y traslados del grupo (035). Cada empleado solo ve su sede. Cada sede con su suscripción (061). Sin cupo de sedes; el administrador ya no crea sedes físicas; el NIT solo se repite dentro de un grupo. _Cambiada por la 065 (D71, D73): el dueño es la cuenta de grupo y entra por `/ingreso`; ya no hay `/grupo/ingreso` ni super administrador aparte._ | 060 |
| D55 | ¿Cómo se confirma el correo del administrador al crear la empresa? (060) | Recomendada: (a) escribirlo dos veces (como la clave) y validarlo también en el servidor; la verificación por enlace llega con el correo real (055). Alternativa: (b) enlace de verificación ya (hoy el correo es simulado y nadie lo recibe). | **Tomada (2026-12-10): (a)** | 060 |
| D56 | ¿Qué estado tiene la empresa durante los 4 días de gracia? (061) | Recomendada: (a) sigue ACTIVA (o en PRUEBA) y trabaja normal, con aviso diario y franja solo para el Dueño; MOROSA queda como acción manual. Alternativa: (b) pasa a MOROSA (solo lectura) el día del vencimiento. | **Tomada (2026-12-10): (a)** | 061 |
| D57 | ¿Desde qué día cuenta un pago recibido? (061) | Recomendada: (a) continuo desde el vencimiento actual (al día, en prueba o en gracia); desde el día del pago si estaba suspendida por falta de pago; desde el inicio del periodo si no tenía vencimiento. Alternativas: (b) siempre desde el vencimiento (cobra los días suspendidos); (c) siempre desde el día del pago. | **Tomada (2026-12-10): (a)** | 061 |
| D58 | ¿Quién cambia la razón social y el NIT? (062, choca con la 060) | Recomendada: (a) solo la consola de la plataforma; el administrador los ve y edita el resto del perfil (nombre comercial, logo, dirección, teléfonos, horarios, pie). Alternativas: (b) los dos, con auditoría; (c) solo el administrador. | **Tomada (2026-12-10): (a)** | 062 |
| D59 | ¿Qué es "anexar productos a una bodega"? (062) | Recomendada: (a) sin tabla nueva: los productos de la bodega son los que tienen existencia en ella y se anexan con movimientos en lote (traslado desde otra bodega o existencia inicial), todo o nada. Alternativa: (b) además una tabla `bodega_producto` para asignar productos sin existencia (con ubicación). | **Tomada (2026-12-10): (a)** | 062 |
| D60 | ¿Pesos iniciales para calificar proveedores y cómo se guardan? (059) | Recomendada: (a) tabla nueva versionada por empresa y cuadrante, sembrada y editable: puntualidad/cantidad/calidad/precio/respuesta/incidencias = estratégico 25/15/25/10/15/10, cuello de botella 30/25/20/5/10/10, apalancado 15/15/15/35/10/10, rutinario 20/20/10/20/15/15. Alternativas: (b) los mismos valores fijos en el código; (c) reutilizar `config_pesos_evaluacion` (choca: una sola versión activa por empresa). | **Tomada (2026-12-11): (a)** | 059 |
| D61 | ¿Puntaje mínimo de un proveedor? (059) | Recomendada: (a) 70 por empresa, editable de 0 a 100 con permiso y auditado; el periodo guarda el mínimo con que se juzgó. Alternativas: (b) 70 fijo; (c) un mínimo por cuadrante. | **Tomada (2026-12-11): (a)** | 059 |
| D62 | ¿Qué es un periodo para el mínimo y "en observación"? (059) | Recomendada: (a) mes calendario; solo cuentan los meses con evaluaciones nuevas y "dos seguidos" son los dos últimos meses evaluados. Alternativas: (b) la frecuencia del calendario de cada cuadrante (mes, trimestre, semestre); (c) mes calendario y un mes sin evaluaciones rompe la racha. | **Tomada (2026-12-11): (a)** | 059 |
| D63 | ¿Cómo se marca el centro "General" como protegido? (063) | Recomendada: (a) columna `centro_costo.sistema` (booleano); el único `(empresa_id, codigo)` ya impide dos `GEN`. Alternativas: (b) por el código `GEN`, sin columna; (c) `empresa.centro_costo_general_id`. | **Tomada (2026-12-16): (a)** | 063 |
| D64 | ¿Qué pasa si una empresa ya tiene un centro con código `GEN`? (063) | Recomendada: (a) ese es su General: se marca del sistema, se reactiva y conserva su nombre. Alternativas: (b) renombrarlo a `GEN-ANT` y crear uno nuevo; (c) crear General con otro código. | **Tomada (2026-12-16): (a)** | 063 |
| D65 | ¿A qué usuarios existentes les asigna General la V80? (063) | Recomendada: (a) solo a los internos sin centro que pueden solicitar (`SOLICITUD_GESTIONAR` por rol o sumado a mano, no quitado a mano), activos o no. Alternativa: (b) a todos los internos sin centro. | **Tomada (2026-12-16): (a)** | 063 |
| D66 | ¿Qué pasa con el centro de un usuario que no puede solicitar? (063) | Recomendada: (a) al guardarlo desde Usuarios queda sin centro (lo que no se muestra no se guarda; queda en la auditoría). Alternativa: (b) se conserva oculto. | **Tomada (2026-12-16): (a)** | 063 |
| D67 | ¿Quién puede solicitar y cuándo se asigna General fuera de Usuarios? (063) | Recomendada: (a) permisos efectivos (rol + sumado − quitado) y también al sumar el permiso a mano, al dárselo a un rol propio y al vincular al super administrador del grupo (nunca borra). Alternativa: (b) solo por los roles al crear y editar el usuario. | **Tomada (2026-12-16): (a)** _Con la 065, "super administrador del grupo" es el dueño._ | 063 |
| D68 | ¿Segundo factor del dueño? (065) | Recomendada: (a) la misma variable de los administradores (`MFA_ADMIN_OBLIGATORIO`): obligatorio en producción, apagado en el Docker local, voluntario si está apagada. Alternativas: (b) siempre obligatorio (como hoy el super administrador); (c) nunca ("solo el dueño del software tiene dos pasos"). | **Tomada (2026-12-18): (a)** | 065 |
| D69 | ¿Puede haber más de un dueño? (065) | Recomendada: (a) sí, solo agregado desde la consola (Grupos › Agregar dueño, para socios), vinculado a todas las sedes. Alternativa: (b) uno solo por grupo. | **Tomada (2026-12-18): (a)** | 065 |
| D70 | ¿Quién queda de dueño en las empresas que ya existen? (065) | Recomendada: (a) en empresas sin grupo, el `ADMIN_SISTEMA` activo más antiguo pasa a ser el dueño (con su misma clave) y los demás siguen como administradores; en grupos con super administrador activo, ese es el dueño de todas sus sedes y los administradores de cada sede siguen como administradores; sin candidato no se inventa dueño (la consola lo agrega). Alternativa: (b) no migrar: la consola asigna cada dueño a mano. | **Tomada (2026-12-18): (a)** | 065 |
| D71 | ¿Cómo se guarda la cuenta del dueño? (065) | Recomendada: (a) el dueño es la cuenta de grupo (`usuario_grupo`) con su usuario interno vinculado en cada sede, y toda empresa nace con su propio grupo. Alternativas: (b) usuario normal marcado como dueño, convertido en cuenta de grupo al abrir la segunda sede; (c) tabla nueva de identidades globales. | **Tomada (2026-12-18): (a)** | 065 |
| D72 | ¿Las excepciones de "el Dueño" (D23, D24, D30, D35, D36 y el aviso de vencimiento de la 061) siguen para todo `ADMIN_SISTEMA`? (065) | Recomendada: (a) valen solo para el dueño; los administradores siguen la segregación como cualquier aprobador. Alternativa: (b) siguen para todo `ADMIN_SISTEMA`, como hoy. | **Tomada (2026-12-18): (a)** | 065 |
| D73 | ¿Qué pasa con `/grupo/ingreso` y la zona `/grupo`? (065) | Recomendada: (a) se retiran: una sola puerta (`/ingreso`), "Cambiar de sede" con la sesión de empresa y el tablero del grupo dentro de la app. Alternativa: (b) se conservan como segunda puerta. | **Tomada (2026-12-18): (a)** | 065 |
| D74 | ¿Qué pasa con una sede que se quita de su grupo? (065) | Recomendada: (a) pasa a un grupo propio nuevo, sin dueño, y la consola le agrega uno. Alternativa: (b) no se deja quitar de un grupo con dueño; primero se desvincula a mano. | **Tomada (2026-12-18): (a)** | 065 |

Una decisión **Recomendada** pasa a **Tomada** cuando la aprueba el equipo; se anota aquí antes de aprobar la spec.

## Reserva de migraciones
Antes de crear una migración, la rama la anota aquí (en su primer commit) para que dos ramas no usen el mismo número.

| Versión | Rama | Qué |
|---|---|---|
| V25 | (en `develop`) | Informe de compras |
| V26 a V30 | (en `develop`, PR #27) | Reabastecimiento, inventario por sede, pedidos internos, precios de venta (V29), catálogos de proveedores |
| V31 | `feature/ventas-catalogo` | Completar la spec 001: módulos, roles y precio vigente único |
| V32 | `feature/ventas-clientes` | Clientes y consumidor final (spec 002) |
| V33 | `feature/caja-turnos` | Cajas, turnos, libro de caja, PIN y autorizaciones (spec 003) |
| V34 | `feature/ventas-pos` | La venta: venta, líneas, pagos, pedido de venta, límite de descuento por rol y consecutivo por caja (spec 004) |
| V35 | `feature/ventas-pos` | Anulación y devolución: tipos de movimiento, devoluciones, saldo a favor y bodega de averías (spec 006) |
| V36 | `feature/ventas-pos` | Costo promedio del producto y costo de cada movimiento (spec 008) |
| V37 | `feature/ventas-pos` | Cartera: cuentas por cobrar, abonos, saldo a favor como medio de pago y excepción de crédito (spec 007) |
| V38 | `feature/ventas-reportes` | Cuadre diario automático: `cuadre_diario` (spec 009) |
| V39 | `feature/ventas-endurecimiento` | Umbrales de anulaciones y descuentos por cajero y registro de alertas (spec 010) |
| V40 | `feature/pos-ajustes-rapidos` | Quién, cuándo y por qué se descartó un pedido de venta (spec 016) |
| V41 | `feature/empresa-sedes-simples` | Enlace de Google Maps de la sede, `sede.enlace_mapa` (spec 020) |
| V42 | `feature/mi-turno-movimientos` | Categorías de ingresos y egresos de caja y `movimiento_caja.categoria_id` (spec 021) |
| V43 | `feature/permisos-plantillas-rol` | Catálogo de permisos, roles como plantillas, `rol_permiso` de los 12 roles y `usuario_permiso` (spec 022, Parte A) |
| V44 | `feature/permisos-parte-b` | Clave corta del personal y roles propios por empresa (spec 022, Parte B) |
| V45 | `feature/cierre-por-denominacion` | `turno_caja.conteo_denominaciones`: conteo del efectivo por billete y moneda (spec 023) |
| V46 | `feature/cierre-por-denominacion` | Sin planes: se borran las excepciones de `empresa_modulo` y todas las empresas quedan con todos los módulos (spec 024) |
| V47 | `feature/cierre-por-denominacion` | Caja con permisos: el Dueño opera el turno y cobra, permisos de retiro, gasto e ingreso sin PIN y `caja_usuario` (spec 025) |
| V48 | `feature/cierre-por-denominacion` | El Dueño y el Administrador cotizan el carrito para entrar al Punto de venta (spec 025) |
| V49 | `feature/cierre-por-denominacion` | Producto completo: proveedor y fecha del costo de referencia, NIT de proveedor opcional y evento `STOCK_SOBRE_MAXIMO` (spec 026) |
| V50 | `feature/variantes-producto` | Variantes de producto: `producto.agrupador_id`, `es_agrupador`, `atributos` y `combinacion` (spec 028) |
| V51 | `feature/anular-factura-metodo-pago` | Cambio del método de pago: `venta_pago_cambio`, tipo de caja `AJUSTE_PAGO`, acción `CAMBIAR_PAGO` y permisos de anular de otro turno y cambiar pago (spec 029) |
| V52 | `feature/venta-sin-stock` | Vender sin existencia: `venta_sin_existencia` (faltante pendiente), permiso `VENTA_SIN_EXISTENCIA` y evento de aviso (spec 030) |
| V53 | `feature/domicilios` | Domicilios: `domicilio`, `domicilio_evento`, `producto.es_servicio`, `venta.tipo_servicio`, medio `CONTRAENTREGA`, caja `COBRO_DOMICILIO` y permisos (spec 032) |
| V54 | `feature/proveedor-sin-perfil` | Proveedor sin perfil: `enlace_cotizacion` y usuarios PROVEEDOR desactivados (spec 031) |
| V55 | `fix/ajustes-prueba-usuarios` | Solicitud a proveedores: `solicitud_compra.modo_proveedor`, `solicitud_proveedor` y permiso `SOLICITUD_EXCEPCION` (spec 033) |
| V56 | `feature/reportes-ventas-ampliados` | Permiso `REPORTE_MARGEN` para Dueño, Administrador y Contador/Auditor (spec 034) |
| V57 | `feature/sedes-super-admin` | Grupo de empresas: `grupo_empresa`, `usuario_grupo`, vínculos, traslados entre empresas, permisos y tipos de movimiento (spec 035) |
| V58 | `feature/ingreso-sin-codigo` | Correo único en todo el sistema para usuarios de empresa (spec 037) |
| V59 | `fix/pedidos-internos-dueno` | El Dueño (ADMIN_SISTEMA) atiende pedidos internos: `PEDIDO_INTERNO_GESTIONAR` |
| V60 | `feature/pedido-crear-solicitud` | Pedido interno ligado a su solicitud de compra (spec 038) |
| V61 | `feature/pedido-crear-solicitud` | Compras y el Dueño gestionan y cancelan solicitudes (spec 038) |
| V62 | `feature/pedido-varios-productos` | Líneas del pedido interno (spec 039) |
| V63 | `feature/tablero-nuevo` | Meta de ventas diaria de la empresa (spec 040) |
| V64 | `fix/dueno-productos` | El Dueño (ADMIN_SISTEMA) tiene todos los permisos del catálogo (D25); el Administrador suma `PRODUCTO_GESTIONAR` |
| V65 | `feature/cerrar-cualquier-turno` | Permiso `TURNO_OPERAR_AJENO` para ADMIN_SISTEMA (D29) y columna `turno.cerrado_por_usuario_id` (048) |
| V66 | `feature/cotizaciones-avisos` | Registro de avisos al proveedor `aviso_proveedor` (spec 051) |
| V67 | `feature/presentaciones` | Presentaciones por producto y `presentacion_id` en las líneas de venta y pedido (spec 045) |
| V68 | `feature/eliminar-sin-perder-historial` | Borrado lógico de producto y proveedor: `eliminado_en`, `eliminado_por` (046, D28) |
| ~~V69~~ | `feature/reunion-4` | Medio y canal `WHATSAPP` en avisos y notificaciones, error del envío (spec 055). **Ya no sirve (D50):** la V70 está aplicada, así que la 055 toma el siguiente número libre al construirse |
| V70 | `spec/compras-estrategicas` (usada, #91) | Metas de compras y aviso de entrega atrasada (spec 057) |
| ~~V71~~ | — | Era la propuesta de la 058; pasa a la V74 (D50). No usar |
| ~~V72~~ | — | Era la propuesta de la 059; toma el siguiente número libre al empezar (D50). No usar |
| V73 | `feature/presentaciones-compra` | Foto de la presentación (`presentacion_id`, `presentacion_nombre`, `presentacion_unidades`) en `solicitud_compra_linea`, `rfq_linea` y `orden_compra_linea` (spec 045, segunda parte, D45) |
| V74 | `feature/clasificacion-productos` (usada, #93) | Clasificación de productos: `clasificacion_producto`, umbrales en `empresa`, `producto.sin_sustituto`, permisos `KRALJIC_*` y evento `FUENTE_UNICA` (spec 058, entrega A) |
| V75 | `feature/plataforma-empresas` (usada, #97) | Datos de contacto de la empresa (nombre comercial, correos, teléfono, subdominio único), `empresa.nit` deja de ser único en la base (se repite solo dentro de un grupo, regla en Java, D54 = c), sede principal donde falte, fechas de la suscripción (`inicio_periodo`, `dias_prueba`, `vence_en`) y nombre del permiso `SEDE_GESTIONAR`. Sin cupo de sedes (spec 060) |
| V76 | `feature/suscripcion-pagos` (usada, #98) | `pago_suscripcion`, `aviso_suscripcion` y `suscripcion.suspension_automatica` (spec 061) |
| V77 | `feature/bodegas-perfil-comercial` (usada, #99, mezclada en a146b3f) | Perfil comercial en `empresa` (logo, teléfonos, horario, pie de factura) (spec 062, entrega B; D59 = a: sin tabla nueva) |
| V78 | `feature/proveedores-por-cuadrante` (usada, #100, mezclada en ccf26ce) | Proveedores por cuadrante: `pesos_calificacion_proveedor`, `empresa.puntaje_minimo_proveedor`, cuadrante y versión en `evaluacion_proveedor`, marca en observación y percepción en `proveedor`, `periodo_proveedor`, `plan_mejora_proveedor`, `revision_proveedor`, precios internos en `rfq_linea`, autorización en `rfq_proveedor`, `checklist_negociacion`, `rfq_checklist`, permisos y eventos (spec 059) |
| V79 | `fix/pago-suscripcion-meses` (reservada 2026-12-16) | Pagos de suscripción: el CHECK de `meses` pasa de 1-12 a 1-120 (pagos adelantados de hasta 10 años; ajuste de la 061) |
| V80 | `spec/centro-costo-general` (reservada 2026-12-16; construcción en `feature/centro-costo-general`) | Centro de costo "General": `centro_costo.sistema`, un `GEN` del sistema por empresa (adopta el existente) y asignación a los usuarios que pueden solicitar sin centro (spec 063) |
| V81 | `spec/un-solo-dueno` (reservada 2026-12-18; construcción en `feature/un-solo-dueno`) | Un solo dueño (spec 065, solo datos): grupo propio para cada empresa sin grupo; el `ADMIN_SISTEMA` activo más antiguo pasa a cuenta de dueño (`usuario_grupo`) y su usuario queda como interno vinculado; se detiene ante un correo en conflicto (D70) |
| V82 en adelante | libre | **V82 en adelante libre.** Se reserva al empezar cada spec (la 055 toma la siguiente libre, D50) |

**Migraciones fuera de orden (D50, tomada 2026-12-04).** Flyway corre sin `outOfOrder`: si una base ya aplicó la
V*n*, una migración con número menor que llegue después hace fallar el arranque ("Detected resolved migration not
applied to database"). Por eso un número reservado que quede por debajo de uno ya mezclado o aplicado en cualquier
base (incluida la de Docker de alguien) se renumera al construir, y las ramas con migración se mezclan en el orden de
su número. No se recomienda `outOfOrder: true`: una base nueva y una vieja aplicarían las migraciones en orden distinto
(si dos tocan lo mismo, el esquema final depende de la base), tapa errores de numeración y habría que activarlo en
todos los perfiles (local, test, prod) y dejarlo así para siempre.

**Numeración propuesta en los planes 018 a 035 (no es reserva):** V41 (020), V42 (021), V43 y V44 (022), V45 (023),
V46 (025), V47 (026), V48 (028), V49 (029), V50 (030), V51 (031), V52 (032), V53 (033), V54 (035). Las specs 018, 019,
024, 027 y 034 no llevan migración. Cada rama reserva su número en esta tabla en su primer commit; si otra rama ya lo tomó,
usa el siguiente libre y corrige su plan.

## Riesgos generales

| Riesgo | Cómo se mitiga | Spec |
|---|---|---|
| El POS debe ser muy rápido | Búsqueda indexada por código y código de barras; el carrito vive en la pantalla y solo hay una petición al cobrar. | 004, 005 |
| Sin internet no se puede vender | Fuera de estas specs. Se documenta como limitación; un modo sin conexión sería una spec aparte. | — |
| Bloqueos de la base con muchas cajas | Bloqueo solo de las filas de stock de la venta, en orden de id, y transacciones cortas. | 004 |
| La DIAN cambia el esquema de facturación | El modelo de venta ya guarda base, impuesto por línea y datos del cliente; la factura será una capa encima. | futuro |
| Dos ramas construyen lo mismo o usan la misma migración | Una spec, una rama y una persona responsable; migración reservada en esta página. | todas |
