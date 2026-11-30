# Plan 038

Rama `feature/pedido-crear-solicitud`, sacada de `develop` (`972887b`, con la V59) el 2026-11-30. Migración **V60**.

## Lo que hay hoy (revisado en el código el 2026-11-30)
- `pedido_interno` (V28): `producto_id` NULL, `descripcion` NULL (uno de los dos obligatorio), `cantidad` NULL, `sede_id`,
  `nota`, `estado` (PENDIENTE, EN_GESTION, ATENDIDO, DESCARTADO), `respuesta`, `atendido_por_usuario_id`, `atendido_en`.
  Sin relación con solicitudes. `PedidoInternoService.gestionar` no deja volver a PENDIENTE a mano.
- `POST /api/solicitudes` exige `SOLICITUD_GESTIONAR` (solo SOLICITANTE en V43). `SolicitudService.crear` toma el centro
  de costo del usuario de la sesión. Las líneas exigen `productoId` + `unidadMedidaId` + `cantidad`.
- Precedente: `ReordenService.crearBorrador` y `ReabastecimientoService.crearBorrador` llaman a `SolicitudService.crear`
  con su propio permiso (`REORDEN_SOLICITAR`, `REABASTECIMIENTO_SOLICITAR`).
- Cadena: `rfq.solicitud_compra_id` → `adjudicacion.rfq_id` → `orden_compra.adjudicacion_id`; orden directa con
  `orden_compra.solicitud_id`. `RecepcionService.registrar` pone la orden en RECIBIDA_TOTAL/PARCIAL. No hay eventos de
  dominio: los enganches van por llamada directa.
- Frontend: `features/solicitudes/solicitud-form.ts` no lee parámetros; `features/pedidos/pedidos.*` ya decide los botones
  por permiso (V59).

## Backend
1. **V60:** `ALTER TABLE pedido_interno ADD solicitud_compra_id BIGINT NULL` + FK a `solicitud_compra(id)` + índice. La
   solicitud es de la misma empresa (se valida en el servicio; la entidad hija hereda empresa).
2. **Entidad y DTO:** `PedidoInterno.solicitudCompraId` (actualizable). La respuesta del pedido suma `solicitudId` y
   `solicitudConsecutivo`.
3. **Crear desde el pedido:** `POST /api/pedidos-internos/{id}/solicitud` con `@RequierePermiso(PEDIDO_INTERNO_GESTIONAR)`
   y el mismo `SolicitudRequest` de siempre. El servicio (transacción única):
   - busca el pedido de la empresa (404 si no); 409 `PEDIDO_CERRADO` si está cerrado; 409 `PEDIDO_CON_SOLICITUD` si ya
     tiene una;
   - llama a `SolicitudService.crear(request)` (Borrador, a nombre y centro de costo de la sesión, validaciones de siempre);
   - liga el pedido, PENDIENTE → EN_GESTION, `atendido_por` = sesión; avisa a quien pidió (si no es él);
   - audita `PEDIDO_INTERNO_SOLICITUD` (acción nueva) con pedido y solicitud.
   - Devuelve la solicitud creada (id, consecutivo).
4. **Cierre al recibir:** en `RecepcionService.registrar`, si la orden queda RECIBIDA_TOTAL, resolver la solicitud de la
   orden (directa o por adjudicación → rfq) y llamar a `PedidoInternoService.cerrarPorRecepcion(solicitudId, orden)`:
   pedidos ligados EN_GESTION → ATENDIDO, respuesta `Llegó con la recepción de la orden <consecutivo>`, atendido por la
   sesión; aviso; auditoría.
5. **Vuelta a pendiente:** en el rechazo (`AprobacionSolicitudService`) y la cancelación (`SolicitudService.cancelar`)
   llamar a `PedidoInternoService.liberarPorSolicitud(solicitudId, "rechazada"|"cancelada", motivo)`: pedidos ligados
   abiertos → PENDIENTE, `solicitud_compra_id` = NULL, respuesta con la razón; aviso; auditoría. DEVUELTA no cambia nada.
6. Repositorio: `findBySolicitudCompraIdAndEstadoIn`.

## Frontend
- `pedidos.html`: botón "Crear solicitud" (con `PEDIDO_INTERNO_GESTIONAR`, no solo lectura, pedido abierto y sin
  solicitud) que navega a `/app/solicitudes/nueva?pedido={id}`. En "Respuesta de compras", el consecutivo de la solicitud
  con enlace.
- Ruta `/app/solicitudes/nueva`: aceptar también a quien tiene `PEDIDO_INTERNO_GESTIONAR` cuando viene `?pedido=`.
- `solicitud-form.ts`: si llega `pedido`, carga el pedido, prellena producto (si trae), cantidad y motivo, muestra el aviso
  "Desde el pedido PED-… de <persona>" y la descripción libre como referencia; al guardar llama a
  `POST /api/pedidos-internos/{id}/solicitud` en vez de `POST /api/solicitudes` y vuelve a Pedidos internos.
- Tipos regenerados (`npm run api:tipos`).

## Pruebas
- Backend (servicio): crear desde pedido con producto (Borrador, ligado, EN_GESTION, aviso); pedido cerrado → 409; ya
  ligado → 409; sin permiso → 403; el Dueño sin `SOLICITUD_GESTIONAR` sí puede.
- Recepción total cierra los pedidos ligados con aviso; recepción parcial no; orden directa y orden por adjudicación.
- Rechazo y cancelación devuelven el pedido a PENDIENTE desligado; devolución no lo toca.
- `AislamientoEmpresasTest`: crear solicitud desde un pedido de B → 404; la consulta por solicitud filtra por empresa.
- `PermisosDeMigraciones` con V60 (sin permisos nuevos).
- Frontend: el botón sale con el permiso y en pedidos abiertos sin solicitud; el formulario prellena desde `?pedido=` y
  guarda contra el endpoint del pedido; el pedido ligado muestra el consecutivo.

Verificación final: `./mvnw verify`, `npm test`, tipos regenerados, e2e del CI y revisión en Docker.
