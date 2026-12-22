# Ferrexia (antes Supply-Core) — Progreso

> **Última actualización: 2026-12-22.** El proyecto sigue en el repositorio `DiegoA-01/Ferrexia` (Supply-Core quedó
> como histórico). Estado: **specs 000 a 041, 043 a 054, 056, 058 (A y B, falta T14), 059 y 060 a 065 mezcladas en
> `develop`** (`4751187`, PR #114); la 057 está a medias (V70, cierre de Martin sin PR). **PR abiertos: solo
> Dependabot #115 (Spring Boot 4.2.1) y #116 (springdoc 3.3.0).** La 064 (Grupos de la consola) y la 065 (un solo dueño
> para todas las sedes, V81) quedaron mezcladas con el CI en verde, e2e incluido. Falta la revisión en Docker con la
> sesión de la persona: **065 T18, 064 T7, 063 T9** y las de 035, 059, 060, 061 y 062.
> **Por aprobar: 055** (D34, va de última con la V82 o la siguiente libre). Migraciones: V1 a V81 sin V69, V71 ni V72
> (inservibles por D50); la base de Docker local ya está en la V81; **próxima libre V82**. Pruebas: backend 1678 en
> verde con `verify` y doclint; frontend 766 en verde.
> **Manda la sección 11.** Las secciones 0 a 10 se dejan como historia.

> Estado al 2026-11-19 (historia): **Ventas y Caja en construcción por specs: hechas la 000 (CI), 001 (catálogo de venta), 002 (clientes) y 003 (cajas y turnos); sigue la 004, la venta (ver sección 7)**. Antes: frontend completo (fases 0 a 8), stack de Docker e informe de compras para el dueño (V25). Antes: **pasos 0 a 18, 18-a a 18-d, SaaS fase 2 y SaaS fase 3 completos + 11-bis (despachos) + giro a SaaS multiempresa: seguridad de sesión (V16), aislamiento por empresa (V17), recepción con calidad (V18), factura con cruce de tres vías (V19) y presupuesto por centro de costo (V20), contratos con orden directa (V21), delegación con SLA de aprobación (V22), reorden sugerida con carga masiva por Excel (sin migración), consola de plataforma con planes y módulos (V23), seguridad restante de SaaS 3: sesiones que se cortan, recuperación de clave y MFA de administradores (V24), exportación a Excel y PDF con archivos legibles, y cruce de totales de la IA con Gemini como proveedor de lectura (sin migración)**.
> **796 pruebas del backend en verde** (1 omitida: la prueba en vivo contra Gemini), Javadoc sin advertencias (`doclint=all`), 33 migraciones Flyway (próxima V34); **166 pruebas del frontend** (Vitest, 29 archivos). CI con GitHub Actions en cada PR (spec 000), con la zona horaria de Bogotá. Specs de ventas en `agents/specs/`: 000 a 003 hechas. Al 2026-11-17 eran 714 pruebas del backend y 24 migraciones.
> Detalle vivo para Claude: `.claude/skills/supply-core/references/estado.md`, `plan-backend.md` y `saas.md`. Reglas no negociables: `CLAUDE.md`.

---

## 0. Resumen: en qué vamos

**Hecho (backend, pasos 0–17-bis + 11-bis).** El ciclo de compra funciona de punta a punta, incluida la entrada de mercancía, la factura del proveedor y el pago final:

necesidad → solicitud → aprobación → RFQ → cotizaciones (formulario o archivo leído con IA) → análisis y ranking → adjudicación → orden de compra → anticipo (con tope) → el proveedor acepta, prepara y despacha → **recepción** (rechazos con motivo, excedente en revisión, solo lo aceptado sube el stock) → **factura del proveedor cruzada con lo recibido** → **pago final contra factura** → cierre con evaluación del proveedor.

Además: usuarios y roles, proveedores, inventario con kardex, documentos, notificaciones, auditoría y despachos de salida.

**Giro a SaaS multiempresa (decidido el 2026-10-23).** El software pasa de «una empresa» a vender el uso a varias empresas (ferretería, eléctricos…), cada una con sus datos aislados, sus usuarios y sus roles; el dueño del software activa a cada empresa y sus módulos. Ya está hecho el aislamiento por empresa y la seguridad de sesión; falta la consola del dueño (fase 2), planes y módulos, el cobro de la suscripción y la operación (fases 3 a 5).

**Estamos en:** paso 19, cierre del backend. SaaS fase 3 (2026-11-10, V24): el JWT lleva una versión de sesión que sube al cambiar la clave o desactivar al usuario (sus sesiones se cortan en la siguiente petición y se revocan sus refresh tokens), recuperación de contraseña con token de un solo uso por correo, MFA TOTP obligatorio para ADMIN_SISTEMA y voluntario para los demás, cabeceras de seguridad, Dependabot y el script de dos usuarios MySQL. La fase 2, consola de plataforma, planes, módulos y `@RequiereModulo`, quedó hecha el 2026-10-28 con la migración V23. Del paso 19 ya están hechos el cruce de totales de la IA y Gemini (2026-11-16); lo que falta está en la sección 5, que sirve para retomar tras una compactación.

**Falta del backend:**

| Paso | Qué es | Con qué se conecta |
|---|---|---|
| 18 | **Reportes y tableros** (UC-15): gasto, inventario y desempeño de proveedores, con filtros por fecha, categoría y proveedor; solo lectura. Incluye estado de cuenta por proveedor (comprado, pagado, saldo) | Todas las tablas anteriores |
| 18-a a 18-d | **Compras avanzadas**: presupuesto por centro de costo, contratos y precios pactados, delegación de aprobación y SLA, reorden sugerida; carga masiva por Excel de productos y precios | Solicitud, RFQ, orden, inventario |
| SaaS 2 ✅ | **Consola de plataforma**: `usuario_plataforma` con MFA, alta de empresa, planes, módulos, `@RequiereModulo`, suspender y reactivar | Todo |
| SaaS 3 ✅ | **Seguridad restante**: MFA de administradores, recuperación de clave, revocar sesiones al cambiar clave o desactivar usuario, cabeceras seguras, Dependabot y script de dos usuarios MySQL (`backend/sql/permisos.sql`, pendiente de aplicar y probar en el ambiente real) | Seguridad |
| 19 | **Cierre del backend**: prueba de punta a punta con varias empresas, revisión de seguridad, Swagger completo, cruce de totales de la IA, permisos de BD con dos usuarios, limpieza de pendientes técnicos y commit | Todo |

**Después del backend:**
1. **Frontend en Angular** (`frontend/`): pantallas por rol que consumen esta API (login con código de empresa, bandejas de aprobación, RFQ, recepción, facturas, portal del proveedor, inventario, reportes, consola de plataforma). Boceto de las pantallas ya mostrado en la sesión del 2026-10-23 (panel de la empresa con módulos bloqueados según el plan, y consola del dueño con empresas y módulos).
2. **SaaS 4**: cobro de la suscripción con pasarela (Wompi, Mercado Pago o Stripe) en sandbox, estados de mora, límites por plan, métricas de uso.
3. **SaaS 5**: Docker Compose, CI/CD, entornos, logs con `empresa_id`, onboarding de una empresa en minutos.
4. **Prueba con IA real con cotizaciones de verdad**: Gemini ya se probó en vivo con un PDF de ejemplo (2026-11-16); falta con documentos reales (Gemini, Ollama o Claude).
5. **Fases futuras**: factura electrónica DIAN (mediante proveedor tecnológico), multimoneda con tasa congelada en el análisis, recepción móvil sin conexión (PWA), exportar la compra validada a la contabilidad (CSV, luego API), importar ventas del POS por CSV.

**Cómo termina:** el proyecto está completo cuando una compra recorre todo el ciclo desde la interfaz —desde que alguien la pide hasta que la mercancía entra al inventario, la factura se cruza, el pago queda registrado y el proveedor queda evaluado—, para varias empresas a la vez sin que una vea a la otra, cada paso queda auditado, las pruebas pasan y la sustentación se apoya en la guía `docs/Supply-Core-por-dentro.pdf` y en `docs/Supply-Core-SaaS-Plan-v1.1.pdf`.

---

## 1. Pasos completados

| Paso | Módulo | Qué quedó funcionando |
|---|---|---|
| 0 | `common/`, `config/` | Excepciones con código HTTP (409 negocio, 404, 401, 403, 400, 429), `GlobalExceptionHandler`, `ErrorResponse`, `PageResponse`, consecutivos (`SOL-000001`, ahora por empresa), CORS, Swagger |
| 1 | `security/` | Login (UC-01) con JWT HS256 (jjwt 0.13.0), filtro propio, `@RequiereRol`, `@UsuarioInterno`, BCrypt 12 — **sin Spring Security** |
| 2 | `usuario/` | CRUD de usuarios, perfil propio, roles; validaciones en los requests |
| 3 | `auditoria/` | Registro de acciones sensibles (éxito y fallo, con IP) + consulta UC-16, siempre filtrada por la empresa del usuario |
| 4 | `empresa/` | Datos de la empresa (cada una edita la suya), sedes, centros de costo, políticas de aprobación por rango de monto; configuración de tope de anticipo y tolerancia de factura |
| 5 | `catalogo/` | Categorías (por empresa), unidades de medida con magnitud y conversión (globales) |
| 6 | `inventario/` | Productos (UC-02), bodegas, stock por bodega, movimientos y kardex (UC-03) |
| 7 | `documento/` | Subida y descarga de archivos fuera de la BD con reglas de acceso por entidad |
| 8 | `notificacion/` | Bandeja interna + correo (hoy simulado en log), canales configurables por evento y por empresa; avisos de proveedor pendiente y stock bajo mínimo |
| 9 | `proveedor/` | Autorregistro público (por código de empresa) → PENDIENTE → ADMIN_COMPRAS habilita / rechaza / suspende; portal; edición de perfil; filtro por categoría; evaluación UC-14 con `score_actual` |
| 10 | `compra/solicitud/` | Solicitudes de compra (UC-04) con monto estimado y aprobación por política (UC-05): devolver, rechazar, segregación de funciones |
| 11 | `compra/rfq/` | RFQ desde solicitud aprobada (UC-06): invitación automática por categoría con alertas, abrir/cerrar/cancelar, cierre automático por fecha límite (recorre cada empresa), vista del proveedor invitado |
| 11-bis | `despacho/` | Remisión de salida (lo que se vende o entrega): varias líneas, confirmar descuenta el stock todo o nada, anular lo devuelve. Sin precios ni facturación |
| 12 | `compra/cotizacion/` | El proveedor cotiza (UC-07) por formulario o archivo; Java calcula montos y precio normalizado; sobre cerrado hasta que la RFQ cierre |
| 13 | `ia/` + `compra/analisis/` | Lectura de cotizaciones por archivo con IA (ninguna / Ollama local / Claude) con confianza por dato y revisión humana; motor de comparación en Java con pesos versionados, alertas y ranking publicable |
| 14 | `compra/adjudicacion/` | Adjudicación (UC-09) sobre el análisis publicado, justificación si no sigue la recomendación, aprobación por política con segregación; marca ganadora y cierra RFQ/solicitud como ADJUDICADA |
| 15 | `compra/orden/` | Orden de compra (UC-10) inmutable con versiones, en la unidad del inventario; flujo del proveedor (UC-12): aceptar, rechazar, preparar, despachar con evidencia. `EstadoOrden`: RECIBIDA_PARCIAL → CERRADA permitido (cierre con faltante) |
| 16 | `pago/` | Pagos de la orden (UC-11) desde que se emite, comprobante (si falta, evidencia pendiente), anulación con motivo, segregación de funciones; el proveedor ve lo pagado y el saldo. Desde el 17-bis cada pago tiene tipo (ANTICIPO o PAGO_FINAL) |
| 16-S | `security/` (sesión, SaaS) | JWT de 15 min + refresh token de un solo uso con rotación y detección de reuso; bloqueo de cuenta a los 5 fallos; límite de 20 peticiones por minuto por IP a login, refresh y registro; `logout` y `logout-todo`; rol CAJERO (V16) |
| 16-T | `common/tenant/` (SaaS fase 1) | Aislamiento por empresa con `@TenantId` en 22 entidades, `empresa` dentro del JWT, login con código de empresa, correo único por empresa, registro público por código, jobs y `@Async` por empresa, consecutivos por empresa; 15 pruebas de fuga (V17) |
| 17 | `recepcion/` | Recepción de mercancía (UC-13): varias entregas, rechazo con motivo obligatorio, excedente en revisión (compras acepta o devuelve), solo lo aceptado sube el stock, costo de referencia = último precio de la orden, cierre (con motivo si hay faltante) que evalúa al proveedor. `@TenantId` y prueba de fuga (V18) |
| 17-bis | `factura/` + `pago/` | Factura del proveedor y cruce de tres vías con tolerancia configurable por empresa (% o monto fijo); pago con tipo: anticipo con tope y pago final contra factura que cuadre, que descuenta los anticipos; aprobación por compras con segregación. `@TenantId` y prueba de fuga (V19) |
| 18 | `reporte/` | Reportes de solo lectura (UC-15): gasto por proveedor, categoría y mes; inventario con valor y alerta de mínimo; ranking de proveedores; estado de cuenta por proveedor. Consultas agregadas sobre entidades con `@TenantId` (sin migración); Java redondea y totaliza. Prueba de fuga en MySQL real |
| 18-a | `presupuesto/` | Presupuesto por centro de costo y mes (`/api/presupuestos`, ADMIN_COMPRAS lo define; compras, aprobación, administración y auditoría lo consultan). Al enviar una solicitud se suma lo comprometido del mes de su fecha requerida (pendientes, aprobadas, en RFQ, adjudicadas y cerradas) con bloqueo de fila; si lo excede responde 409 `PRESUPUESTO_EXCEDIDO`. Con justificación pasa como excepción por la política de mayor tramo (sin esa política no hay excepción). También bloquea solicitudes duplicadas (409 `SOLICITUD_DUPLICADA`: mismo centro, mismo producto, otra solicitud pendiente o aprobada), con la misma justificación. Todo queda en `SOLICITUD_EXCEPCION`. Sin presupuesto en el mes no hay control. `@TenantId` y prueba de fuga (V20) |
| 18-b | `contrato/` + `compra/orden` | Contratos con proveedores (`/api/contratos`): vigencia, y por producto precio pactado, impuesto y tope de cantidad. Los precios no se editan (se anula y se crea otro); solo se mueve la fecha de fin o se anula. Un proveedor no puede tener dos contratos activos que se crucen para el mismo producto. `GET /api/contratos/ofertas?solicitudId=` valora una solicitud APROBADA contra cada contrato vigente (cubre todo, cabe en el tope, no supera lo aprobado) y solo informa. **Orden directa** `POST /api/ordenes/directa` (COMPRADOR): sin RFQ, al precio pactado, solo si el contrato es activo y vigente hoy, su proveedor sigue HABILITADO, cubre todos los productos de la solicitud, las cantidades caben en lo que queda del tope y el subtotal no supera el monto con que se aprobó la solicitud (y ese monto era completo); quien emite no puede ser el solicitante. La solicitud pasa a ADJUDICADA; cancelar la orden la devuelve a APROBADA y libera el tope. La orden guarda `contrato_id` y `solicitud_id` (sin adjudicación); sus líneas guardan `contrato_precio_id`. Una versión nueva de una orden de contrato solo puede bajar cantidades. `@TenantId` y prueba de fuga (V21) |
| 18-c | `delegacion/` + SLA | **Delegación** (`/api/delegaciones`): quien tiene un rol que aprueba en alguna política activa delega en otro usuario interno activo por fechas; el delegado decide con los roles del delegante (solicitudes y adjudicaciones) y ve esas pendientes en su bandeja. La segregación sigue igual: nadie decide lo que pidió él ni lo que pidió quien le delegó. Cada decisión guarda su `delegacion_id` y la auditoría dice `porDelegacion`. La revoca el delegante o ADMIN_COMPRAS; el vencimiento se calcula con las fechas. **SLA** de solicitudes pendientes: `empresa.sla_aprobacion_horas` (24 por defecto, 0 = sin SLA, editable en `/api/empresa`); `SlaAprobacionJob` (cada 5 min, por empresa) avisa al 80 % al rol aprobador y a sus delegados, y al vencer escala a la política de mayor tramo y avisa al nuevo rol, a sus delegados, al solicitante y, si ya era el nivel más alto, a ADMIN_COMPRAS. Cada paso se hace una vez por envío (`sla_aviso_en`, `escalada_en`; reenviar reinicia). `@TenantId` y prueba de fuga (V22) |
| 18-d | `reorden/` + `inventario` | **Reorden sugerida** (`GET /api/reorden/sugerencias`): para cada producto activo bajo su mínimo, cantidad = máximo − stock total − por recibir de órdenes vivas (pedido menos aceptado; lo rechazado sigue pendiente) − ya pedido en solicitudes pendientes, aprobadas o en RFQ (convertido a la unidad del producto). Sin máximo no se calcula (`sinMaximo`); si lo que viene en camino ya alcanza el máximo, 0 y `yaCubierto`. Como pista muestra el contrato vigente más barato, sin elegir proveedor. `POST /api/reorden/borrador` (SOLICITANTE) crea una solicitud en BORRADOR con esas cantidades: no compra ni aprueba nada y sigue el flujo normal al enviarse. **Carga masiva por Excel** (`POST /api/productos/carga-masiva`, ADMIN_COMPRAS, .xlsx hasta 5 MB y 2.000 filas; `GET /plantilla`): el código identifica el producto, una celda vacía deja el dato como está (un archivo de solo `codigo` y `costo_referencia` actualiza precios), la categoría se crea si no existe, la unidad debe existir y no se cambia si el producto tiene movimientos. Es de todo o nada, con errores por fila (`aplicado=false`), y `soloValidar` revisa sin guardar. Nunca toca el stock. Prueba de fuga con MySQL real |
| SaaS 2 | `plataforma/` + `security` | **Consola del dueño** (`/api/plataforma/**`). `usuario_plataforma` sin empresa, con **MFA obligatorio** (TOTP RFC 6238, compatible con Google Authenticator): `POST /api/plataforma/auth/login` entrega un desafío de 5 min (y, la primera vez, el secreto para vincular la app) y `/auth/mfa` lo canjea por la sesión con el código de 6 dígitos; un código no se acepta dos veces; bloqueo de cuenta y límite de intentos por IP. Su JWT no lleva `emp` y no entra a la API de ninguna empresa, ni el de una empresa a la consola (el `AuthFilter` los separa). **Planes y módulos:** 10 módulos (`Modulos`: INVENTARIO, PROVEEDORES, COMPRAS, RFQ_COTIZACIONES, IA, ORDENES_PAGOS, RECEPCION, DESPACHOS, REPORTES, AUDITORIA) y 3 planes sembrados (BASICO, PROFESIONAL, EMPRESARIAL); se pueden crear planes y cambiar sus módulos. **Alta de empresa** con su administrador inicial y su matriz de pesos, plan, estado inicial (PRUEBA o ACTIVA), cambio de plan y **excepciones de módulo** por empresa (dar o quitar uno aparte del plan). **Suscripción** PRUEBA → ACTIVA → MOROSA (solo lectura) → SUSPENDIDA (sin acceso) → CANCELADA (final): suspender revoca las sesiones renovables y bloquea login y refresh. **`@RequiereModulo`** en 30 controllers (la explicación del ranking es del módulo IA): módulo apagado = 403 `MODULO_NO_CONTRATADO`; el `RolInterceptor` revisa suscripción, módulo y rol en ese orden, con lo recordado 30 s por empresa (`AccesoEmpresaService`, se limpia al instante en la misma instancia). Una empresa sin suscripción no entra. Auditoría global propia (`auditoria_plataforma`, `GET /api/plataforma/auditoria`). La empresa ve lo suyo en `GET /api/empresa/modulos`. Prueba de fuga con MySQL real |

La evaluación UC-14 la dispara el cierre de la recepción (paso 17).

### Migraciones Flyway (`backend/src/main/resources/db/migration/`)
| Versión | Contenido |
|---|---|
| V1 | Esquema completo (46 tablas), corregido respecto al Anexo A del documento |
| V2 | Empresa demo, 9 roles, criterios y pesos de evaluación, unidades base |
| V3 | Tabla `consecutivo` (SOL, RFQ, OC) |
| V4 | `proveedor.estado` (reemplaza `activo`), revisor y motivo; 4 categorías demo |
| V5 | `unidad_medida.magnitud` + `activo`; unidades CAJA24, G, ML, M, CM |
| V6 | `movimiento_inventario.stock_resultante_destino` (traslados) + índices |
| V7 | `config_notificacion`: canales INTERNA/EMAIL de PROVEEDOR_PENDIENTE y STOCK_BAJO_MINIMO |
| V8 | `solicitud_compra`: monto estimado, monto incompleto, política asignada, fecha de envío + eventos de solicitud |
| V9 | `rfq`: fechas de apertura y cierre, índices para el job de cierre y el portal + eventos de RFQ |
| V10 | `despacho` y `despacho_linea`, tipos de movimiento SALIDA_VENTA y ANULACION_DESPACHO, consecutivo DES |
| V11 | `cotizacion_linea`: una línea por producto de la RFQ y CHECKs de valores + evento de cotización recibida |
| V12 | IA y análisis: un procesamiento por cotización, explicación general del ranking, CHECK de confianza, evento de revisión |
| V13 | `adjudicacion`: política que exigió la aprobación, índices y eventos de adjudicación |
| V14 | `orden_compra`: subtotal, impuestos, emisor; IVA por línea; CHECKs, índices y eventos de la orden |
| V15 | `pago`: estado ANULADO con motivo, quién y cuándo; índices y eventos de pago |
| V16 | Seguridad de sesión: tabla `refresh_token` (solo hash SHA-256, familia, usado, revocado), `usuario.intentos_fallidos` y `bloqueado_hasta`, rol CAJERO |
| V17 | Multiempresa: `empresa.codigo_publico` (la sembrada es `demo`); `empresa_id` NOT NULL con FK e índice en 15 tablas (categoría, proveedor, producto, stock, movimiento, rfq, cotización, análisis, adjudicación, orden, pago, evaluación, documento, config y notificación) más `consecutivo`; `auditoria.empresa_id` opcional; únicos por empresa (código de producto, NIT, nombre de categoría, código de centro de costo, consecutivos, versión de orden, evento/canal, **correo de usuario**); `consecutivo` con PK (empresa_id, prefijo). Los datos existentes pasaron a la primera empresa |
| V18 | Recepción con calidad: `recepcion.empresa_id`; `recepcion_linea` con `cantidad_aceptada`, `cantidad_excedente`, `motivo_rechazo` (DANADO, NO_CUMPLE_ESPECIFICACION, VENCIDO, CANTIDAD_ERRADA, OTRO), resolución del excedente, estado EXCEDENTE_DEVUELTO y CHECKs; eventos RECEPCION_REGISTRADA / EXCEDENTE / CERRADA por empresa |
| V19 | Factura y cruce de tres vías: tabla `factura_proveedor` (esperado y diferencia guardados, estados CUADRADA / EN_REVISION / APROBADA / ANULADA, `numero_activo` generado que permite volver a registrar un número anulado, CHECKs); `pago.tipo` (ANTICIPO/PAGO_FINAL, lo anterior quedó como ANTICIPO); `empresa.tope_anticipo_pct` (50), `tolerancia_factura_pct` (1) y `tolerancia_factura_monto` (0); eventos FACTURA_EN_REVISION / DECIDIDA por empresa |
| V20 | Presupuesto por centro de costo: tabla `presupuesto` (centro, año, mes, monto; único por empresa, centro y mes; CHECK de valores); `solicitud_compra.excede_presupuesto` y `justificacion_excepcion` (CHECK: si excede, exige justificación); índice por centro, fecha requerida y estado para sumar lo comprometido |
| V21 | Contratos: `contrato_proveedor` (vigencia, estado ACTIVO/ANULADO, número único por empresa, CHECKs) y `contrato_precio` (precio, impuesto, tope, único por contrato y producto); `orden_compra.adjudicacion_id` pasa a NULL con `contrato_id` y `solicitud_id` y un CHECK que exige adjudicación o contrato más solicitud; `orden_compra_linea.contrato_precio_id` |
| V22 | Delegación y SLA: `delegacion_aprobacion` (delegante, delegado, fechas, ACTIVA/REVOCADA, CHECKs); `aprobacion_solicitud.delegacion_id` y `adjudicacion.delegacion_id`; `empresa.sla_aprobacion_horas` (0 a 720, 24 por defecto); `solicitud_compra.sla_aviso_en` y `escalada_en` con índice; eventos SOLICITUD_SLA_POR_VENCER, SOLICITUD_ESCALADA y DELEGACION_ASIGNADA sembrados por empresa |
| V23 | Plataforma, planes y módulos: `usuario_plataforma` (MFA: secreto, activo y último paso usado; bloqueo), `modulo`, `plan`, `plan_modulo`, `empresa_modulo` (excepciones por empresa), `suscripcion` (una por empresa, estado ENUM), `auditoria_plataforma`; siembra los 10 módulos y los planes BASICO, PROFESIONAL y EMPRESARIAL, y deja a las empresas que ya existen en EMPRESARIAL y ACTIVA |
| V24 | Seguridad fase 3: `usuario.version_sesion` (sube al cambiar la clave o desactivar; el JWT la lleva en el claim `sv`), `usuario.mfa_secreto`, `mfa_activo` y `mfa_ultimo_paso` (TOTP), y tabla `recuperacion_password` (empresa, usuario, hash del token, vencimiento, usado en; único por hash) |
| V25 | Informe de compras y aprobación del dueño: `solicitud_compra.aprueba_dueno` (si quien pide aprueba con el rol de su política, la decide `ADMIN_SISTEMA`) y tabla `informe_compras` (PEDIDO/ENVIADO, periodo, mensaje del pedido, análisis, foto fija en JSON, quién pidió, quién envió y cuándo lo leyó; CHECK de periodo) |
| **Próximo libre** | **V26** |

---

## 2. Archivos principales y su responsabilidad

Todo el código está en `backend/src/main/java/com/proyecto/supply_core/`. Cada módulo tiene `entity/ repository/ dto/ service/ controller/` (+ `enums/`, `validation/` cuando aplica).

### Transversal
| Archivo | Responsabilidad |
|---|---|
| `common/exception/GlobalExceptionHandler` | Traduce todo error a `ErrorResponse {codigo, mensaje, detalles[], timestamp}`: 400 validación, 401, 403, 404, 405, 409 negocio, 413 archivo grande, 415, 429 demasiadas peticiones, 500 |
| `common/exception/*Exception` | `NegocioException` 409 (con código), `NoEncontradoException` 404, `NoAutenticadoException` 401, `AccesoDenegadoException` 403, `ParametroInvalidoException` 400, `DemasiadasPeticionesException` 429 |
| `common/util/Ordenamiento` | Lista blanca de campos ordenables (evita 500 y ordenar por datos sensibles) |
| `common/util/ConsecutivoGenerator` | Consecutivos atómicos por empresa con `INSERT … ON DUPLICATE KEY UPDATE ultimo = LAST_INSERT_ID(ultimo + 1)` (la fila se crea sola) |
| `common/tenant/EmpresaContexto` | Empresa del hilo actual: `requerida()`, `opcional()`, `como(empresa, …)`, `sinEmpresa(…)` (modo raíz), `propagar(tarea)` |
| `common/tenant/EmpresaResolver` | Le entrega la empresa a Hibernate (`@TenantId`); sin empresa ni modo raíz abrir una sesión falla; solo durante el arranque permite modo raíz |
| `common/tenant/EmpresaTaskDecorator` | Las tareas `@Async` heredan la empresa del hilo que las lanzó |
| `config/WebConfig`, `OpenApiConfig`, `SchedulingConfig` | CORS para Angular, interceptor de roles, Swagger con «Authorize», tareas programadas |

### Seguridad y usuarios
| Archivo | Responsabilidad |
|---|---|
| `security/jwt/JwtUtil` | Emite y valida el JWT (emisor `supply-core`, expira en 15 min, claim `emp` obligatorio, reloj inyectable para pruebas) |
| `security/jwt/SesionProperties` | `app.sesion.*`: días del refresh, intentos máximos, minutos de bloqueo, límite por minuto |
| `security/filter/AuthFilter` | Exige `Bearer` en `/api/**`, fija la empresa del JWT como contexto y la limpia al terminar; rutas públicas (`/api/auth/login`, `/api/auth/refresh`) en modo sin empresa; `/api/portal/registro/{codigo}/**` resuelve la empresa por su código |
| `security/filter/RateLimitFilter` | 20 POST por minuto por IP a login, refresh y registro; responde 429 con `Retry-After` (en memoria) |
| `security/interceptor/RolInterceptor` | Aplica `@RequiereRol` (alguno de los roles) y `@UsuarioInterno` (cualquiera menos PROVEEDOR) |
| `security/service/AuthService` | Login por empresa: mismo mensaje y mismo tiempo para correo inexistente, clave errada, cuenta bloqueada o empresa desconocida; bloqueo a los 5 fallos; renovación de sesión que revalida usuario y proveedor; cierre de una o todas las sesiones; audita |
| `security/service/RefreshTokenService` | Emite, rota y revoca refresh tokens (256 bits, solo el hash en BD, un solo uso, revoca toda la sesión si se reutiliza uno); limpieza nocturna |
| `security/context/SesionActual` | Usuario de la petición (con su `empresaId`) desde cualquier Service |
| `usuario/service/UsuarioService` | Alta, edición, activar/desactivar, contraseñas; nunca se queda sin ADMIN_SISTEMA (por empresa) |
| `usuario/validation/*` | `@CorreoUnico`, `@RolesExistentes`, `@ProveedorConsistente`, `ReglasPassword` |
| `usuario/config/DataInitializer` | Crea el admin inicial de la primera empresa si falta (con `ADMIN_PASSWORD`) |

### Negocio
| Archivo | Responsabilidad |
|---|---|
| `auditoria/service/AuditoriaService` | `exito()` se une a la transacción; `fallo()` usa `REQUIRES_NEW`; guarda la empresa (la del contexto o la del usuario) y la consulta filtra por empresa |
| `proveedor/service/ProveedorService` | Registro público, habilitar, rechazar y suspender con transiciones válidas (`EstadoProveedor.puedePasarA`) |
| `empresa/service/EmpresaService` | Cada empresa consulta y edita la suya, incluida la configuración de anticipo y tolerancia |
| `empresa/service/PoliticaAprobacionService` | Rangos `[desde, hasta)` sin superposición; `aplicable(tipo, monto)` para los pasos 10 y 14 |
| `catalogo/service/UnidadMedidaService` | `convertir(cantidad, origen, destino)` solo dentro de la misma magnitud, 4 decimales |
| `inventario/service/MovimientoInventarioService` | **Único** que modifica el stock (ver decisiones); su SQL nativo lleva `empresa_id` |
| `inventario/service/ProductoService` | Catálogo de productos, stock total, alertas bajo mínimo |
| `documento/service/DocumentoService` | Valida, guarda, lista y descarga archivos; delega el acceso a la regla de cada entidad |
| `documento/storage/LocalStorageClient` | Guarda en `backend/almacenamiento/` (detrás de la interfaz `StorageClient`) |
| `proveedor/service/ProveedorReglaDocumentos` | Primera `ReglaAccesoDocumentos` (documentos del proveedor) |
| `notificacion/service/NotificacionService` | `notificar(usuario)` / `notificarRol(rol)` (solo usuarios de la misma empresa): guarda la interna en la transacción y envía el correo después del commit |
| `exportacion/service/ExportacionService` | Exporta stock, kardex y solicitudes a Excel y la orden de compra a PDF reutilizando los Services de cada pantalla (mismos permisos y empresa); tope de 10.000 filas; descarga o correo al usuario de la sesión; audita cada exportación |
| `notificacion/email/EmailClient` | Interfaz de correo; `LogEmailClient` solo escribe en el log (cambiar por SMTP sin tocar los Services) |

### Compras, recepción, factura e IA
| Archivo | Responsabilidad |
|---|---|
| `proveedor/service/EvaluacionProveedorService` | UC-14: `registrar(proveedor, orden, indicadores)` y recálculo de `score_actual`; lo llama el cierre de la recepción |
| `compra/solicitud/service/SolicitudService` | Crear, editar, enviar (monto estimado + política) y cancelar solicitudes |
| `compra/solicitud/service/AprobacionSolicitudService` | Aprobar, rechazar o devolver con segregación de funciones; bandeja del aprobador |
| `compra/rfq/service/RfqService` + `RfqCierreJob` | RFQ desde solicitud aprobada, invitación por categoría, abrir/cerrar/cancelar; el job recorre cada empresa con su propio contexto |
| `compra/cotizacion/service/CotizacionService` | El proveedor cotiza por formulario o archivo; sobre cerrado mientras la RFQ esté abierta |
| `compra/cotizacion/service/CalculadoraCotizacion` | Neto, impuestos, total y precio normalizado (solo Java calcula dinero) |
| `ia/client/IAClient` (+ `SinIAClient`, `OllamaIAClient`, `ClaudeIAClient`) | Lectura de cotizaciones y redacción de explicaciones, elegida por `app.ia.proveedor` |
| `ia/service/ExtraccionService` + `ProcesadorExtraccion` | Lectura asíncrona después del commit (con la empresa del hilo que la lanzó), confianza por dato, confirmación, digitación y reintento |
| `compra/analisis/service/MotorComparacion` | Java puro: puntajes por criterio, score ponderado, ranking y alertas |
| `compra/analisis/service/AnalisisService` / `PesosService` | Generar y publicar el análisis con snapshot de pesos; pesos versionados que suman 100 |
| `compra/adjudicacion/service/AdjudicacionService` | Adjudicar sobre el análisis publicado, aprobación por política, efectos sobre cotizaciones, RFQ y solicitud |
| `compra/orden/service/OrdenCompraService` / `OrdenProveedorService` | Emitir, versionar y cancelar órdenes; aceptar, rechazar, preparar y despachar (proveedor). `bloquear`, `historial` y `exigirTransicion` son públicos para recepción y factura |
| `despacho/service/DespachoService` | Remisión de salida (venta o entrega): confirma todo o nada y anula devolviendo stock |
| `pago/service/PagoService` + `PagoReglaDocumentos` | Registrar, adjuntar comprobante y anular pagos; saldo por orden (todas sus versiones); segregación de funciones; reglas del tipo: anticipo con tope, pago final contra factura |
| `recepcion/service/RecepcionService` | Registrar recepciones (varias por orden), cerrar con evaluación del proveedor y resolver el excedente; sube el stock solo con lo aceptado y actualiza el costo de referencia |
| `recepcion/service/CalculadoraRecepcion` | Java puro: reparte lo recibido en aceptado, excedente y faltante; indicadores de evaluación (puntualidad, cumplimiento, incidencias, calidad) |
| `recepcion/service/RecepcionReglaDocumentos` | Evidencia fotográfica de la recepción (sube almacén o compras; ven internos y el proveedor de la orden) |
| `factura/service/FacturaService` | Registrar factura y cruzarla, volver a cruzar, aprobar (con segregación), anular, adjuntar PDF y `exigirPagable` para el pago final |
| `factura/service/CalculadoraFactura` | Java puro: lo esperado (cantidad aceptada × precio + impuesto por línea) y si el total cuadra dentro de la tolerancia (% o monto fijo) |
| `factura/service/FacturaReglaDocumentos` | PDF de la factura (sube el administrativo; ven internos y el proveedor de la orden) |

### Configuración y pruebas
| Archivo | Responsabilidad |
|---|---|
| `backend/src/main/resources/application.yaml` | Configuración común (sin secretos): JWT de 15 min, `app.sesion.*`, CORS, IA, almacenamiento |
| `application-local.yaml` | Contraseña de MySQL y secretos locales — **en .gitignore** (plantilla: `application-local.example.yaml`) |
| `src/test/resources/application-test.yaml` | Perfil de las pruebas contra MySQL real: base separada `supply_core_test`, Flyway permitido a limpiar, sin admin inicial ni jobs |
| `src/test/.../common/web/WebTestBase` | Base de las pruebas `@WebMvcTest`: token real con `bearer("ROL")` y `bearerProveedor(id)`, repositorios simulados (incluye `EmpresaRepository`) |
| `src/test/.../common/tenant/EmpresaDePrueba` | Extensión JUnit que fija la empresa 1 en el contexto para las pruebas de servicios |
| `src/test/.../common/tenant/AislamientoEmpresasTest` | 36 pruebas de fuga y de extremo a extremo contra MySQL real: dos empresas con los mismos códigos, NIT y correos; repositorios y API completa |
| `.gitignore` (raíz) | Ignora `graphify-out/` |
| `CLAUDE.md` + `.claude/skills/supply-core/` | Contexto del proyecto para Claude (reglas, modelo de datos, estado, SaaS) |
| `docs/Supply-Core-SaaS-Plan-v1.1.pdf` | Arquitectura SaaS, reglas de negocio, seguridad y plan (10 páginas). `Supply-Core-SaaS-Plan.pdf` es la v1.0, desactualizada y borrable |

---

## 3. Decisiones de diseño clave

**Seguridad y sesión**
- JWT propio con jjwt, sin Spring Security (decisión del usuario). Un solo login: el proveedor es un `usuario` con `proveedor_id` y rol PROVEEDOR, y solo entra si su proveedor está HABILITADO.
- **JWT de 15 minutos** más **refresh token opaco de 256 bits, de un solo uso** (7 días). En la BD solo queda el hash. Si se presenta un refresh ya usado o revocado se revoca toda la sesión y se audita `REFRESH_REUTILIZADO`. Al renovar se revalida usuario activo y proveedor habilitado: un usuario desactivado pierde el acceso como máximo en 15 minutos.
- **Bloqueo de cuenta**: 5 fallos seguidos bloquean 15 minutos; bloqueada responde el mismo «Credenciales inválidas» (no revela que el correo existe). `login` y `refrescar` usan `noRollbackFor` para que el contador y la revocación queden guardados.
- **Límite por IP**: 20 POST por minuto a login, refresh y registro (429 con `Retry-After`). Está en memoria: con varias instancias haría falta Redis; detrás de un proxy hay que configurar la IP real.
- Un token sin el claim `emp` (anterior a SaaS) ya no sirve.
- Secretos solo en `application-local.yaml` o en variables de entorno. Si falta `JWT_SECRET`, en desarrollo se genera uno aleatorio.

**Multiempresa (SaaS, fase 1)**
- Una base de datos compartida con `empresa_id` en cada tabla de negocio. El `empresa_id` sale del JWT, nunca del request. Hibernate agrega `empresa_id = ?` a toda consulta y carga por id de las entidades con `@TenantId`, y asigna la empresa al guardar; nadie la escribe ni la filtra a mano.
- Sin empresa en el contexto no se abre una sesión de BD (el modo raíz existe solo para resolver la empresa por código, el refresh y listar empresas en un job; durante el arranque se permite para que Spring Data valide sus consultas).
- Las tablas hijas (líneas, historiales, detalles) heredan la empresa de su padre. `unidad_medida`, `criterio_evaluacion`, `rol` y `permiso` son globales.
- **Login**: `{empresa, correo, password}` con el código público de la empresa. El correo es único por empresa. Una empresa inexistente responde igual que una clave mala.
- **Registro público de proveedores**: `/api/portal/registro/{codigoEmpresa}` (y `/categorias`). El `AuthFilter` resuelve el código y fija la empresa antes de validar el cuerpo, así NIT, correo y categorías se validan dentro de esa empresa. Código desconocido: 404.
- Consecutivos y SQL nativo/JDBC llevan `empresa_id` explícito. El cierre automático de RFQ recorre cada empresa; las tareas `@Async` heredan la empresa.
- Los proveedores son por empresa. Los roles son un catálogo global (incluye CAJERO) que el admin de cada empresa asigna a sus usuarios.
- Reglas SaaS completas (tres niveles de poder, doble permiso módulo + rol, suscripción, habeas data) y plan por fases: `references/saas.md` y reglas 7–11 de `CLAUDE.md`.
- Toda entidad o consulta nueva de negocio debe llevar `@TenantId` y sumar su prueba en `AislamientoEmpresasTest`.

**Datos y reglas**
- El esquema lo maneja solo Flyway (`ddl-auto: none`). Nunca se edita un `V*` ya aplicado.
- Nada se borra: usuarios, productos, sedes, bodegas, categorías y unidades se desactivan; la auditoría, los movimientos y los documentos son `@Immutable`.
- Las validaciones van en los requests, con anotaciones propias y mensajes en español explícitos (no dependen del idioma de la JVM). En el Service quedan solo las reglas que dependen del estado.
- Las FK entre módulos se guardan como `Long` (`usuario.centroCostoId`, `proveedorId`), y su existencia se valida con anotaciones (`@CentroCostoActivo`, `@SedeActiva`...).

**Inventario (regla que no se negocia)**
- El stock solo cambia por `MovimientoInventarioService`: `INSERT … ON DUPLICATE KEY` + `SELECT … FOR UPDATE`. En los traslados se bloquea en orden de id para evitar interbloqueos, y el stock nunca queda negativo. Lo verifiqué con 20 salidas concurrentes sobre un stock de 10: 10 aceptadas y 10 rechazadas.
- Por la API solo se registran SALIDA, AJUSTES (con motivo) y TRASLADO. ENTRADA_COMPRA solo llega desde la recepción. No existe un endpoint para editar el stock.
- Las unidades son inmutables (código, magnitud y factor). La unidad de un producto no cambia si ya tiene movimientos.

**Documentos**
- Los archivos van fuera de la BD; en la BD solo queda la metadata.
- La clave en disco la genera el sistema (`AAAA/MM/<UUID>.ext`): el nombre del usuario nunca forma parte de la ruta, lo que evita `../`.
- El tipo se detecta por extensión **y** por la firma real (magic bytes). Máximo 10 MB.
- Si la transacción se revierte, el archivo se borra. Las descargas salen como adjunto con `nosniff`. No hay borrado.
- Cada módulo define su `ReglaAccesoDocumentos` (proveedor, cotización, orden, pago, recepción, factura); si una entidad no tiene regla, responde 409. Pendiente: guardar los archivos en carpeta por empresa (hoy el acceso ya está aislado por la BD).

**Solicitudes y aprobación**
- Monto estimado = Σ cantidad (convertida a la unidad del producto) × `costo_referencia`. Se calcula al enviar. La recepción mantiene el costo de referencia al día.
- Si algún producto no tiene costo de referencia, se exige la política de mayor tramo (nada pasa sin control). Sin políticas configuradas, la solicitud queda APROBADA directa.
- La política se guarda en la solicitud al enviarla: si después cambia, no afecta las solicitudes ya enviadas.
- Decide solo el rol de esa política y nunca el propio solicitante. La fila se bloquea para que dos aprobadores no decidan a la vez.

**RFQ y cotizaciones**
- Sin invitados explícitos se invita a todos los proveedores HABILITADOS de las categorías; si una categoría no tiene ninguno, se alerta.
- Sobre cerrado: compras ve quién cotizó, pero no los precios ni los archivos hasta que la RFQ cierre.
- Una cotización por proveedor y RFQ; después de enviada no se edita. La RFQ se bloquea al cotizar para no cruzarse con el cierre automático.
- `Rfq.lineas` es un `Set` ordenado: con varios invitados, una `List` se duplicaba al cargarse junto con ellos (bug corregido en el paso 12).

**IA y análisis**
- La IA es intercambiable (ninguna, Ollama local o Claude) y solo lee o redacta; Java interpreta los números y calcula todo el dinero.
- Un dato crítico con confianza menor a 0.80 exige confirmación humana; un renglón ilegible no se inventa. Publicar el análisis se bloquea mientras haya lecturas pendientes.
- La lectura corre en segundo plano después del commit y sin transacción abierta durante la llamada a la IA.
- Cada análisis guarda la versión de pesos que usó; los proveedores sin historial se puntúan neutros (50) con una alerta. Las alertas nunca excluyen ofertas.

**Adjudicación y orden**
- No seguir la recomendación exige justificación; la política ADJUDICACION decide si hace falta aprobación, y nadie aprueba lo que adjudicó.
- La orden va en la unidad del producto (la del inventario) y conserva el neto exacto de la cotización.
- La orden es inmutable: un cambio crea la versión siguiente (mismo consecutivo) y la anterior queda REEMPLAZADA; los precios no cambian.

**Recepción (paso 17)**
- Se recibe una orden DESPACHADA o RECIBIDA_PARCIAL; puede haber varias recepciones. Por línea se informa lo recibido y lo rechazado (motivo obligatorio); Java reparte: **aceptada** = lo bueno hasta completar el pedido (única cantidad que sube el stock), **excedente** = lo bueno que sobra (línea EN_REVISION, no suma stock) y **faltante** = lo que aún falta.
- **Lo rechazado nunca entra al stock**: queda como devolución pendiente al proveedor, con su motivo. No se genera un movimiento de «devolución» porque esa mercancía nunca ingresó (`registrarDevolucionProveedor` queda para mercancía que ya estaba en el stock).
- El excedente lo resuelve COMPRADOR o ADMIN_COMPRAS: aceptar (entra al stock) o devolver (EXCEDENTE_DEVUELTO), con motivo.
- Cada recepción actualiza `producto.costo_referencia` con el último precio de la orden.
- La orden pasa a RECIBIDA_PARCIAL o RECIBIDA_TOTAL. El cierre (ALMACENISTA o ADMIN_COMPRAS) exige que no haya excedente sin resolver; si hay faltante exige motivo (RECIBIDA_PARCIAL → CERRADA); al cerrar se evalúa al proveedor.
- Indicadores UC-14 calculados en Java: puntualidad (pierde 10 puntos por día de atraso), cumplimiento de cantidad, incidencias y calidad; precio y respuesta quedan sin datos todavía.
- Pendiente a decidir: no hay segregación en la recepción (quien emitió la orden también podría recibirla).

**Pagos, factura y cruce de tres vías (pasos 16 y 17-bis)**
- El sistema solo registra lo que ya se pagó por fuera: no hay pasarela ni contabilidad.
- Todo pago tiene tipo. **ANTICIPO**: se paga desde que la orden se emite; la suma de anticipos (todas las versiones) no supera `tope_anticipo_pct` (50 % por defecto) del total vigente. **PAGO_FINAL**: solo con la orden recibida y una factura CUADRADA o APROBADA; no supera lo que falta por pagar de la factura (descuenta los anticipos). En ambos casos la suma de pagos nunca supera el total vigente de la orden, y una versión nueva no puede quedar por debajo de lo ya pagado.
- **Factura**: la registra ADMINISTRATIVO sobre una orden con recepciones. Una factura vigente por orden; número único por proveedor mientras no esté anulada. Java calcula lo esperado (cantidad aceptada × precio de la orden + impuesto por línea) y compara el total: dentro de la tolerancia de la empresa (porcentaje del esperado **o** monto fijo, lo que cubra) queda CUADRADA; si no, EN_REVISION y avisa a compras. Sin nada aceptado nunca cuadra.
- Una factura EN_REVISION la aprueba ADMIN_COMPRAS con motivo; **quien la registró no puede aprobarla**. Se puede volver a cruzar si la recepción cambió; si estaba CUADRADA y ya no cuadra, el pago final se bloquea hasta volver a cruzarla. Una factura equivocada se anula con motivo (no si hay un pago final registrado) y su número se puede volver a registrar.
- Límite conocido: una sola factura vigente por orden; si el proveedor factura por entregas debe emitir una que cubra lo recibido.
- Segregación de funciones en el pago: no registra el pago quien pidió la compra, quien la aprobó, quien adjudicó ni quien emitió la orden.
- Un pago no se edita ni se borra: el comprobante se adjunta una sola vez (sin él queda con evidencia pendiente) y un error se anula con motivo.

**Despacho**
- Las ventas o entregas salen con un documento de varias líneas; confirmar descuenta todo o nada en orden de producto, y anular devuelve el stock. El rol CAJERO existe pero aún no tiene acceso a estos endpoints.

**Notificaciones**
- Cada evento/canal se activa o desactiva en `config_notificacion` por empresa (sin fila = activo). Solo se notifica a usuarios activos de la misma empresa.
- El correo nunca sale si la operación se revierte, y si el correo falla la operación sigue (queda en log).
- El aviso de stock sale solo cuando el total **cruza** el mínimo, no en cada salida posterior.
- Cada usuario solo ve y marca sus notificaciones (una ajena responde 404).
- Eventos nuevos: RECEPCION_REGISTRADA, RECEPCION_EXCEDENTE, RECEPCION_CERRADA, FACTURA_EN_REVISION y FACTURA_DECIDIDA.

**Auditoría**
- Los éxitos se registran junto con la operación; los fallos en una transacción aparte. Nunca se guardan contraseñas. Las acciones se agregan a `AccionAuditoria` y `EntidadAuditada`.
- Acciones nuevas: LOGOUT, REFRESH_REUTILIZADO, CUENTA_BLOQUEADA, RECEPCION_REGISTRAR, RECEPCION_RESOLVER_EXCESO, RECEPCION_CERRAR, FACTURA_REGISTRAR, FACTURA_RECRUZAR, FACTURA_APROBAR, FACTURA_ANULAR, FACTURA_ARCHIVO.
- Cada registro lleva la empresa del usuario (nula si no se conoce, p. ej. login con una empresa desconocida); la consulta UC-16 solo ve la de su empresa.

**Calidad**
- Javadoc en toda clase y método (incluidos los privados); `doclint=all` sin advertencias.
- Cada módulo tiene pruebas de Service (Mockito) y de controller (`@WebMvcTest`).
- Pruebas de fuga y de extremo a extremo contra MySQL real en la base separada `supply_core_test` (`AislamientoEmpresasTest`, 36 pruebas): se niega a borrar cualquier base que no sea esa. Cubren lectura por id, listados, SQL nativo, login, refresh, registro público, auditoría, recepción completa, factura y pago final, la configuración por empresa, los reportes, el presupuesto (control de tope y de duplicadas con la base real) los contratos (solape, tope y orden directa con la base real) la delegación con el SLA (decidir por delegación, segregación, revocación, aviso y escalamiento por empresa), la reorden sugerida y la carga masiva por Excel (mismos códigos en dos empresas sin chocar), y la consola de plataforma (MFA real, tokens que no se mezclan, alta de empresa, módulos, mora y suspensión).

---

## 4. Lo que sigue

### Siguiente: paso 18 y compras avanzadas (orden obligatorio, detalle en `plan-backend.md`)
Para notificar en los pasos nuevos: agregar el evento a `EventoNotificacion`, sembrar sus canales **para cada empresa** en una migración (`INSERT … SELECT` desde `empresa`) y llamar `notificacionService.notificarRol(...)`.

| Paso | Módulo | Notas para retomarlo |
|---|---|---|
| 17 | `recepcion/` | ✅ Hecho (2026-10-23, V18) |
| 17-bis | `pago/` + `factura/` | ✅ Hecho (2026-10-23, V19) |
| 18 | `reporte/` | ✅ Hecho (2026-10-27, sin migración): `/api/reportes/gasto`, `/inventario`, `/proveedores`, `/proveedores/{id}/estado-cuenta` |
| 18-a | `presupuesto/` | ✅ Hecho (2026-10-28, V20): `/api/presupuestos`; 409 `PRESUPUESTO_EXCEDIDO` y `SOLICITUD_DUPLICADA`; excepción con justificación y auditoría |
| 18-b | `contrato/` | ✅ Hecho (2026-10-28, V21): `/api/contratos`, ofertas y orden directa `/api/ordenes/directa`; nunca se aplica un precio vencido. Pendiente de este paso: escalas de precio por cantidad, alerta en el comparador si una cotización supera el precio pactado y RFQ con precio de referencia precargado |
| 18-c | `delegacion/` + SLA | ✅ Hecho (2026-10-28, V22): `/api/delegaciones`, `empresa.sla_aprobacion_horas` y `SlaAprobacionJob`. Pendiente de este paso: SLA para adjudicaciones (hoy solo solicitudes) |
| 18-d | reorden | ✅ Hecho (2026-10-28, sin migración): `/api/reorden/sugerencias`, `/api/reorden/borrador` y `/api/productos/carga-masiva`. Pendiente de este paso: sugerir proveedor con escalas de precio por cantidad |
| SaaS 2 | plataforma | ✅ Hecho (2026-10-28, V23): `/api/plataforma/**` con MFA, alta de empresa con su admin, planes, módulos, `@RequiereModulo`, suspender y reactivar. Pendiente: panel de métricas de uso y límites por plan (SaaS 4) |
| 19 | Cierre | Pruebas de punta a punta con varias empresas, revisión de seguridad, Swagger completo; puntos 2 y 3 del plan de mejoras |

### Plan SaaS por fases (`references/saas.md`)
| Fase | Contenido | Estado |
|---|---|---|
| 0 | Decisiones: BD compartida con `empresa_id`, proveedor por empresa, planes y módulos | ✅ |
| Sesión | JWT 15 min, refresh rotativo, bloqueo de cuenta, límite por IP, CAJERO (V16) | ✅ 2026-10-23 |
| 1 | Aislamiento por empresa: `empresa_id` en el JWT y filtro central, consecutivos por empresa, únicos compuestos, pruebas de fuga (V17) | ✅ 2026-10-23. Falta: carpeta de archivos por empresa |
| 2 | Consola de plataforma: `usuario_plataforma` + MFA, alta de empresa, planes y módulos, `@RequiereModulo`, suspender y reactivar, auditoría global | ✅ 2026-10-28 (V23) |
| 3 | Seguridad restante: MFA, recuperación de clave con token de un solo uso, revocar sesiones al cambiar clave o desactivar usuario, dos usuarios MySQL, cabeceras seguras, escaneo de dependencias | ✅ 2026-11-10 (V24). Falta probar `permisos.sql` en un servidor real |
| 4 | Suscripción y cobro en sandbox, estados de mora, límites por plan, métricas de uso | ⏳ |
| 5 | Docker Compose, CI/CD, entornos, logs con `empresa_id`, onboarding de una empresa en minutos | En parte: Docker Compose y perfil `prod` ✅ 2026-11-17; el CI es la fase F0 de la spec de ventas (sección 6) |
| Futuro | DIAN, multimoneda, PWA de recepción sin conexión, exportar a contabilidad, importar ventas del POS | ⏳ |

Modelo de datos previsto: `plan`, `modulo`, `plan_modulo`, `empresa_modulo`, `suscripcion`, `usuario_plataforma`. Estados de suscripción: PRUEBA, ACTIVA, MOROSA, SUSPENDIDA, CANCELADA.

### Referencias de mercado y qué se adopta (2026-10-23)
Tin Pos (POS para ferreterías), Alegra, Precoro, Odoo Compras, Tradogram y Cotiss. Se adopta, sin perder el foco de compras antes de la factura: costo actualizado al recibir (hecho), carga masiva por Excel, estado de cuenta por proveedor, bloqueo de solicitudes duplicadas y agrupar solicitudes en una orden, precios por proveedor con escalas, reorden que sugiere proveedor, lectura de facturas con la misma IA de las cotizaciones, exportar la compra validada a la contabilidad, imágenes de producto. No se construye: POS, caja, contabilidad, comisiones ni factura de venta. Posicionamiento: «el cerebro de compras detrás del POS». Detalle en `saas.md`.

### Plan de mejoras (revisión externa del 2026-10-09)
Se revisaron 7 observaciones contra el código. Resultado y decisión:

| # | Observación | Estado real | Qué se hace | Cuándo |
|---|---|---|---|---|
| 1 | Se paga antes de recibir; no hay factura ni cruce de tres vías | ✅ Hecho en el 17-bis (2026-10-23). Antes: se pagaba desde EMITIDA sin distinguir anticipo | `pago.tipo` = ANTICIPO / PAGO_FINAL. Anticipo con tope configurable por empresa. Tabla `factura_proveedor`. PAGO_FINAL solo con la orden recibida y una factura que cuadre dentro de la tolerancia (si no cuadra, queda en revisión). El pago final descuenta los anticipos | Paso 17-bis ✅ |
| 2 | La auditoría solo es inmutable por la aplicación | Pendiente | Dos usuarios MySQL: `supply_migrator` (dueño, solo Flyway vía `spring.flyway.user`) y `supply_app` sin UPDATE/DELETE en `auditoria`, `movimiento_inventario`, `aprobacion_solicitud`, `orden_compra_estado_historial`, `evaluacion_proveedor`, `documento`. Script en `docs/sql/permisos.sql` (no es migración: depende del ambiente). Límite a explicar: root aún puede modificar; blindarlo exige encadenar hashes (fuera de alcance) | Paso 19 |
| 3 | Un PDF podría engañar la extracción de la IA | Hecha (2026-11-16): confianza < 0.80 ⇒ revisión, no se publica con lecturas pendientes, salida con esquema JSON y sin herramientas, Java calcula el dinero | Cruce de totales hecho: la IA extrae el total impreso (como texto) y Java lo compara con Σ líneas; diferencia > 1 % ⇒ REQUIERE_REVISION con alerta `TOTAL_NO_CUADRA` | Paso 19 |
| 4 | No se menciona IVA ni moneda | Ya existe: `impuesto_pct` por línea en cotización y orden (V14); `empresa.moneda_base` y `cotizacion.moneda` = COP | Solo documentar: moneda única COP (ofertas comparables). Multimoneda queda como fase futura | Documento |
| 5 | Referencias polimórficas sin FK | Ya existe el índice compuesto: `idx_documento_entidad (entidad_tipo, entidad_id)` e `idx_auditoria_entidad (entidad, entidad_id)` en V1 | Solo explicar: una FK por entidad serían 10+ columnas casi siempre nulas; el código valida existencia (regla por módulo), nada se borra y el índice mantiene rápidas las consultas | Documento |
| 6 | Cierre automático de RFQ con dos instancias | Ya protegido: `RfqService.cerrarVencidas` bloquea cada RFQ (`FOR UPDATE`) y vuelve a verificar ABIERTA y vencida antes de cerrar | Solo explicar; con varias instancias reales se agregaría ShedLock por eficiencia, no por correctitud | Documento |
| 7 | Documento de exposición desordenado | Pendiente (el PDF es del paso 11) | Una sola numeración (pasos 0–19, el flujo muestra el paso real); quitar la Ñ suelta de la página 6 (sale al regenerar); tabla de los roles (ahora 10 con CAJERO); partir el diagrama ER en tres (organización e inventario, ciclo de compra, cierre) | Al final, junto con el regenerado del PDF |

Orden final: 17 ✅ → 17-bis ✅ → 18 → 18-a a 18-d → SaaS 2 → SaaS 3 → 19 (incluye 2 y 3) → documento (incluye 4, 5, 6 y 7) → frontend → SaaS 4 y 5. No se rehace nada de lo construido; solo se agregan piezas.

### Pendientes técnicos conocidos
- Pasar `@Value` a `@ConfigurationProperties` (CORS y admin) y crear perfiles `dev`/`prod`. En `prod`, exigir `JWT_SECRET`.
- `@DataJpaTest` con Testcontainers cuando haya Docker (hoy las pruebas contra BD usan el MySQL local, base `supply_core_test`).
- Exportación parte 2: reportes de gasto y proveedores en Excel/PDF, PDF de la orden para el proveedor desde su portal.
- Correo real: reemplazar `LogEmailClient` por un `EmailClient` SMTP con credenciales en `application-local.yaml`.
- Seguridad fase 3: probar `backend/sql/permisos.sql` en el ambiente real (dos usuarios MySQL), y la caché de sesión (`app.sesion.cache-segundos`, 15 s) es por instancia: con varias el corte llega al vencer esa memoria. Escaneo de dependencias: solo Dependabot; falta una corrida de OWASP Dependency-Check con clave de la NVD. Si un ADMIN_SISTEMA pierde su teléfono: otro administrador reinicia su MFA (`PATCH /api/usuarios/{id}/mfa/reiniciar`); si es el único, falta una ruta de la consola de plataforma para reiniciarlo.
- Rate limit en memoria: con varias instancias usar Redis; detrás de un proxy configurar la IP real (`server.forward-headers-strategy`).
- Archivos subidos en carpeta por empresa (`LocalStorageClient`).
- Dar a CAJERO acceso a los endpoints de despacho y decidir si puede anular.
- Segregación de funciones en la recepción (quien emitió la orden no recibe), si se quiere.
- Validar la existencia de `proveedorId` al crear usuarios PROVEEDOR desde el admin.
- IA real: Gemini probado en vivo con un PDF de ejemplo (`GEMINI_API_KEY`, `IA_PROVEEDOR=gemini`); falta probar con cotizaciones reales y, si se quiere, Ollama (`ollama pull qwen2.5vl:3b`) o `ANTHROPIC_API_KEY`. Leer también las facturas con IA (idea 17-bis, no hecha).
- Orden: decidir si la evidencia de despacho es obligatoria y si se expone `GET /api/ordenes/{id}/versiones` (`findByConsecutivoOrderByVersionAsc` ya lo usan los pagos y las facturas).
- Pagos: si una orden con pagos se cancela o el proveedor la rechaza, el saldo a favor solo queda visible en el resumen; no hay devolución (fuera de alcance).
- Factura: una sola vigente por orden; considerar facturación por entregas si algún cliente la pide.
- Despacho: carga del cierre de caja desde Excel/CSV, si la ferretería usa otro programa de caja.
- Frontend Angular: 10 vistas del mockup (`feature/frontend-initial`) + usuarios, solicitudes, perfil, RFQ nueva, factura y consola de planes y auditoría (`feature/frontend-vistas`) + fases del `PLAN_FRONTEND.md` (develop) + datos de la empresa, plan de reabastecimiento por plazo de entrega y tablero del dueño (`feature/reabastecimiento`); lo que falta está en `references/frontend.md` › Pendiente.
- **Seguridad personal:** en la sesión del 2026-10-23 la contraseña local de MySQL apareció en pantalla; cámbiala si compartes la conversación o el repositorio.

### Cómo retomar
```bash
cd backend
./mvnw test
./mvnw spring-boot:run
```
- Para crear el admin la primera vez, define `ADMIN_PASSWORD`; pertenece a la primera empresa (código público `demo`). El login se hace con `{empresa: "demo", correo, password}`.
- Variables de entorno nuevas (todas opcionales): `JWT_EXPIRACION_MINUTOS` (15), `REFRESH_DIAS` (7), `LOGIN_MAX_INTENTOS` (5), `LOGIN_BLOQUEO_MINUTOS` (15), `RATE_LIMITE_POR_MINUTO` (20).
- Las pruebas de fuga usan la base `supply_core_test` (se recrea sola) con la misma contraseña de MySQL de `application-local.yaml`; correrlas con `./mvnw test -Dtest=AislamientoEmpresasTest`.
- Swagger: `http://localhost:8080/swagger-ui.html`.

---

## Diseño y marca (fuera del backend)

- **Mockup de la aplicación** (2026-10-27): lienzo de 10 pantallas publicado como Artifact (10 pantallas: ingreso, inicio, solicitudes con aprobación, comparador con IA, orden con cruce de tres vías, recepción con calidad, inventario con reorden, estado de cuenta de reportes, consola del dueño y portal del proveedor). Es solo diseño: usa los colores base `#0F766E` (verde azulado), `#0B1F2E` (azul noche) y `#F59E0B` (ámbar). Las pantallas del presupuesto, contratos, delegación y consola con módulos que hizo el backend después no están dibujadas todavía.
- **Logo: Cajabot** (2026-10-28): mascota elegida por el usuario (una caja con cara, antena y herramienta). Archivos en `branding/`: `cajabot-icono.svg` y `.png`, `cajabot-icono-oscuro.svg`, `cajabot-logo-vertical.svg` y `.png`, `cajabot-logo-horizontal.svg`. Pendiente: convertir el nombre a curvas o fijar la tipografía final, probar el favicon a 16 px y exportar PNG de 512, 192 y 32, y poner el logo en el mockup. Los archivos `supply-core-*.svg` (tuerca con tornillo) son un boceto descartado y se pueden borrar.
- **Frontend Angular:** empezado el 2026-11-05 con las 10 vistas del mockup (Angular 22 + Material, conectado a la API real). El equipo decidió adelantarlo a SaaS 3 y al paso 19. Hay una skill de diseño de interfaces (`design-taste-frontend`) disponible para esa etapa.

---

## 5. Sesión del 2026-11-10 al 2026-11-17: qué se hizo y qué sigue (para retomar tras una compactación)

### Qué se hizo, en orden
1. **SaaS fase 3** (commit `08cea53`, V24). Versión de sesión en el JWT (`sv`): cambiar la clave o desactivar al usuario corta su sesión en la siguiente petición (`SesionUsuarioService`, memoria de 15 s). Recuperación de clave con token de un solo uso (`/api/auth/recuperar` y `/restablecer`). MFA TOTP de usuarios de empresa: obligatorio para `ADMIN_SISTEMA`, voluntario para los demás (`/api/auth/mfa`, `/mfa/configurar`, `/mfa/activar`, `PATCH /api/usuarios/{id}/mfa/reiniciar`). Cabeceras seguras, Dependabot y `backend/sql/permisos.sql` (dos usuarios MySQL; **sin probar en un servidor real**).
2. **Frontend en la rama.** Se trajo `develop` (frontend inicial de Martin, Angular 22) a `feature/modulo1`, y luego `feature/frontend-vistas` de Martin (usuarios, solicitudes, perfil, RFQ nueva, factura, planes y auditoría de la consola). Pull Requests #3, #4, #5 y #6 ya mezclados en `develop`.
3. **App en local.** Backend con perfil `demo` (base `supply_core_demo`, puerto 8080) y frontend `npm start` (4200). Se crearon el administrador de la empresa `demo` y el dueño de la plataforma con las claves que el usuario puso en `application-local.yaml` (nunca en el repositorio). Ayudas locales sin versionar: `.claude/launch.json`, `.claude/run-backend.cmd`, `.claude/run-frontend.cmd`.
4. **Código de ingreso libre** (commit `0b5d0f2`, PR #4). El código público de la empresa acepta espacios, mayúsculas, tildes y números (3 a 40 caracteres; sin `/ \ ? # %`); la lista de empresas de la consola muestra solo el nombre y el detalle muestra todo, incluido el administrador (nombre y correo).
5. **Cruce de totales de la IA y Gemini** (commit `6d7481b`, PR #6). La IA copia el total impreso (`totalImpreso`) y `CruceTotal` lo compara en Java con el calculado; más de 1 % de diferencia deja la cotización en `REQUIERE_REVISION` con la alerta `TOTAL_NO_CUADRA`. `GeminiIAClient` (`app.ia.proveedor=gemini`, clave en `GEMINI_API_KEY`, modelo `gemini-2.5-flash`) lee PDF e imágenes con visión y Excel y Word convertidos a texto en Java; el Word (docx) también se acepta al subir archivos. Probado contra la API real con un PDF de ejemplo.
6. **Herramientas.** `graphify` actualizado (5140 nodos, con `manifest.json`: la próxima vez es incremental), `codebase-memory-mcp` indexado, mockup rediseñado en el Artifact (paleta negro, blanco, gris y naranja `#D93A0B`, panel izquierdo de vidrio con forma de burbuja 3D, hover de agua en los botones principales).

### Estado del repositorio
- `develop` = `origin/develop` (`19e0d74`); `feature/modulo1` = `6d7481b`; `main` sigue en el commit inicial (nada de esto está en `main`).
- 714 pruebas del backend en verde (1 omitida: la prueba en vivo contra Gemini, solo con `GEMINI_PRUEBA_VIVA=1`), 41 de fuga entre empresas, doclint sin advertencias; 15 pruebas del frontend.
- Cómo correr en local: `cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo` (con `IA_PROVEEDOR=gemini` para leer archivos con IA) y `cd frontend && npm start`. Login de empresa en `http://localhost:4200/ingreso` con código `demo`; consola del dueño en `/plataforma/ingreso` (pide MFA).

### Qué falta (en este orden)
1. **Paso 19, cierre del backend:** prueba de punta a punta con dos empresas a la vez; revisión de seguridad; Swagger completo; correo real por SMTP (hoy `LogEmailClient`); `@Value` a `@ConfigurationProperties` y perfiles `dev` y `prod` (en `prod`, `JWT_SECRET` obligatorio); carpeta de archivos por empresa en `LocalStorageClient`; aplicar y probar `permisos.sql`; corrida de OWASP Dependency-Check (clave de la NVD); ruta de la consola para reiniciar el MFA de un administrador único; cambiar la clave local de MySQL.
2. **IA con cotizaciones reales:** probar Gemini (y Ollama o Claude) con documentos de la ferretería, no solo con el PDF de ejemplo. Con clave del nivel gratuito Google puede usar lo enviado para mejorar sus productos: para datos reales, activar facturación. La suscripción Gemini Plus de la app no da acceso a la API.
3. **Frontend:** mostrar en el análisis la alerta `TOTAL_NO_CUADRA` y el dato `totalImpreso` (ya vienen en `ProcesamientoResponse.alertas` y `campos`); pantalla para editar el código de ingreso de una empresa; lo demás está en `references/frontend.md` › Pendiente. Regenerar los tipos con `npm run api:tipos` después de cada cambio de DTO.
4. **Documento de exposición:** regenerar el PDF con la numeración 0–19 y el diagrama ER partido en tres (ver el plan de mejoras, punto 7).
5. **SaaS 4 y 5:** cobro de la suscripción en sandbox, Docker Compose, CI/CD.
6. **Cuando el backend y el frontend estén cerrados:** mezclar `develop` en `main`.

### Trampas conocidas de este entorno
- La hora del PC debe estar sincronizada: el MFA (TOTP) tolera solo unos 30 s, y cinco fallos bloquean la cuenta 15 minutos mostrando "Credenciales inválidas" (el mensaje no distingue el bloqueo a propósito).
- En Windows: usar `py` (no `python`); los heredocs con apóstrofes rompen el shell, mejor escribir el script a un archivo; `docs/` está bloqueado para lectura y escritura.
- El perfil `demo` tiene el MFA de administrador apagado y toma el proveedor de IA de `IA_PROVEEDOR`; el perfil `test` apaga los jobs y la memoria de sesión.

---

## 6. Sesión del 2026-11-17 al 2026-11-19: qué se hizo y qué sigue (para retomar tras una compactación)

Solo lo que no estaba en las secciones anteriores. Todo quedó mezclado en `develop` por PR (#7 a #23); `main` sigue sin estos cambios.

### Qué se hizo, en orden

**Frontend completo (fases 0 a 8 de `PLAN_FRONTEND.md`, PR #7, #8, #15 a #18).**
1. **Fases 1 y 2:** revisión de la lectura con IA (con la alerta `TOTAL_NO_CUADRA` y el total impreso), exportaciones por correo, ingreso con MFA, recuperar contraseña, MFA en el perfil y la pantalla de avisos y correos.
2. **Fase 3, inventario:** movimientos de stock, kardex, ajustes y traslados.
3. **Rotación de productos** (pedido aparte): reporte nuevo en el backend (`RotacionController` y `RotacionService`, `GET /api/reportes/rotacion`) y tablero en `/app/inventario/rotacion`. La salida cuenta `SALIDA_CONSUMO` + `SALIDA_VENTA` − `ANULACION_DESPACHO` (sin ajustes ni traslados). Clases: ALTA si la cobertura es de 30 días o menos, BAJA si pasa de 90, "por agotarse" si es de 15 o menos. Periodo de 90 días por defecto, máximo 366. Con prueba de fuga.
4. **Fases 4 y 5:** despachos y pagos con anulación y comprobante; adjudicaciones, delegaciones (endpoint nuevo `GET /api/delegaciones/candidatos`), orden directa por contrato y acciones sobre las órdenes.
5. **Fase 6:** configuración de la empresa con un índice en `/app/configuracion`, catálogos simples con una pantalla genérica, reglas de compra y ficha de proveedores.
6. **Fase 7, portal del proveedor:** registro público, perfil con calificaciones y recepciones en sus órdenes. Endpoint nuevo `GET /api/portal/proveedor/categorias`, porque el proveedor no puede leer `/api/categorias`.
7. **Fase 8:** auditoría de la empresa con filtros, períodos rápidos y detalle, con los textos de las 96 acciones y 28 entidades auditadas.

**Docker (PR #8 y #19).**
- `docker-compose.yml` con `db` (MySQL 8.4), `api` (perfil `prod`) y `web` (nginx). Solo nginx publica puerto: `WEB_PORT`, 8088 por defecto.
- Imágenes multi-etapa, sin root, con sistema de archivos de solo lectura y `cap_drop: ALL`. MySQL y el backend viven en redes internas.
- Perfil `application-prod.yaml` sin valores por defecto para secretos: sin `DB_URL`, `DB_USER`, `DB_PASSWORD` o `JWT_SECRET` no arranca. Swagger apagado y solo `/actuator/health` expuesto.
- nginx sobrescribe `X-Forwarded-For` y Spring usa `forward-headers-strategy: native`, así el límite por IP no se puede esquivar.
- La CSP exigió `optimization.styles.inlineCritical: false` en Angular. Guía en `DOCKER.md`; `.gitattributes` fuerza LF en Dockerfile, nginx y compose.

**Datos de demostración y ajustes de uso (PR #19 y #20).**
1. **`scripts/sembrar_demo.py`:** siembra por la API pública una empresa `Ferreteria Demo` con todos los roles, productos, existencias, políticas y un proveedor. Las claves aleatorias y las llaves MFA van a `credenciales-docker.local.txt` (ignorado por git).
2. **Arreglo del ingreso con segundo factor:** al formulario del código le faltaba `FormsModule` y el navegador lo enviaba como GET, volviendo al inicio.
3. **Menú lateral:** sin "Ver como dueño" para nadie de la empresa, sin el enlace al dueño en el ingreso y sin la barra de scroll.
4. **Campana:** sección "Por decidir" para aceptar o rechazar proveedores nuevos; cada aviso lleva a su pantalla.
5. **Proveedores:** pantalla responsive con container query, y la ficha muestra "Cómo entra al portal" con el código de empresa. `EmpresaResponse` ahora trae `codigoPublico`.
6. **Selector de productos en la solicitud:** catálogo al hacer clic, búsqueda por código o nombre, "parecidos" si varias palabras no coinciden, y alta del producto desde ahí para quien administra compras.
7. **Portal del proveedor:** el archivo subido queda a la vista y la cotización se puede enviar solo con el archivo.
8. **Flujo de la ferretería en la demo:**
   - El bodeguero también es solicitante.
   - El jefe de compras es administrador de compras, comprador y solicitante.
   - La política de solicitudes la aprueba `ADMIN_COMPRAS`.
   - El dueño solo administra y no recibe avisos de compras.
9. **Cotización de ejemplo** en `ejemplos/cotizacion-electro-sur.png` para probar el portal.

**Informe de compras para el dueño (PR #20 y #21, V25).**
- **El flujo:** el dueño (`ADMIN_SISTEMA`) lo pide con un periodo y un mensaje. El jefe de compras (`ADMIN_COMPRAS`) revisa los datos en vivo, escribe su análisis y lo envía, y al dueño le llega "sin leer".
- **Qué trae:** solicitudes con sus productos, cantidades y cuenta (cantidad × costo = subtotal), RFQ, cotizaciones recibidas, adjudicaciones (con si se apartó de la recomendación y por qué) y el gasto del periodo.
- **Si el monto cuadra:** Java rehace la cuenta con los costos de hoy y la compara con el monto estimado guardado al enviar: "Cuadra", "No cuadra" o "no se puede comprobar".
- **Foto fija:** al enviarse queda guardada en JSON y no cambia aunque cambien los datos.
- **Rutas:** `/api/informes-compras` (listar, detalle, vista previa, pedir, enviar, leído). Avisos `INFORME_PEDIDO` e `INFORME_RECIBIDO`, auditoría `INFORME_PEDIR` e `INFORME_ENVIAR`, pantalla `/app/informes`, `InformeComprasServiceTest` y prueba de fuga.
- **Aprobación por el dueño:** si quien pide una solicitud tiene el rol aprobador de su política (el jefe de compras), la decide el dueño. Se calcula al enviarla (`aprueba_dueno`); la bandeja, la decisión y el SLA lo respetan.

**Spec del módulo de Ventas y Caja (PR #22 y #23).** Se escribió en tres partes y después se pasó al formato de Spec Driven Development (2026-11-19, ver más abajo).

**Specs con Spec Driven Development (2026-11-19).** `AGENTS.md` en la raíz y la carpeta `agents/` con el contexto fijo (`product.md`, `tech-stack.md`, `architecture.md`) y una carpeta por spec en `agents/specs/NNN-nombre/` con `spec.md`, `plan.md` y `tasks.md`. La spec de ventas quedó repartida en las specs 000 (CI) a 010 (endurecimiento), una por fase F0 a F10, sin perder contenido; los archivos `SPEC_VENTAS*.md` se borraron. Se alineó con la rama `feature/mejoras-negocio` (de Advilmar24, mezclada después en el PR #27): esa rama usa V26 a V30 y ya construyó gran parte de la F1 (precios, impuestos y listas bajo `/api/ventas/`), así que ventas sigue en V31 y las decisiones D2 y D8 quedan tomadas. Las migraciones se reservan en `agents/specs/README.md`.

**Herramientas y forma de trabajo.**
- **Flujo de git:**
  - Se trabaja desde `develop`; cada tarea sale en una rama nueva desde `develop` actualizado.
  - El dueño del repositorio crea o aprueba el PR y hace el merge.
  - Antes de cada PR se simula la mezcla con `develop` para avisar si hay conflictos.
- **Dependabot:** los PR #10 a #14 se revisan y se cierran a mano.
- **`graphify`:** actualizado el 2026-11-19 (6.519 nodos, 247 comunidades). No se extrajeron `docs/` ni las imágenes de `branding/`.

### Estado del repositorio
- `develop` = `origin/develop` (`c6c0c55`, merge del PR #23); `main` sigue en el commit inicial.
- **Backend:** 743 pruebas en verde (1 omitida), 45 de fuga entre empresas, 25 migraciones (V26 a V30 reservadas por `feature/mejoras-negocio`; ventas sigue en V31).
- **Frontend:** 127 pruebas en verde.
- **Docker:** `http://localhost:8088`, con la empresa `Ferreteria Demo` sembrada. Credenciales en `credenciales-docker.local.txt`, nunca en el repositorio.
- **Local sin Docker:** backend en el puerto 8081, porque el 8080 lo ocupa un relé de WSL; `frontend/proxy.conf.json` apunta a 8081 y ese cambio no se sube.

### Qué falta y cómo lo pensamos hacer (en este orden)

> **Actualizado en la sección 7.** Los puntos 1 a 3 ya están hechos y el 4 va por la mitad (003 hecha). La lista se deja como estaba ese día para conservar la historia.

1. **Mezclar `feature/mejoras-negocio`** a `develop` (V26 a V30) después de confirmar que sus pruebas pasan, y aprobar las decisiones pendientes (D1, D3 a D7 y D9) en `agents/specs/README.md`. D2 y D8 ya quedaron tomadas y `CLAUDE.md` ya incluye Ventas y Caja en el alcance.
2. **Spec 000, CI con GitHub Actions** (rama `feature/ci-github-actions`, detalle en `agents/specs/000-ci-github-actions/`):
   - `.github/workflows/ci.yml` con `backend` (Java 21, MySQL 8 de servicio, `./mvnw verify`, Javadoc con doclint, JaCoCo), `frontend` (`npm ci`, pruebas y build de producción) y `docker` (construir las imágenes y escanearlas con Trivy).
   - Dependency Review en cada PR y CodeQL semanal, sin secretos reales.
   - Después, el dueño del repositorio activa la protección de `develop` y `main` para exigir el CI antes de mezclar.
3. **Specs 001 y 002** (F1 y F2): completar el catálogo de venta (módulos `CAJA` y `CARTERA`, roles nuevos, un solo precio vigente garantizado por la base, precio por unidad, carga de precios por Excel, búsqueda para vender) y clientes con autorización de datos. Desde V31.
4. **Specs 003 a 006** (F3 a F6), con las decisiones D1, D3, D6 y D7:
   - Cajas y turnos con cierre ciego y PIN de supervisor.
   - La venta en una sola transacción (stock, caja e idempotencia).
   - POS con lector y tiquete de 80 mm.
   - Anulación y devolución.
5. **Specs 007 a 010** (F7 a F10), con la decisión D4:
   - Cartera.
   - Costo promedio y margen.
   - Reportes, tablero y cuadre diario automático.
   - Alertas y pruebas de punta a punta con Playwright en el CI.
6. **Pendientes del frontend:**
   - Fase 9: nombre del solicitante en la bandeja, conteo de usuarios por empresa en la consola, variación frente al mes anterior.
   - Fase 10: pruebas de punta a punta, accesibilidad y build sin advertencias.
   - Editar el código de ingreso de una empresa, que primero necesita la ruta en el backend.
   - Filtro por bodega y Excel en la rotación.
7. **Paso 19, cierre del backend** (sigue lo de la sección 5):
   - Prueba de punta a punta con dos empresas.
   - Correo real por SMTP.
   - Carpeta de archivos por empresa.
   - Probar `permisos.sql` en un servidor real.
   - OWASP Dependency-Check.
   - Ruta de la consola para reiniciar el MFA del único administrador.

   El perfil `prod` con `JWT_SECRET` obligatorio ya quedó hecho con Docker.
8. **IA con cotizaciones reales:** probar Gemini con documentos de la ferretería. En Docker la IA está apagada (`IA_PROVEEDOR=ninguno`); para activarla se pone `IA_PROVEEDOR=gemini` y la clave en el `.env`, sabiendo que los documentos salen hacia Google.
9. **Demo:** los productos de la demo actual quedaron en "CAJA24" por un error ya corregido en el script. Al sembrar de nuevo quedan en "UND".
10. **SaaS 4:** cobro de la suscripción en sandbox, límites por plan y métricas de uso.
11. **Documento de exposición:** regenerarlo con la numeración 0–19 y el diagrama ER en tres partes. **Mezclar `develop` en `main`** cuando el backend y el frontend estén cerrados.

### Trampas nuevas de este entorno
- **Docker Desktop:** debe estar encendido; si no, la app de `http://localhost:8088` no responde. Al encenderlo, los contenedores vuelven a subir solos.
- **CLI de GitHub:** no está instalado (`gh`). Los PR se crean desde la página de GitHub con la sesión del usuario.
- **Finales de línea:** muchos archivos usan CRLF y `sed` no casa los cambios de varias líneas. Mejor editar con un script de Python que normalice los saltos de línea.
- **Límite de ingreso:** después de muchos ingresos seguidos, `/api/auth/login` responde 429 por un minuto. Es el rate limit funcionando.

---

## 7. Specs de Ventas y Caja: qué está hecho y qué falta (corte del 2026-11-19, después del PR #30)

Las specs viven en `agents/specs/NNN-nombre/` (`spec.md`, `plan.md`, `tasks.md`); el índice, las decisiones y la reserva
de migraciones están en `agents/specs/README.md`. Flujo: spec aprobada → plan → tasks una a una con sus pruebas → criterios
de aceptación verificados → rama propia desde `develop` → PR que crea y mezcla el dueño del repositorio.

### Estado del repositorio
- `develop` = `origin/develop` (`cc5cca4`, merge del PR #30); `main` sigue en el commit inicial.
- **Backend:** 796 pruebas en verde (1 omitida, la de Gemini en vivo), Javadoc sin advertencias, 33 migraciones
  (próxima libre **V34**).
- **Frontend:** 166 pruebas en verde (29 archivos); build de producción sin advertencias.
- **CI:** cada PR corre `backend`, `frontend`, `docker` (Trivy) y Dependency Review; CodeQL los lunes.

### Avance por spec

| Spec | Qué entrega | Migración | PR | Estado |
|---|---|---|---|---|
| 000 CI | GitHub Actions: backend con MySQL 8.4, frontend, imágenes con Trivy, Dependency Review, CodeQL | — | #26 (+ zona horaria en #29) | **Hecha** |
| 001 Catálogo de venta | Módulos `VENTAS`, `CAJA`, `CARTERA`; roles `SUPERVISOR_VENTAS` y `VENDEDOR`; impuestos, listas y precios con historial; precio por unidad; carga de precios por Excel; búsqueda para vender | V29 + V31 | #27 + #28 | **Hecha** |
| 002 Clientes | Clientes con consumidor final, documento validado (NIT con dígito DIAN), autorización de datos, cupo solo para dueño o supervisor, exportación | V32 | #29 | **Hecha** |
| 003 Cajas y turnos | Cajas, turnos, libro de caja, PIN de supervisor, autorizaciones de un solo uso, cierre ciego, aprobación de diferencias | V33 | #30 | **Hecha** |
| 004 La venta | Venta en una sola transacción: precio vigente, descuentos con límite por rol, impuestos, pagos mixtos, cambio, redondeo, stock, caja, idempotencia, pedido de venta | V34 | (rama `feature/ventas-pos`) | **Hecha** (2026-11-20, falta PR) |
| 005 POS | POS con lector y atajos, cobro, tiquete de 80 mm, "Mi turno" (con la foto del recibo del gasto), historial de ventas | — | (rama `feature/ventas-pos`) | **Hecha** (2026-11-20, falta PR) |
| 006 Anulación y devolución | Anular en el turno, devolver con estado del producto y reembolso, rotación que las descuenta | V35 | (rama `feature/ventas-pos`) | **Hecha** (2026-11-20, falta PR) |
| 007 Cartera | Venta a crédito con cupo y mora, abonos en la caja, edades, saldo a favor | V37 | (rama `feature/ventas-pos`) | **Hecha** (2026-11-20, falta PR) |
| 008 Costo promedio | Costo promedio ponderado en la recepción, costo en la línea de venta, margen real | V36 | (rama `feature/ventas-pos`) | **Hecha** (2026-11-20, falta PR) |
| 009 Reportes y cuadre | Reportes de ventas y caja, bloque de ventas en el tablero, cuadre diario automático | — | — | Propuesta |
| 010 Endurecimiento | Alertas por cajero, Playwright en el CI, prueba de carga de 50 ventas por minuto | V39 | (rama `feature/ventas-endurecimiento`) | **Hecha** (2026-11-20, falta PR y ver el `e2e` en GitHub) |

### Lo que dejó cada spec hecha (lo esencial para retomar)
- **000:** `.github/workflows/ci.yml`, `dependency-review.yml` y `codeql.yml`; JaCoCo en el `pom.xml`. Trivy obligó a fijar
  Tomcat 11.0.29 (`tomcat.version`) y a pasar la imagen `web` a `nginx-unprivileged:1.31-alpine` con `apk upgrade`.
  El job `backend` y su MySQL corren con `TZ=America/Bogota`, igual que Docker.
- **001:** paquete `venta/` (`PreciosService`, `PrecioCargaService`, `VentaProductoService`). Un solo precio vigente por
  producto, lista y unidad garantizado con la columna generada `vigente_unico`; dos personas a la vez ⇒ una gana y la
  otra recibe 409 `PRECIO_CONCURRENTE`. Rutas bajo `/api/ventas/` (no las de la spec original).
- **002:** paquete `cliente/`. El consumidor final (CC `222222222222`) se crea solo en la primera consulta para las
  empresas nuevas: la consola de plataforma no toca tablas de negocio. `GET /api/ventas/listas` lo leen también caja y
  venta (solo nombres).
- **003:** paquete `caja/` con `CalculoCaja`. El cajero no ve ventas ni esperado con el turno abierto, solo `debeRetirar`.
  La tolerancia se configura en `/api/cajas/configuracion`. `AutorizacionPin` (frontend) queda listo para el POS y la
  anulación.

### Decisiones

| # | Tema | Estado |
|---|---|---|
| D2 | Precio de mostrador con IVA incluido | Tomada |
| D5 | Roles `SUPERVISOR_VENTAS` y `VENDEDOR` | Tomada |
| D6 | Tolerancia de diferencia de caja $2.000, configurable | Tomada |
| D7 | Una caja, una bodega | Tomada |
| D8 | Precios los fija el dueño, delegable a compras | Tomada |
| D9 | Precio por caja y por unidad | Tomada |
| **D1** | ¿Vender sin stock? Recomendado: **no** | **Pendiente: hace falta para la 004** |
| **D3** | ¿Redondear el efectivo a $50? Recomendado: **sí**, guardando la diferencia | **Pendiente: hace falta para la 004** |
| **D4** | ¿Crédito en la primera versión? Recomendado: **no**, llega en la 007 | **Pendiente: hace falta para la 007** |

### Pendientes que dejaron las specs hechas
1. **Regenerar los tipos del frontend** con `npm run api:tipos` (desde la 001 se agregan a mano en `esquema.ts`, porque el
   backend local no arrancó desde el panel).
2. **Volver a sembrar la demo** desde cero (`docker compose down -v`, `up -d --build` y `scripts/sembrar_demo.py`): el
   script ya crea cajero, vendedor, supervisor de ventas, precios (uno por docena), dos clientes, una caja y el PIN del
   supervisor, pero no se ha ejecutado con esos cambios.
3. **Revisar en el navegador** las pantallas nuevas: precios (unidad y Excel), `/app/clientes` y `/app/caja`. Hasta ahora
   solo tienen pruebas Vitest.
4. **Protección de ramas en GitHub** (la activa el dueño del repositorio, guía en `DOCKER.md`) y confirmar la primera
   ejecución semanal de CodeQL.
5. **Decidir si el usuario tendrá sede asignada**; mientras tanto el cajero ve todas las cajas activas.

### Qué sigue, en orden
1. **Spec 004, la venta** (rama `feature/ventas-pos-backend`, migración V34): tomar D1 y D3, aprobar la spec, y construir
   `venta`, `venta_linea`, `venta_pago`, el pedido de venta y los límites de descuento por rol; la venta en una sola
   transacción con bloqueo de stock en orden de id, idempotencia por `Idempotency-Key`, autorizaciones de la 003 y
   pruebas de concurrencia y de propiedades de dinero.
2. **Spec 005, el POS:** pantalla con lector y atajos, cobro con pagos mixtos, tiquete de 80 mm, "Mi turno" con la foto
   del recibo del gasto y `POST /api/ventas/cotizar`. Usa `ClienteFormulario` (002) y `AutorizacionPin` (003).
3. **Spec 006, anulación y devolución:** tipos `ANULACION_VENTA` y `DEVOLUCION_CLIENTE`, saldo a favor, bodega de averías.
   Con ella el negocio ya puede **vender y cuadrar caja**.
4. **Specs 007 a 010:** cartera (con D4), costo promedio y margen real, reportes y cuadre diario, y endurecimiento con
   Playwright en el CI.
5. **Lo que sigue de la sección 6:** pendientes del frontend (fases 9 y 10), paso 19 del backend, IA con cotizaciones
   reales, SaaS 4, documento de exposición y mezcla de `develop` a `main`.

### Trampas nuevas de este entorno
- **Zona horaria del CI:** en UTC, entre las 19:00 y las 24:00 UTC, las fechas que guarda MySQL se leían en el día
  siguiente y fallaban las pruebas por periodo. Se corrigió con `TZ=America/Bogota` en el CI. Para reproducir el CI en
  local: Docker Desktop encendido, un MySQL 8.4 en el puerto 3307 y `SPRING_DATASOURCE_URL`, `DB_USER` y `DB_PASSWORD` como
  variables de entorno.
- **Panel del navegador:** no arranca el backend local (`preview_start` sale sin mostrar el error) y no tiene la sesión de
  GitHub; los registros del CI y la creación de PR se ven desde el navegador del usuario.
- **Límite de intentos:** `/api/autorizaciones` comparte el límite por IP de `RateLimitFilter`; en pruebas se sube con
  `app.sesion.limite-por-minuto`.

---

## 8. Ferrexia: estado al 2026-11-26 y lo que sigue (historia hasta el 2026-11-28; manda la sección 9)

### Repositorio y forma de trabajo
- El proyecto pasó a **`https://github.com/DiegoA-01/Ferrexia`** (rama de trabajo `develop`; `main` sigue en el commit
  inicial). La copia local está en el escritorio (`Ferrexia`). La carpeta vieja `C:\proyectos\Supply-core` ya no se usa.
- Flujo: cada spec en su rama nueva desde `develop` actualizado → PR hacia `develop` → CI en verde → el dueño del
  repositorio mezcla con **"Create a merge commit"** (no "Squash"). Después: `git switch develop`, `git pull` y borrar la
  rama local ya mezclada.
- Las cuentas de GitHub: los PR y merges los hace `Advilmar24`; la PC tenía guardada otra cuenta (`advilmar2409`) sin
  permisos, por eso el remoto se dejó con `https://Advilmar24@github.com/DiegoA-01/Ferrexia.git` cuando hizo falta.

### Hecho desde la sección 7
| Spec / cambio | Qué quedó | Migración | PR |
|---|---|---|---|
| 004 a 010 | Venta, POS, anulación y devolución, cartera, costo promedio, reportes y cuadre, endurecimiento | V34 a V39 | Ya en `develop` |
| 011 a 015 | Menú por categorías, Inicio por categorías, menú desplegable, pestañas de la categoría, cajas ocupadas | — | #12 a #16 |
| Arreglo del turno | Abrir la misma caja a la vez respondía 500 por un interbloqueo de MySQL; ahora 409 `TURNO_ABIERTO` (`TurnoServiceTest`) | — | #18 |
| 016 | POS: sin últimos 4 de la tarjeta, voucher opcional, método de pago obligatorio, pedidos eliminados con quién, cuándo y por qué | V40 | #19 |
| 017 | Punto de miles (`scCifra`), sin flechas en números, sin scroll horizontal (tablas en tarjetas), pestañas fijas, una categoría abierta | — | #20 |
| Arreglo de pestañas | Las pestañas compactas oscilaban al bajar al final de una página corta y el e2e `venta-completa` fallaba; ahora con histéresis | — | #22 |
| 018 | "Mi turno": estados claros, botón Cerrar turno, selector de acción en la URL, formularios en `features/caja/turno/`, revisión del flujo de cajas | — | #22 |
| Planes | `plan.md` y `tasks.md` de las specs 018 a 035 | — | #21 |
| 019 | Menú reorganizado: reportes de ventas en Reportes, Precios y margen en Ventas, Importación de datos en Configuración | — | #23 |
| 020 | Empresa y sedes simples: código de ingreso automático al crear la empresa, sede con enlace de Google Maps ("Ver en el mapa") | V41 | #24 |
| 021 | Mi turno: facturas del turno paginadas (reimprimir, detalle), gasto e ingreso con categoría, categorías en Cajas y turnos, lo esperado solo para el supervisor (D20 opción A: cierre ciego) | V42 | #26 |
| 022 Parte A | Permisos por acción: 97 permisos, `@RequierePermiso` en 58 controladores, los 12 roles como plantillas, `usuario_permiso`, prueba de equivalencia (310 endpoints × 12 roles) | V43 | #27 |
| 022 Parte B | Roles propios por empresa, plantilla Administrador, permisos sueltos por persona, reglas de los servicios por permiso, PIN de 6 dígitos del personal y clave fuerte para quien administra (D10), pantalla Roles, ficha de permisos, menú y rutas por permiso | V44 | #28 |
| 023 | Cierre contando billetes y monedas y ventas por turno | V45 | #29 |
| 024 | Sin planes: los módulos se eligen al crear la empresa (D11) | V46 | #29 |
| 025 | El dueño vende, cajas por persona, retiros y gastos sin PIN con permiso (D15); el Dueño y el Administrador cotizan | V47, V48 | #29 |
| 026 | Producto completo: impuesto, proveedor y fecha del costo, alta al vuelo, aviso de stock máximo (D17) | V49 | #29 |
| 027 | Venta ágil: categorías en el POS y el pedido, cliente y pago en un paso | — | #29 |
| 028 | Variantes de producto: cada variante es un producto (código, barras, stock, kardex y precio propios) bajo un producto general que no se mueve ni se vende; hereda categoría, unidad e impuesto; tabla de combinaciones, inventario desplegable, selectores sin el general. `esquema.ts` regenerado (estaba atrasado desde la 021) | V50 | #31 |
| 029 | Anular una factura de un turno cerrado con permiso (el dinero sale del turno de quien anula) y cambiar el método de pago (D16): ajuste por medio en la caja, historial `venta_pago_cambio`, cajero con PIN del supervisor; diálogo en Facturas del turno y en Ventas | V51 | #32 |
| 030 | Vender sin existencia (D13): con permiso y motivo sale lo que hay y la diferencia queda como faltante pendiente que se regulariza sola al entrar mercancía (el stock nunca baja de cero); anulación y devolución lo descuentan; aviso a compras y bodega; "¿Vender igual?" en el POS y pestaña "Sin existencia" en Reportes de ventas | V52 | #33 |
| 032 | Domicilios (D19): venta a domicilio con dirección y envío (producto servicio sin stock), contraentrega como venta al despachar cobrada después en el turno de quien la recibe (`COBRO_DOMICILIO`), estados con historial, domiciliario interno (permiso `DOMICILIO_REPARTIR`) o externo, devuelto o cancelado anula la venta; tablero "Domicilios" y vista del domiciliario | V53 | #34 |
| 031 | Proveedor sin perfil (D14): el portal y el registro público se retiran (410 `PORTAL_RETIRADO`, `PORTAL_HABILITADO=true` los prende), los usuarios PROVEEDOR quedan desactivados; al abrir la RFQ cada invitado recibe un enlace de un solo uso (`{id}.{firma HMAC}`, nada secreto en la base) para cotizar sin cuenta en `/cotizar/:token`, con límite por IP y por enlace, campo trampa y Cloudflare Turnstile por HTTP; compras copia, manda por WhatsApp o regenera el enlace en la RFQ, registra la respuesta del proveedor a la orden y le envía la orden en PDF; aviso de pago por correo; "Nuevo proveedor" con solo el nombre | V54 | #35 |
| 033 y 036 (Martin) | Solicitud a proveedores específicos o abierta, recorrido de la solicitud, editar en borrador o devuelta, alertas de duplicada y presupuesto que bloquean salvo `SOLICITUD_EXCEPCION` (D21, solo el Dueño); ajustes de la prueba con usuarios | V55 | #36 |
| Arreglos 2026-11-27 | El cajero ve y filtra en Ventas las ventas que él cobró (con el consecutivo encuentra la de otro); aprobar y anular la factura del proveedor por permiso (`FACTURA_APROBAR`, `FACTURA_ANULAR`) y no por rol | — | #37 |
| 034 | Reportes de ventas ampliados: vista por tipo de servicio, filtro por sede (también al exportar), costo y margen solo con el permiso nuevo `REPORTE_MARGEN` (Dueño, Administrador y Contador/Auditor) | V56 | #38 |
| 035 | Sedes como empresas en un grupo (D12): la plataforma crea grupos, asigna empresas y crea el super administrador (login propio en `/grupo/ingreso`, MFA obligatorio, token `grp` que no sirve en empresas ni plataforma); entra a cualquier empresa del grupo sin reingresar con su usuario Dueño vinculado (que solo administra la plataforma y no entra por el login normal) y vuelve con "Cambiar de empresa"; tablero del grupo; traslados entre empresas del grupo emparejados por código, con salida al enviar y entrada al recibir en la destino (faltantes, anular, kardex y costo promedio). Revisión de seguridad del arquitecto con 2 hallazgos altos corregidos | V57 | #39 |
| 037 | Ingreso sin código de empresa: el login, la recuperación y el restablecimiento de clave van solo con correo (el sistema halla la empresa por el correo); correo único en todo el sistema (columna `correo_login` con índice único, salvo los usuarios internos del super administrador); la consola y la zona del grupo ya no muestran el código (se sigue guardando por dentro) | V58 | #40 |
| Ajustes 2026-11-27 (Ventas y caja) | Ventas: quien no ve todas ve las que cobró o vendió (el vendedor-cajero no veía las que cobró sin pedido) y el consecutivo es una búsqueda "empieza por" con sugerencias, combinada con fechas y estado; el detalle de la venta se abre en una ventana flotante de vidrio centrada; Anular, Devolver y Cambiar pago salen según el permiso (`VENTA_COBRAR`, `DEVOLUCION_REGISTRAR`, `VENTA_CAMBIAR_PAGO`) y no por rol (el Dueño con turno abierto ya anula), con Anular en rojo. Mi turno: movimientos agrupados por venta con "Ver detalle" (`MovimientoCajaResponse` suma `referenciaTipo`, `referenciaId`, `consecutivo` y `totalVenta`). Componente compartido `core/ui/ventana-vidrio.ts` (Ventas, Cajas y turnos › Ver turno, Mi turno), ajustado al contenido. Barras de desplazamiento ocultas en toda la app (el desplazamiento sigue). E2E: el detalle se busca como diálogo | — | #42 |
| Docker | El proyecto de Compose y las imágenes pasan a llamarse `ferrexia` (ver "Docker" más abajo) | — | #23 |

Pendiente de la 018: revisión en Docker con el cajero y que el equipo lea `agents/specs/018-mi-turno-claro/revision-flujo-cajas.md`.

### Reunión N.° 2 (2026-11-23)
- 55 puntos observados al recorrer el sistema, agrupados en `agents/plan-reunion-2.md` y convertidos en las specs
  **016 a 035**, repartidas entre dos personas (Persona 1: ventas, caja, reportes y domicilios; Persona 2: interfaz,
  permisos, plataforma, catálogo y compras), en 4 fases.
- Decisiones nuevas **D10 a D21** en `agents/specs/README.md`, casi todas en "Recomendada". Bloquean trabajo:
  D20 (021), D10 y D18 (022), D11 (024), D15 (025), D16 (029), D13 (030), D14 (031), D19 (032), D21 (033) y D12 (035, hay
  que aclararla antes de todo).
- Numeración propuesta de migraciones en los planes: V41 (020) a V54 (035); cada rama la reserva al empezar.

### Specs: hechas y faltantes (corte 2026-11-26, para retomar tras compactar)
**Hechas y verificadas en `develop`:** 000 a 022, 028 a 033 y 036. Las últimas: 028 (V50, #31), 029 (V51, #32),
030 (V52, #33), 032 (V53, #34), 031 (V54, #35) y 033 con 036 (V55, #36, de Martin; la 033 aprobada en Docker).
034 (V56, #38), 035 (V57, #39) y 037 (V58, #40), más los ajustes de Ventas y caja (#42). A la 028 a la 032 y de la
034 a la 037 les falta la revisión en Docker (la 034 y la 035 tienen su tarea de verificación abierta por eso). Detalle en su `spec.md` (criterios marcados) y su `tasks.md`.

**Mezcladas pero sin cerrar (PR #29, rama `feature/cierre-por-denominacion` de Martin):** el código está en `develop`, pero
cada `spec.md` sigue "En construcción" y sin criterios marcados.

| Spec | Migración | Qué le falta |
|---|---|---|
| 023 Cierre por denominación | V45 | Revisión en Docker y marcar criterios |
| 024 Planes simbólicos | V46 | Revisión en Docker y marcar criterios |
| 025 Caja con permisos | V47, V48 | Ya revisada en Docker: falta la aprobación y marcar criterios |
| 026 Producto completo | V49 | **Decidir qué pasa con la unidad de un producto que ya tiene movimientos**; revisión y criterios |
| 027 Venta ágil | — | Revisión en Docker y marcar criterios |

**No falta ninguna spec de la reunión 2.** La 037 salió de la revisión del 2026-11-27. La próxima migración libre es
la V59.

No queda ninguna decisión abierta en `agents/specs/README.md` (D1 a D21 tomadas). Hay que tomarlas antes de aprobar la spec que bloquean.

### Qué sigue, en orden
1. **Revisión en Docker de lo mezclado** (con la demo sembrada en el stack `ferrexia`): 018 y 021 (cajero y supervisor),
   022 (un rol propio con PIN, quitar un permiso suelto, los usuarios de la demo ven lo mismo que antes) y 023 a 027.
   Al terminar, marcar los criterios de 023 a 027 y pasarlas a "Hecha" en el índice.
2. **Decidir la unidad de la 026** (producto con movimientos) y aprobar la 025.
3. **Revisión en Docker de la 028 a la 032 y de la 034 a la 037**, con la lista `agents/revision-docker-2026-11-27.md`
   (stack `ferrexia` en el 8088): variantes, cambio de pago y anulación de una factura de ayer, venta sin existencia que
   se regulariza al recibir, un domicilio contraentrega con vendedor, cajero y domiciliario a 360 px, la 031 (cotizar por
   enlace con las claves de prueba de Turnstile que ya están en `.env`), reportes por tipo de servicio y sede (el cajero
   sin margen), un grupo con dos empresas y una fuera (ingreso del super administrador con MFA, entrar y cambiar de
   empresa, tablero, un traslado recibido con faltante y otro anulado), el ingreso solo con correo (037) y los ajustes de
   Ventas y Mi turno. Antes: reactivar las cuentas de la demo (el administrador las desactivó el 2026-11-27).
4. Specs nuevas por definir: carga del catálogo de precios del proveedor (antes la hacía él en el portal). Quedan
   abiertas de la 035: reinicio del segundo factor ya existe, pero el super administrador no puede cambiar su propia
   clave (lo hace la plataforma al crearlo). La prueba de fuga de la 033 se puede
   reforzar (ver una solicitud real de otra empresa y crear una con un proveedor de otra empresa).
5. Pendientes menores de la 022: botones internos de algunas pantallas que usan listas de roles sueltas y los avisos por
   rol (`notificarRol`), que no llegan a quien tiene un rol propio.
6. Siguen abiertos de antes: paso 19 del backend (SMTP real, archivos por empresa, `permisos.sql`, OWASP), IA con
   cotizaciones reales, SaaS 4 y mezclar `develop` en `main`.
**Ojo:** desde la 022 todo endpoint nuevo lleva `@RequierePermiso` (catálogo en
`agents/specs/022-permisos-plantillas-rol/permisos.md`); un permiso nuevo se siembra en su migración y se da a los roles.

### Entorno local de DiegoA-01 (2026-11-28)
- Copia local en `develop` (`3baa2db`). El stack de Docker es el proyecto `ferrexia` (puerto 8088, demo sembrada el
  2026-11-27 con el `sembrar_demo.py` nuevo; el administrador desactivó las cuentas de la demo y creó
  `diegoalejandro@gmail.com`); el viejo `supply-core` quedó detenido con sus datos (credenciales viejas en
  `credenciales-docker-viejo.local.txt`). `backend/mvnw.cmd` aparece modificado solo
  por el fin de línea: no se sube. Siguen 11 ramas locales viejas ya mezcladas (`docs/progreso-2026-11-25`,
  `feature/menu-*`, `feature/inicio-categorias`, `feature/pestanas-categoria`, `feature/cajas-ocupadas`,
  `feature/pos-ajustes-rapidos`, `feature/interfaz-general`, `feature/mi-turno-movimientos`,
  `feature/permisos-plantillas-rol`, `feature/permisos-parte-b`) que se pueden borrar, más las de las specs ya
  mezcladas (028 a 037 y los arreglos).
- La base local de desarrollo (`supply_core`) ya tiene aplicadas hasta la V58 (tiene `superadmin@demo.local` y
  `cajero@demo.local`, claves en `credenciales-local.local.txt`): se levantó el backend para regenerar los
  tipos del frontend (`npm run api:tipos`), que se hace en cada spec que cambia la API.
- `gh` no está instalado: los PR se abren desde el enlace que da `git push`.
- Archivos locales que git ignora: `.env` (claves del stack, con las claves de PRUEBA de Turnstile agregadas el
  2026-11-27), `credenciales-docker.local.txt` y `.json` (cuentas de la demo nueva) y
  `backend/src/main/resources/application-local.yaml` (clave del MySQL local para `./mvnw test`), copiados del proyecto
  viejo `Proyecto Formativo Supply-core`.
- Los datos de la demo vieja quedaron en los volúmenes `supply-core_db-data` y `supply-core_storage` (stack detenido).
  Si se vuelve a levantar con el código de hoy, la V58 se detiene si encuentra correos repetidos entre empresas.
- E2E en local: `cd e2e && npm ci`; con Google Chrome instalado se puede correr con una configuración temporal que use
  `channel: 'chrome'` (no se sube) y `E2E_CREDENCIALES` apuntando a un JSON con `empresa` y `cuentas`. Las pruebas que
  recorren muchas pantallas deben navegar sin recargar: cada recarga renueva la sesión y `/api/auth/refresh` tiene un
  límite de 20 peticiones por minuto por IP.

### Docker (cambio del 2026-11-25)
- El proyecto de Compose pasó a llamarse **`ferrexia`** y las imágenes **`ferrexia-api`** y **`ferrexia-web`** (antes
  `supply-core-*`, iguales a las del proyecto viejo, y se pisaban si los dos corrían en el mismo equipo). Los volúmenes
  ahora son `ferrexia_db-data` y `ferrexia_storage`: la primera vez el stack arranca vacío y hay que sembrar la demo.
- Hoy `ferrexia` usa el 8088 (`docker compose -p ferrexia up -d --build`) y `supply-core` está detenido. Si alguna vez
  corren los dos a la vez, uno debe usar `WEB_PORT=8098` (y `PUBLIC_URL` con ese puerto). Si la construcción falla porque
  Docker no resuelve `registry-1.docker.io`, repetirla: suele pasar al segundo intento.

### Trampas nuevas de este entorno
- **Pruebas del frontend:** se corren con `npx ng test --watch=false` (o `npm test`); `npx vitest` directo falla por el
  compilador JIT de Angular. Para una carpeta: `npx ng test --watch=false --include="src/app/features/caja/**/*.spec.ts"`.
- **Build de producción local:** `npm run build` falla si el equipo no puede descargar la fuente Inter de Google Fonts
  (inlining de fuentes); el CI sí la descarga. Mientras tanto, `npx tsc -p tsconfig.app.json --noEmit` revisa los tipos.
- **PowerShell 5.1 y tildes:** `Get-Content`/`Set-Content` sin `-Encoding utf8` dañan las tildes de archivos UTF-8 sin
  BOM; editar con el editor o con Python.
- **Docker con dos stacks:** con Supply-Core y Ferrexia a la vez (dos MySQL y dos Java) Docker Desktop se cayó por
  memoria; apagar uno mientras se prueba el otro.
- **Siembra cortada a la mitad:** si `sembrar_demo.py` se interrumpe, la cuenta del dueño de la plataforma queda con MFA
  y el script ya no puede seguir; hay que empezar de cero (`docker compose down -v`, `up -d`, borrar
  `credenciales-docker.local.*`).
- **Registros del CI:** GitHub no muestra los registros sin sesión; para ver un fallo hay que abrir el job desde el
  navegador del usuario o reproducirlo en Docker.

## 9. Ferrexia: estado al 2026-12-02 por la mañana y plan a futuro (historia; manda la sección 10)

### Repositorio
- `develop` en `beaa03c` (PR #68). Los PR se mezclan con "Create a merge commit". `main` sigue en el commit inicial.
- **Abierto:** PR #66 `fix/dueno-sin-pin` (D24). Ojo: agrega la fila D24 en `agents/specs/README.md` entre D23 y D25,
  y el PR #68 cambió esa tabla después; si GitHub marca conflicto, se resuelve dejando D23, D24, D25, D26… en orden.
- La rama `feature/pedidos-formulario` (8d600f3) quedó obsoleta (la reemplazó `fix/pedidos-compacto`): se cierra sin
  mezclar.

### Hecho desde el 2026-11-28 (PR #43 a #68)
| Cambio | Qué quedó | Migración | PR |
|---|---|---|---|
| Inicio | Tarjetas de categoría en cuadros de vidrio (3 columnas) y "Requiere tu atención" pequeño debajo | — | #44 |
| Ventas | Abre solo con las ventas de hoy; el consecutivo busca en todos los días si no se tocan las fechas; botón "Hoy" (rojo cuando está activo); filtros del mismo alto | — | #45 |
| Reabastecimiento | El detalle del plan se abre en la ventana flotante de vidrio | — | #46 |
| Pedidos internos | El Dueño los atiende (`PEDIDO_INTERNO_GESTIONAR`); botones por permiso; arreglo del 500 cuando quien atiende es quien pidió | V59 | #47 |
| 038 | "Crear solicitud" desde el pedido interno (formulario prellenado, a nombre de quien pulsa); el pedido se cierra solo con la recepción total y vuelve a Pendiente si la solicitud se rechaza o cancela (D22); compras y el Dueño gestionan y cancelan solicitudes | V60, V61 | #48 |
| 039 | Pedido interno con varios productos (hasta 20 líneas) y buscador de productos propio (abre al hacer clic, "empieza por" primero) en Pedidos y Movimientos | V62 | #49 |
| Permisos | Usuarios y roles: tabla a todo el ancho; "Permisos" en ventana flotante con un interruptor por permiso (por su rol, sumado o quitado a mano) | — | #50 |
| Pedidos internos | Formulario compacto en línea; el buscador muestra el catálogo al hacer clic | — | #51 |
| Centro de costo | Aviso para quien puede hacer solicitudes sin centro de costo (chip en la tabla) y mensaje que dice dónde asignarlo | — | #52 |
| Solicitudes | Tarjetas a todo el ancho y detalle en la ventana flotante; la ventana compartida tiene encabezado (con la X) y pie de acciones fijos | — | #53 |
| Dependencias | jacoco 0.8.16, anthropic-java 2.75, openpdf 2.4.0, dependency-review v5; Dependabot ignora las versiones mayores de openpdf y anthropic-java (las 3.x rompen la compilación) | — | #54, #57 a #60 |
| D23 | El Dueño aprueba la diferencia de su propio turno, con explicación, como autoaprobación auditada | — | #61 |
| 041 | Menú en riel de íconos oscuro y barra superior en píldora en toda la app | — | #62 |
| 040 | Tablero nuevo en Reportes: Hoy/Semana/Mes, medidor contra la meta diaria (o el promedio de 30 días), ventas por hora o por día con filtro por medio, compras e inventario y panel de pendientes; meta en Gestión › Configuración | V63 | #63 |
| Riel | Ícono de Inicio; el panel de módulos se abre al pasar por el logo y empuja el contenido; módulos en acordeón; "Cerrar sesión" al pie; sin menú expandido fijo; vidrio líquido; animaciones (con `prefers-reduced-motion`) | — | #64 |
| Estilo suave | Bordes tenues, chips e íconos sin borde y botones suaves en toda la app; el e2e corre con "reducir movimiento" (las animaciones lo volvían intermitente en el CI) | — | #65 |
| D25 | El Dueño tiene todos los permisos del catálogo (menos `PORTAL_PROVEEDOR`); "Nuevo producto" e "Importar desde Excel" salen por `PRODUCTO_GESTIONAR` | V64 | #67 |
| Reunión 3 | Specs 043 a 052 con plan y tareas; decisiones D26 a D32 | — | #68 |

Mockups de referencia (artifact "Inicio Ferrexia", privado del dueño): propuesta del tablero, Inicio con borde negro y
las variantes "suave" y "mosaico".

### Reunión N.° 3 (2026-12-01): specs propuestas (por aprobar y asignar)
043 productos ágiles, 044 categorías, 045 presentaciones por producto, 046 eliminar productos y proveedores sin perder
el historial, 047 permisos "Todos" por módulo, 048 cerrar cualquier turno y operar cajas abiertas (D29, tomada),
049 reporte de anulados, 050 el Dueño aprueba su propia solicitud (D30, tomada), 051 cotizaciones y avisos al
proveedor, 052 léxico de indicadores (D32, tomada). D26, D27, D28 y D31 están "Recomendadas".

### Análisis del 2026-12-01: permisos que todavía dependen del rol
Salió de un caso real: un administrador con todos los permisos no pudo cerrar caja. Causa: el servidor solo deja cerrar
un turno a quien lo abrió (`TurnoService.java:404`) y no existe un permiso para cerrar el turno de otro (lo resuelve la
**048**, D29). El barrido encontró además:
- **Pantallas:** unas 75 decisiones con `tieneRol([...])` literal en vez de `tienePermiso` (aprobar diferencia de caja,
  editar cajas, límites y cuadre en Ventas, clientes y cartera, RFQ, catálogos, lectura de cotizaciones, aprobaciones,
  órdenes, factura y pago, recepción, movimientos de stock, despachos, reabastecimiento, informes y casi todas las
  tarjetas de Configuración). El menú y las rutas ya van por permiso.
- **Servidor:** precios exige el rol Dueño o Admin. compras aunque se tenga `PRECIO_GESTIONAR`; el tope de descuento
  sale del rol (sin rol de venta queda en 0 %); el centro de costo obligatorio solo para el rol Solicitante; D23 por el
  rol literal; aprobaciones, delegaciones y bandejas van por el rol aprobador de la política (diseño, sin permiso de
  "aprobar"); ~25 avisos (`notificarRol`) solo llegan a los roles de fábrica.
- Reglas de control que se mantienen: nadie aprueba lo suyo, el cajero cierra su turno (salvo la 048), el último
  administrador, y las excepciones del Dueño (D23, D24, D30).

### Qué sigue, en orden
1. **Mezclar el PR #66** (D24) resolviendo el conflicto de la tabla de decisiones si aparece.
2. **Revisión en Docker** de 038 a 041, el estilo suave y los arreglos del Dueño; marcar los criterios pendientes
   ("falta revisión en Docker" en el índice).
3. **Aprobar y asignar las specs de la reunión 3**, empezando por la **048** (cerrar turnos de otros, el caso real) y la
   **047** (permisos por módulo). Tomar D26, D27, D28 y D31 antes de aprobar su spec.
4. **Spec nueva: pantallas y servidor por permiso** (resto de la 022, con el análisis de arriba): cambiar las ~75
   decisiones de pantalla a `tienePermiso`, precios por `PRECIO_GESTIONAR`, un permiso de descuento sin tope para el
   Dueño, centro de costo por `SOLICITUD_GESTIONAR`, D23 por permiso y avisos a quien tiene el permiso de la función.
   Va después de la 047 para no pisarse.
5. **Cerrar lo heredado:** 023 a 027 (revisión en Docker, aprobar la 025, decidir la unidad de la 026) y la revisión en
   Docker de 028 a 032 y 034 a 037 (`agents/revision-docker-2026-11-27.md`).
6. **Siguen abiertos:** paso 19 del backend (SMTP real y dejar de registrar los cuerpos de correo, archivos por empresa,
   `permisos.sql`, OWASP, HTTPS, copias de seguridad), IA con cotizaciones reales, SaaS 4, migrar a openpdf 3 y
   anthropic-java 3 (con su spec) y mezclar `develop` en `main`.

**Regla vigente:** toda migración que cree un permiso nuevo se lo da también a `ADMIN_SISTEMA` (D25).

### Entorno local de DiegoA-01 (2026-12-02)
- Copia local en `develop`. Stack `ferrexia` en el 8088 (apagado), con la V64 aplicada; la demo sigue con las cuentas
  que desactivó el administrador; usuarios creados en Docker: `diegoalejandro@gmail.com` y `yehiron@gmail.com`
  (todos los roles). Base local `supply_core` con la V64 (cuentas en `credenciales-local.local.txt`).
- Se puede borrar la copia aparte `.claude/worktrees/agent-a0ca16d7bbca6c98a` (se usó para la 041 y para reproducir el
  e2e) y las ramas locales ya mezcladas.
- `backend/mvnw.cmd` sigue apareciendo modificado solo por el fin de línea: no se sube.

### Trampas nuevas de este entorno
- **E2E en local:** si Playwright pide otra versión del navegador, se corre con una configuración temporal que apunte a
  `%LOCALAPPDATA%/ms-playwright/chromium-1248/chrome-win64/chrome.exe` (`launchOptions.executablePath`), sin subirla.
  Para no tocar el stack del 8088: segundo stack `docker compose -p ferrexia-e2e` con `WEB_PORT=8098` y un `.env` de
  `scripts/env_de_prueba.py` en una copia aparte; al terminar `down -v`.
- **Borrar una migración no ejecutada:** correr `./mvnw clean`; si no, `target/classes` conserva la vieja y Flyway falla
  con "Found more than one migration with version N".
- **Docker con una rama a medias:** si la web se construye desde una rama y la API desde otra, pantallas como Pedidos
  internos fallan (formatos distintos); reconstruir las dos desde `develop` tras mezclar.
- **Permisos nuevos en la sesión:** tras una migración que da permisos, la persona debe cerrar sesión y volver a entrar.

## 10. Ferrexia: estado al 2026-12-02 (cierre del día) y lo que falta (historia; manda la sección 11)

### Repositorio
- `develop` en `1d928ce` (PR #75). Los PR se mezclan con "Create a merge commit". `main` sigue en el commit inicial.
- **Abierto:** rama `feature/reporte-anulados` (spec 049, commit `e8c1e46`), subida y sin mezclar. No choca con nada.
- Se cierran sin mezclar: `feature/pedidos-formulario` (obsoleta) y las ramas locales ya mezcladas.

### Hecho el 2026-12-02 (PR #66 y #69 a #75)
| Cambio | Qué quedó | Migración | PR |
|---|---|---|---|
| D24 | El Dueño no pide PIN de supervisor en sus propias acciones (anular, movimientos de caja…); queda auditado como "autorizado por el dueño (él mismo)" | — | #66 |
| PROGRESS | Sección 9 (estado y plan del 2026-12-02 por la mañana) | — | #69 |
| 048 | Permiso `TURNO_OPERAR_AJENO` ("Cerrar y operar turnos de otros"), solo del Dueño por defecto y solo él basta: cierra cualquier turno contando el efectivo y registra retiros, gastos e ingresos en cajas abiertas; pestaña "Cajas abiertas" en Cajas y turnos; "cerrado por" en los turnos (`turno_caja.cerrado_por_usuario_id`); aviso al cajero en Mi turno (`GET /api/turnos/ultimo-cerrado`); auditoría con `turnoAjeno=true` | V65 | #70 |
| 047 | Interruptor "Todos" por módulo en roles propios y en permisos por persona, con estado a medias | — | #71 |
| 043 | Productos: buscador (código, nombre y código de barras), 20 por página desde el servidor, crear y editar en la ventana de vidrio, **"Editar" arreglado** (4 causas: formulario fuera de la vista, límites más estrictos que el servidor, categoría o unidad inactiva, fecha del costo reenviada), código automático **D26** (prefijo de 3 letras de la categoría + consecutivo por empresa, `CER-0022`), alta sin fecha del costo, filtro `bajoMinimo` en el servidor | — | #72 |
| 044 | Inventario › Categorías: lista con productos activos, buscador, crear y renombrar en la ventana de vidrio; no se desactiva una categoría con productos activos (409 `CATEGORIA_CON_PRODUCTOS`) | — | #73 |
| Revisión | 043, 044, 047 y 048 revisadas en Docker; tipos de la API regenerados (`esquema.ts`) | — | #74 |
| 050 | El Dueño decide su propia solicitud de compra con observación obligatoria (400 `OBSERVACION_AUTOAPROBACION` sin ella); auditoría `autoaprobacion=true` (o `autodecision=true` al devolver o rechazar); le aparece en sus pendientes con el aviso "Es tuya"; los demás siguen con 403 (D30) | — | #75 |
| 049 | Reportes › Anulaciones: por fecha de anulación, filtros rápidos y por caja, cajero, quién anuló y sede; quién anuló, quién autorizó (PIN), motivo, mismo turno o turno cerrado; totales y por persona; detalle en ventana de vidrio; Excel y PDF; permiso `REPORTE_VENTAS_DUENO` | — | sin PR (rama subida) |

Decisiones tomadas hoy: **D24** (Dueño sin PIN), **D26** (código automático con prefijo de categoría). D29, D30 y D32
venían tomadas. Siguen "Recomendadas": **D27** (045), **D28** (046) y **D31** (051).

Pruebas en `develop` (con la 050): backend 1104 en verde (1 omitida, Gemini en vivo); frontend 498. La 049 suma 6 en el
backend y 6 en el frontend. Migraciones: 65 (V1 a V65), **próxima V66**.

### Estado de las specs de la reunión 3
| Spec | Estado |
|---|---|
| 043 productos ágiles | Hecha, revisada en Docker |
| 044 categorías | Hecha, revisada en Docker |
| 045 presentaciones por producto | Propuesta: falta tomar **D27** |
| 046 eliminar productos y proveedores | Propuesta: falta tomar **D28** |
| 047 permisos "Todos" por módulo | Hecha, revisada en Docker |
| 048 cerrar y operar turnos de otros | Hecha, revisada en Docker (ver pendientes) |
| 049 reporte de anulados | Hecha en su rama, falta PR, revisión en Docker y tipos |
| 050 el Dueño aprueba su solicitud | Mezclada (#75), falta revisión en Docker y marcarla en el índice |
| 051 cotizaciones y avisos al proveedor | Propuesta: falta tomar **D31** |
| 052 léxico de indicadores | Propuesta, lista para aprobar (D32 tomada) |

### Qué falta, en orden
1. **Mezclar la 049** (`feature/reporte-anulados`).
2. **Revisión en Docker de la 049 y la 050**: reconstruir el stack desde `develop`, probar el reporte con filtros y
   exportación, y que el Dueño apruebe una solicitud suya con observación; regenerar tipos (`npm run api:tipos`) y
   marcarlas en el índice (`agents/specs/README.md`).
3. **Pendientes chicos de la 048 y la 044** (un PR de ajustes):
   - Probar en pantalla el aviso de Mi turno con la cuenta del cajero (falta su clave en el archivo local).
   - En Turnos, con pantalla angosta, "· cerrado por" queda separado del nombre.
   - "Nueva categoría" no pone el cursor en el nombre al abrir.
   - Productos: "Sobre el máximo" filtra solo la página visible; un producto general y sus variantes pueden quedar en
     páginas distintas; sin reintento automático si dos altas simultáneas generan el mismo código (responde 409).
4. **Specs que siguen:** 052 (lista); tomar D28 y hacer la 046; tomar D27 y hacer la 045; tomar D31 y hacer la 051.
5. **Spec nueva: pantallas y servidor por permiso** (el análisis del 2026-12-01 en la sección 9): las ~75 decisiones de
   pantalla con `tieneRol` literal, precios por `PRECIO_GESTIONAR`, un permiso de descuento sin tope, centro de costo por
   `SOLICITUD_GESTIONAR`, D23 por permiso y avisos a quien tiene el permiso. Ya puede ir (la 047 está hecha).
6. **Cerrar lo heredado:** 023 a 027 (revisión en Docker, aprobar la 025, decidir la unidad de la 026) y la revisión en
   Docker de 028 a 032 y 034 a 041 (`agents/revision-docker-2026-11-27.md`).
7. **Siguen abiertos:** paso 19 del backend (SMTP real y dejar de registrar los cuerpos de correo, archivos por empresa,
   `permisos.sql`, OWASP, HTTPS, copias de seguridad), IA con cotizaciones reales, SaaS 4, migrar a openpdf 3 y
   anthropic-java 3 (con su spec) y mezclar `develop` en `main`.

**Reglas vigentes:** toda migración que cree un permiso nuevo se lo da también a `ADMIN_SISTEMA` (D25). Las excepciones
del Dueño son D23, D24 y D30; nadie más aprueba lo suyo, y el turno ajeno solo se opera con `TURNO_OPERAR_AJENO` (D29).

### Entorno local de DiegoA-01 (2026-12-02, cierre)
- Copia local en `develop`. Stack `ferrexia` en el 8088 **detenido** (`docker compose stop`, con los datos), con la
  V65 aplicada pero sin la 050 ni la 049 (se construyó antes de mezclarlas). La base local `supply_core` también tiene
  la V65 (el backend local se arrancó para regenerar los tipos).
- Datos de prueba que dejó la revisión en la demo de Docker: el turno de yehiron cerrado por el Dueño (con un retiro de
  $10.000), el Cable 12 AWG con mínimo 6, el producto `CER-0022` y la categoría inactiva "Prueba 044 renombrada".
- El segundo factor del Dueño de la demo se puede calcular desde su llave del archivo local de cuentas (script TOTP en
  la carpeta temporal de la sesión); no se sube.
- Se puede borrar la copia aparte `.claude/worktrees/agent-a0ca16d7bbca6c98a` y las ramas locales ya mezcladas.
- `backend/mvnw.cmd` sigue modificado solo por el fin de línea: no se sube.

### Trampas nuevas de este día
- **No usar `git stash`** en esta copia: `backend/mvnw.cmd` (modificado por el fin de línea) hace fallar el `stash pop`.
- **Regenerar tipos:** `npm run api:tipos` lee `http://localhost:8080/v3/api-docs`; en Docker el backend no publica
  puerto y Swagger está apagado, así que hay que arrancar el backend local (`./mvnw -o spring-boot:run`) y apagarlo al
  terminar (queda escuchando en el 8080 aunque se detenga la tarea).
- **Índice de specs y ramas en paralelo:** dos ramas que cambian filas vecinas de `agents/specs/README.md` chocan al
  mezclar; actualizar el índice en una sola rama (o después de mezclar).
- En Cajas y turnos › Turnos el filtro "Solo diferencias por aprobar" viene marcado: para ver un turno cerrado sin
  diferencia hay que quitarlo.

---

## 11. Ferrexia: estado al 2026-12-22 y lo que falta (esta sección manda sobre las anteriores)

### Repositorio
- `develop` en `4751187` (PR #114). Los PR se mezclan con "Create a merge commit". `main` sigue en el commit inicial.
- **PR abiertos: Dependabot #115 (Spring Boot 4.2.1) y #116 (springdoc 3.3.0)**, sin revisar. Los #102 (POI 6.0.1)
  y #103 (Maven wrapper 3.10.3) ya están mezclados.
- El #99 (062, V77) ya está mezclado; trajo el interruptor `MFA_ADMIN_OBLIGATORIO` en `docker-compose.yml` y
  `.env.example` (`4cfa6fb`) y el Javadoc de `subirLogo` y `EmpresaResponse` (`11b0b1d`).
- Rama de Martin `feature/indicadores-compras-cierre` (057 T9 y T10, `1315d7e`, 2026-12-04: exportación de
  indicadores, glosario y demo): está en el remoto, **sin PR todavía**. Hay que avisarle que la 059 la tomamos nosotros.
- Ramas ya mezcladas que se pueden borrar: `feature/clasificacion-productos`, `feature/clasificacion-productos-b`,
  `spec/plataforma-empresas-pagos-bodegas`, `feature/plataforma-empresas`, `feature/suscripcion-pagos`,
  `feature/presentaciones-compra`, `feature/bodegas-perfil-comercial`, `feature/proveedores-por-cuadrante` y las de las
  tandas de los PR #76 a #90. `spec/compras-estrategicas` ya no hace falta (la 059 se construyó en
  `feature/proveedores-por-cuadrante`). También ya mezcladas: `spec/centro-costo-general`, `feature/centro-costo-general`,
  `style/registrar-pago-en-empresa`, `style/ventanas-opcion-a`, `style/ocultar-sede`, `feature/grupos-mantenimiento`,
  `spec/un-solo-dueno` y `feature/un-solo-dueno`.

### Hecho del 2026-12-04 al 2026-12-15 (PR #93 a #101 y #104)
| Cambio | Qué quedó | Migración | PR |
|---|---|---|---|
| 058-A | Clasificación Kraljic y ABC-XYZ, proveedores en riesgo, fuente única, exportación; revisada en Docker (T10) | V74 | #93 |
| 058-B | Ruta de compra sugerida, reabastecimiento por clase (D48, D51), cronograma, riesgo con datos faltantes (D49). Falta solo **T14** (demo con 12 meses de historia, D52/D53) | — | #94 |
| Dependabot | OpenPDF 2.4.0 → 2.4.1 | — | #95 |
| Specs 060, 061, 062 | Reunión 5 aprobada; D54 a D59 tomadas (D54 = c: sede = empresa del grupo de la 035; NIT repetido solo dentro del grupo, anotado en `CLAUDE.md`) | — | #96 |
| 060 | Empresas y sedes desde la consola de plataforma ("Agregar sede", datos de contacto, restablecer clave y MFA del administrador), con T11-bis de la revisión. Falta **T12 (Docker)** | V75 | #97 |
| 061 | Pagos de la suscripción (solo registro), vencimiento calculado en Java, gracia de 4 días, suspensión automática, con T9-bis. Falta **T10 (Docker)** | V76 | #98 |
| 062 | Bodegas con sus productos (anexar en lote, todo o nada) y perfil comercial en tiquete y PDF, con T10-bis; interruptor `MFA_ADMIN_OBLIGATORIO`; Javadoc para doclint. Falta **T11 (Docker)** | V77 | #99 |
| 059 | Proveedores por cuadrante (tomada por DiegoA-01, antes de Martin), alcance recortado: calificación ponderada por cuadrante, puntaje mínimo, plan de mejora, en observación, calendario y percepción, precios internos y checklist de negociación. Los pesos por cuadrante para comparar cotizaciones (parte A, D41) quedan para una fase siguiente. Falta **T10 (Docker)** | V78 | #100 (`ccf26ce`) |
| Consola de Empresas (`style(plataforma)`, nivel S, sin spec) | Lista a todo el ancho con columnas NIT y Vence; el detalle en una ventana con pestañas (Datos, Suscripción y pagos, Módulos, Grupo y sedes). Solo frontend | — | #101 |
| Flujo de agentes (`chore(agentes)`) | Flujo por nivel S/M/L: `explore` opcional, `arquitecto` en trabajo L con `tasks.md` como entrega al programador, y puerta de verificación antes de cada commit (`./mvnw -q verify`, el doclint exacto del CI, `npm test` + `ng build`, prueba de fuga por tabla nueva, Docker solo con evidencia) | — | #104 |

`npm run api:tipos` ya se regeneró en la 060 a la 062 (`esquema.ts` y `modelos.ts` dejan de estar editados a mano).
Decisiones tomadas en el periodo: **D51 a D53** (058-B), **D54 a D59** (reunión 5) y, el 2026-12-11, **D42, D43, D44
y D60 a D62** (059; D41 no aplica en esta entrega). Sigue abierta **D34** (055).

Pruebas: frontend **695** en verde (consola, PR #101); backend en verde con `verify` y doclint tras la 059 (sin conteo
nuevo anotado; el último es 1463, de la 062).

Hallazgo del análisis del backend: `AccionAuditoria.SEDE_CREAR` y `SEDE_CAMBIAR_ESTADO` ya no las usa nadie desde la
060; se conservan para no romper la lectura del historial de auditoría.

### Hecho el 2026-12-15 y 2026-12-16 (PR #105 y #106)
| Cambio | Qué quedó | Migración | PR |
|---|---|---|---|
| PROGRESS e índice al 2026-12-15 (`docs:`) | Estado de los PR #93 a #104 y orden de lo que falta | — | #105 |
| Pagos de suscripción (`fix(061)`) | Un pago cubre de 1 a **120 meses** (pagos adelantados de hasta 10 años; antes 1 a 12); botones rápidos 1, 3, 6, 12, 24, 36 y 60; el formulario muestra un aviso general y el motivo bajo cada campo inválido, lleva el foco al primero y muestra el error del servidor dentro de la ventana. Spec y plan de la 061 ajustados. `verify` 1544 pruebas y frontend 699 en verde | V79 | #106 |

Aclarado con la persona (2026-12-16): la **referencia** del pago es un texto (número de la transferencia, consignación o
aprobación del datáfono), obligatoria salvo en efectivo; hoy no se adjunta la imagen del comprobante (sería una spec
aparte). El **centro de costo** no tiene nada que ver con la caja: solo lo usan las solicitudes de compra (presupuesto
por área, D21, y duplicadas), informes y exportaciones; la solicitud toma el centro del usuario.

### Hecho del 2026-12-16 al 2026-12-18 (PR #107 a #111)
| Cambio | Qué quedó | Migración | PR |
|---|---|---|---|
| Spec 063 (`docs:`) | Spec, plan y tasks del centro de costo "General" y PROGRESS al 2026-12-16 | — | #107 |
| 063 | Centro de costo "General" (`GEN`, del sistema: no se desactiva ni cambia su código) en cada empresa; quien puede solicitar queda en General (alta de empresa y sede, usuarios nuevos, permiso suelto o rol propio, migración); en Usuarios el campo de centro solo sale si la persona puede solicitar y un centro inactivo pasa a General. `verify` 1576, frontend 703. Docker: V80 aplicada, un `GEN` por empresa. Falta **T9** (crear empresa desde la consola y probar que General no se desactiva, con la sesión de la persona) | V80 | #108 |
| Registrar pago en diálogo (`style(061)`) | En la ficha de la empresa (Suscripción y pagos), "Registrar pago" abre un diálogo encima en vez de llevar a Pagos; el formulario es un componente común (`sc-registro-pago`) que usan Pagos y la ficha | — | #109 |
| Ventanas opción A (`style(ui)`) | Las 50 ventanas flotantes de todos los módulos con el mismo patrón: encabezado con estado, subtítulo y cifra; franja de datos; secciones; pie con la acción peligrosa a la izquierda (guía en `frontend/src/app/core/ui/VENTANAS.md`). La barra de pestañas de arriba se desliza de lado (flechas, desvanecido y rueda del mouse) en vez de cortarse. En la ficha de la empresa, "Editar datos", "Guardar módulos" y "Suspender" pasaron al pie | — | #110 |
| Ocultar la sede (`style(ui)`) | "Sede" sale del menú de Configuración; con un solo local, Bodegas, el detalle de bodega y Caja ya no muestran la sede y la bodega nueva queda en el único local. Por dentro no cambia nada | — | #111 |
| Dependabot | POI 6.0.1 y Maven wrapper 3.10.3 | — | #102, #103 |

Aclarado con la persona (2026-12-17 y 18):
- **Grupos y sedes:** cada sede es una empresa aparte que se cobra aparte. "Nueva empresa" es para un cliente nuevo;
  "Agregar sede" (en la ficha) cuando ese cliente abre otra. La primera vez que se agrega sede nace el grupo y el super
  administrador (dueño), que entra por `/grupo/ingreso` (hasta la 065: ahora entra por `/ingreso`) a todas sus sedes y en cada una actúa como Dueño
  (`ADMIN_SISTEMA`): crea empleados, cajas, productos, etc. Cada empleado solo ve su sede.
- **"Sede" dentro de una empresa** es solo la ficha del local (nombre, dirección y mapa) a la que pertenecen bodegas y
  cajas; desde la 060 cada empresa tiene un solo local, por eso se ocultó. La **bodega tiene su propia dirección** y una
  empresa puede tener varias (Configuración › Bodegas). Ferretería Demo conserva dos locales viejos ("Sede principal" y
  "asfcsd", de prueba): para ella la sede sigue viéndose.

### Hecho del 2026-12-18 al 2026-12-22 (PR #112 a #114)
| Cambio | Qué quedó | Migración | PR |
|---|---|---|---|
| 064 Grupos de la consola | Grupos para consultar y mantener: sin "Crear grupo" (los grupos nacen con "Agregar sede" o con el alta), buscador y filtro (Todos, Con sedes, Vacíos), tarjeta por grupo con sus sedes (estado, vencimiento, "Ver ficha", quitar), "Unir empresa" en una ventana, dueños (activar o desactivar, agregar con correo y clave dos veces), renombrar (409 `GRUPO_DUPLICADO`) y eliminar solo un grupo vacío (409 `GRUPO_CON_DATOS`). En la ficha de la empresa: pestaña "Grupo y sedes" nueva, pagos paginados y tarjetas de arriba más compactas. Falta **T7** en Docker | — | #112 |
| Spec 065 (`docs:`) | Spec, plan y tasks de un solo dueño; D68 a D74 en (a); V81 reservada | — | #113 |
| 065 Un solo dueño | Toda empresa nace con su grupo y su dueño (cuenta `usuario_grupo` vinculada a un `ADMIN_SISTEMA` interno por sede). El alta pide "Dueño de la empresa" y el correo de la empresa es opcional; "Agregar sede" ya no pide administrador (409 `SIN_DUENO` sin dueño activo). El dueño entra por `/ingreso` (MFA según `MFA_ADMIN_OBLIGATORIO`, D68), elige sede y cambia desde la barra sin clave (`/api/auth/sedes`, `.../elegir`, `.../{id}/entrar`); se retiraron `/api/grupo/**`, `/grupo/ingreso` y la zona `/grupo` (redirigen a `/ingreso`); tablero de sedes en `/app/tablero-sedes` (`GET /api/dueno/tablero`); chip "Dueño" en Usuarios y Perfil; nadie de la empresa edita ni desactiva al dueño (409 `USUARIO_DE_GRUPO`); "Restablecer clave del dueño" en la consola; solo el dueño se autoaprueba (D72). Backend 1678, frontend 766. Falta **T18** | V81 | #114 |
| Sembrado de la demo | `scripts/sembrar_demo.py` ya no edita al dueño desde Usuarios (con la 065 da 409); el dueño nace en "General" desde la 063. Con eso el job e2e pasó | — | #114 |

Notas de la 065:
- **V81 en la base de Docker local (2026-12-18):** aplicada sin errores. Respaldo previo en
  `..\respaldos-ferrexia\supply_core-antes-v81-20261218-2155.sql` (fuera del repositorio). Resultado: Empresa Demo
  S.A.S. en su propio grupo **sin dueño** (no tenía administrador; se asigna desde la consola); Ferretería Demo con
  `admin@ferreteriademo.local`; andati y andati norte en el grupo "andati" con `alejandro@gmail.com`.
- **Trampa de la V81:** si dos correos chocan entre un administrador y una cuenta de dueño, se detiene con un mensaje
  `V81: ...` sin cambiar nada. Se corrige el correo, se borra la fila fallida con
  `DELETE FROM flyway_schema_history WHERE version = '81' AND success = 0;` y se arranca de nuevo.
- **Comportamiento:** los administradores que no son el dueño perdieron la autoaprobación (D72). Sigue igual para todo
  `ADMIN_SISTEMA` el descuento sin límite en el POS (`LimiteDescuentoService`): si debe ser solo del dueño, spec aparte.
- **Correo único** entre usuarios y dueños: lo valida Java (`CorreoGlobal`), sin candado en la base.
- `esquema.ts` se editó a mano en la 064 y la 065: regenerar con `npm run api:tipos` con el backend arriba.

### Spec 063 centro de costo "General" (hecha, PR #108; resumen del diseño)
- Carpeta `agents/specs/063-centro-costo-general/` (spec, plan y tasks). **V80 reservada.** Decisiones **D63 a D67
  tomadas en (a)**. Spec en `spec/centro-costo-general` (#107) y construcción en `feature/centro-costo-general` (#108), ambas mezcladas.
- **Por qué:** hoy solo se le exige centro al rol SOLICITANTE, pero el Dueño, ADMINISTRADOR, ADMIN_COMPRAS y COMPRADOR
  también pueden solicitar (permiso `SOLICITUD_GESTIONAR`) y les sale el error `SIN_CENTRO_COSTO`.
- **Qué hace:** cada empresa tiene el centro "General" (`GEN`), marcado como del sistema (columna `centro_costo.sistema`,
  D63): no se desactiva, no se borra ni cambia su código. Se crea en el alta de empresa y en "Agregar sede"
  (`EmpresaAltaService.sembrarAdministrador`) y la V80 lo crea en las empresas existentes; si ya había un `GEN`, ese
  pasa a ser el General (D64). La V80 lo asigna solo a usuarios internos sin centro que pueden solicitar (D65).
  "General" se asigna al recibir el permiso de solicitar por cualquier vía: rol, rol propio, permiso suelto o
  super administrador del grupo (`GrupoVinculoService.vincular`) (D67); a quien no puede solicitar se le quita el centro
  al guardarlo en Usuarios, con auditoría (D66). En Usuarios el campo solo se ve si el usuario puede solicitar.
  Presupuesto, duplicadas, informes y exportaciones no cambian.
- **Avisos:** con mucha gente en "General" habrá más alertas de solicitudes duplicadas entre personas distintas (pasan
  con justificación) y un presupuesto de "General" lo comparten todos.
- **Siguiente paso:** construir T1 a T9 (programador), puerta de verificación en el hilo principal y revisión en Docker
  (T9) con las consultas del plan.

### Spec 066 prearqueo y arqueo final (en construcción en `feature/prearqueo-arqueo`, 2026-12-22)
- **Qué cambia en caja:** el "cierre ciego" se vuelve prearqueo a ciegas de los cinco medios con semáforo por medio
  ("Cuadra" / "No cuadra", sin ningún monto), hasta 2 recuentos de lo que no cuadra, soporte opcional (PDF o imagen) por
  medio y arqueo final ("Cerrar turno" o "Cerrar con diferencia"). El turno pasa a `EN_ARQUEO`: no se vende ni se mueve
  dinero y la caja y el cajero siguen ocupados. El supervisor ve todos los intentos y puede recontar (no cambia la
  diferencia oficial). `POST /cerrar` sigue sirviendo (D83; `prueba_carga.py` lo usa). **V82** reservada.
- **Hecho:** backend T1 a T10; frontend T11 a T13 (`prearqueo`, `conteo-efectivo`, `arqueo-detalle`,
  `recuento-supervisor`, Mi turno, POS, Ventas, Cajas y turnos, Cajas abiertas) y e2e T14 ajustado (sin correr Playwright
  contra el stack). `esquema.ts` y `modelos.ts` **editados a mano**: falta `npm run api:tipos` con el backend arriba.
- **Trampa de la V82:** MySQL no tiene DDL transaccional; si falla a mitad la fila de `flyway_schema_history` queda con
  `success = 0` y las sentencias hechas quedan hechas. Antes de reconstruir: respaldo (`mysqldump`) y prueba sobre
  `copia_v82` (plan §1); si falla, dejar `turno_caja` como estaba, borrar la fila con
  `DELETE FROM flyway_schema_history WHERE version = '82' AND success = 0;` y arrancar de nuevo.
- **Falta:** T16 en Docker con la sesión de la persona y marcar los criterios de aceptación.

### Estado de las specs abiertas
| Spec | Estado |
|---|---|
| 035 sedes y super administrador | Hecha (V57); **falta revisión en Docker** (requisito de las pruebas manuales de la 060) |
| 045 presentaciones | Mezclada (V67 y V73); falta Docker (orden con presentación y recepción en cajas) y marcar criterios |
| 051 cotizaciones y avisos, 052 léxico | Hechas; falta revisión en Docker |
| 055 correo y WhatsApp | Por aprobar (D34). Va **de última** y toma la **V82 o la siguiente libre** (la V69 no sirve, D50; spec, plan y tasks ya corregidos) |
| 056 Dueño aprueba su adjudicación | Mezclada (#90); falta T7 en Docker (emitir la orden y registrar el pago) |
| 057 indicadores de compras | De Martin. V70 mezclada (#91); T9 y T10 en `feature/indicadores-compras-cierre`, sin PR |
| 058 clasificación de productos | A y B mezcladas (#93, #94); falta solo T14 |
| 059 proveedores por cuadrante | **De DiegoA-01** (antes de Martin). Hecha con alcance recortado (V78) y mezclada (#100, `ccf26ce`); D42, D43, D44 y D60 a D62 tomadas (2026-12-11); la parte A (pesos de cotizaciones por cuadrante, D41) queda para una fase siguiente. Falta **T10 (Docker)** |
| 060, 061 | Hechas y mezcladas (#97, #98); falta Docker (T12 y T10) |
| 062 | Hecha y mezclada (#99); falta Docker (T11) |
| 061 (ajuste) | Pagos de hasta 120 meses mezclados (#106, V79); probar en Docker un pago de 24 meses y el aviso con 200 |
| 063 centro de costo General | Hecha y mezclada (#108, V80); falta **T9** con la sesión de la persona (crear empresa desde la consola y su primera solicitud sin `SIN_CENTRO_COSTO`; General no se desactiva) y marcar criterios |
| 064 Grupos para consultar y mantener | Hecha y mezclada (#112), sin migración; falta **T7** en Docker (botones de Grupos con evidencia) y marcar criterios |
| 065 un solo dueño | Hecha y mezclada (#114, V81 ya aplicada en la base local); falta **T18** con la sesión de la persona (ingreso del dueño con una y varias sedes, cambiar de sede, "Nueva empresa" y "Agregar sede") y marcar criterios |

### Qué falta, en orden
0. **T18 de la 065** con la sesión de la persona (http://localhost:8088, la base ya está en la V81):
   `alejandro@gmail.com` elige entre andati y andati norte y cambia de sede sin clave; `admin@ferreteriademo.local`
   entra directo como "Dueño" y en Usuarios su fila no tiene botones; en la consola, "Nueva empresa" pide "Dueño de la
   empresa" con correo de empresa opcional y "Agregar sede" ya no pide administrador. Luego marcar criterios e índice.
1. **T7 de la 064** (botones de Grupos con evidencia) y **T9 de la 063** (crear empresa desde la consola y su primera
   solicitud sin `SIN_CENTRO_COSTO`; General no se desactiva).
2. **Revisión en Docker de la reunión 5 y la 059** (desde `develop` actualizado y reconstruido):
   1. **035** (grupo y super administrador): es la base de "Agregar sede".
   2. **T12 de la 060** (alta, editar, restablecer clave y MFA, "Agregar sede" con y sin grupo, NIT repetido solo en
      el grupo).
   3. **T10 de la 061** (registrar pago, vencimiento, aviso y gracia, suspensión automática, módulo apagado fuera del
      menú).
   4. **T11 de la 062** (anexar productos a una bodega en lote, perfil comercial en tiquete y PDF).
   5. **T10 de la 059** (calificación por cuadrante, puntaje mínimo, en observación, plan de mejora, precios internos y
      checklist de negociación).
   6. Marcar criterios e índice de cada una, solo con evidencia (filas en la base o peticiones en los registros).
3. **Lo que ya venía:**
   1. 045 en Docker (orden con presentación y recepción en cajas).
   2. T7 de la 056 en Docker.
   3. 051 y 052 en Docker.
   4. PR de ajustes chicos del compañero: `ProveedorService.suspender` no revoca las sesiones del portal; aviso de Mi
      turno con la cuenta del cajero; "· cerrado por" en pantalla angosta; foco en "Nueva categoría"; "Sobre el
      máximo" filtra solo la página visible; variantes en páginas distintas; reintento del código automático;
      traslados entre empresas con `datalist` en vez de `sc-buscador-producto` (y destinos vacíos sin `grupo_id`);
      prueba NG0919 que falla solo al correr juntas `caja.spec.ts` y `turno-formularios.spec.ts`.
   5. Heredado: 023 a 027 y la revisión en Docker de 028 a 032 y 034 a 041.
4. **058 T14:** `scripts/sembrar_demo.py --historia` (D52, D53). Python sí está: se llama con `py -3` (no `python`). Requiere reiniciar la
   base de Docker con `docker compose down -v` (borra los datos de prueba): hacerlo **después** de las revisiones en
   Docker de los puntos 2 y 3.
5. **Fase siguiente de la reunión 5 (sin spec):** punto 11 (almacenamiento por empresa, va con el paso 19), punto 13
   (alertas de errores del servidor al dueño del software), punto 15 (integraciones: WhatsApp en la 055, DIAN fase
   futura, OCR, impresión directa, página web) y punto 16 (canal de novedades a las empresas). El punto 12
   (paginación de la auditoría global) ya está hecho. Cada uno necesita su spec antes de construir.
6. **Martin y la 055:** el cierre de la 057 sigue siendo de Martin (Advilmar24): que abra el PR de
   `feature/indicadores-compras-cierre`, y avisarle que la 059 la tomamos nosotros (ya mezclada, #100). La **055 va de
   última**, con la **V82** o la siguiente libre.
7. **Siguen abiertos:** paso 19 del backend (SMTP real, archivos por empresa, `permisos.sql`, OWASP, HTTPS, copias de
   seguridad), IA con cotizaciones reales, SaaS 4, migrar a openpdf 3 y anthropic-java 3, mezclar `develop` en
   `main`, error 429 de Maven Central en el CI (ver trampas). En la 064 y la 065 `esquema.ts` se editó a mano:
   regenerar con `npm run api:tipos` con el backend arriba.
8. **Revisar los PR de Dependabot** #115 (Spring Boot 4.2.1) y #116 (springdoc 3.3.0): correr el CI y mezclar si pasa.
9. **Detalle del POS visto en e2e:** "Exacto" en el cobro toma `cotizacion().totalAPagar` del servidor; si el cajero
   agrega un producto y pulsa "Exacto" antes de que llegue el nuevo cálculo, pone el total viejo (en un equipo lento
   pasa siempre; en el CI no). No es de la 065. Arreglo chico de pantalla, sin spec.

### Cómo se ve el enlace del proveedor (pregunta frecuente)
El enlace no sale de la solicitud sino de la RFQ: Compras › Cotizaciones con IA → crear la RFQ desde la solicitud
aprobada → "Abrir y enviar invitaciones". Con la RFQ **ABIERTA** aparece la tarjeta "Enlaces para cotizar" (permiso
`RFQ_GESTIONAR`) con Copiar, WhatsApp y Regenerar por proveedor. En Docker, enviar la cotización exige las claves de
Turnstile en el `.env`.

### Entorno local de DiegoA-01 (2026-12-22)
- `develop` en `4751187` con la 065; la base de Docker está en la V81 (respaldo de antes en
  `..\respaldos-ferrexia\`).
- `graphify-out/` (grafos de conocimiento del backend, frontend y agents, hechos con graphify) está en la copia local,
  sin commit y sin entrada en `.gitignore`: no subirlo por error.
- `MFA_ADMIN_OBLIGATORIO`: en `docker-compose.yml` y `.env.example` vale `true` por defecto; en el `.env` local está en
  `false` para pruebas (dueños y administradores de empresa entran sin segundo factor). La consola de plataforma
  siempre exige MFA. Desde la 065 el dueño (cuenta de grupo) sigue la misma variable: ya no hay MFA fijo del super
  administrador.
- Stack `ferrexia` en el 8088. Se apaga con `docker compose stop` (conserva los datos).
- `backend/mvnw.cmd` sigue modificado solo por el fin de línea: no se sube.
- Python está instalado pero se llama con `py -3`; `python` y `python3` abren la Microsoft Store. Para el sembrado:
  `PYTHONIOENCODING=utf-8 py -3 scripts/sembrar_demo.py`.

### Trampas nuevas
- **Docker Desktop sin DNS:** a veces no resuelve nombres y la construcción falla al bajar imágenes o dependencias.
  Reiniciar Docker Desktop o hacer `docker pull` de la imagen base antes de `docker compose up -d --build`.
- **Base adelantada:** Flyway valida que toda migración aplicada exista en el código; con la base en una versión que
  la rama no tiene, la rama falla al arrancar y en `contextLoads`. Con el #99 y el #100 mezclados, `develop` (V78) ya
  arranca contra una base en V77 o V78; la trampa vuelve con cada rama que agregue migración.
- **CI con fallas de red:** el job `e2e` falla a veces en "Instalar Playwright" (no baja los navegadores tras 3
  intentos) y el del backend a veces en "Levantar MySQL" (exit 125). No son del código: "Re-run failed jobs".
- **CI con 429 de Maven Central:** los jobs `docker` y `e2e` fallan cuando Maven Central responde 429. Arreglo
  propuesto, **no aplicado**: reintentos en `MAVEN_ARGS` de `backend/Dockerfile` y, opcional, caché `type=gha` de
  buildx en el workflow. Mientras tanto, volver a correr el job.
- **Doclint en el CI:** un método o record sin Javadoc tumba el build (pasó en la 062, `11b0b1d`); correr el
  `verify` con doclint antes de subir.
- **Migraciones fuera de orden (D50):** Flyway corre sin `outOfOrder`; un número menor que el último aplicado ya no
  entra (por eso V69, V71 y V72 no se usan). Toda spec nueva toma un número mayor que cualquiera ya aplicado (hoy V82).
- **Docker no se actualiza solo al mezclar un PR:** hay que traer la rama y reconstruir (`docker compose up -d --build
  web`). Si se construyó desde otra rama, la web muestra lo de esa rama.
- **Ancho de pantalla:** bajo 1024 px la app usa el menú de celular (botón ☰), no el riel.
- **Ventana de vidrio:** `<button pie>` solo llega al pie si es hijo directo de `sc-ventana-vidrio`; dentro de un
  `@if` con varios hermanos hay que envolverlos en `<ng-container pie>` (si no, Angular avisa NG8011).
- **Migraciones en paralelo:** al renombrar o borrar una migración, correr `./mvnw clean`; si no, `target/classes`
  conserva la vieja y Flyway falla con "more than one migration with version N".
- **Clase `barra` global:** en `styles.scss` `.barra` es la barra de progreso (6 px de alto, `overflow: hidden`); no
  usarla como nombre de una fila o un encabezado porque los aplasta (pasó en Grupos y en cotizar por enlace).
- **Sembrado y e2e:** el job e2e corre `scripts/sembrar_demo.py` antes de Playwright. Si una spec cambia lo que el
  sembrado hace por la API (pasó con la 065), e2e falla en "Sembrar la demo": correr el sembrado contra un Docker limpio
  antes de subir. Para repetirlo, borrar `credenciales-docker.local.*` y la base (`down -v`, solo en una copia aparte).
- **Pruebas de integración en el CI:** la base de pruebas del CI está vacía y no tiene usuario de plataforma (en local
  sí, el id 1). Toda prueba de integración crea sus propios datos (pasó en la 064, `48c5f18`).
- **VS Code recompila `backend/target`** mientras corre Maven y da fallos falsos ("Unresolved compilation problems"):
  correr la puerta del backend en una copia aparte o con el editor cerrado.
- **Mensajes de commit con comillas:** en PowerShell 5.1 se rompen; usar `git commit -F archivo` desde Bash.
