# Plan 051

Rama `feature/cotizaciones-avisos`, sacada de `develop`.

## Lo que hay hoy (revisado el 2026-12-01)
- `EnlaceCotizacionService`: crea un enlace por invitado al abrir la RFQ y lo envía por correo si el proveedor tiene;
  compras lo copia para WhatsApp; se puede regenerar.
- `RfqService.cancelar`: devuelve la solicitud a APROBADA; no avisa a los invitados (por revisar si invalida enlaces).
- Adjudicación (`compra/adjudicacion`) y orden (`compra/orden`): por revisar qué avisos salen hoy.
- Notificaciones por evento en `notificacion/` (`config_notificacion`, un evento sin fila cuenta como activo).

## Pasos
1. Recorrer el flujo en Docker con jefe de compras, comprador, aprobador y un proveedor sin cuenta; escribir
   `revision-flujo-cotizaciones.md`.
2. Eventos nuevos `RFQ_CANCELADA_PROVEEDOR`, `ADJUDICACION_GANADOR`, `ADJUDICACION_NO_SELECCIONADO` (y su fila en
   `config_notificacion` para las empresas existentes si hace falta migración).
3. Cancelar RFQ invalida los enlaces vigentes y avisa; adjudicar avisa a todos los que cotizaron.
4. Registro de avisos por proveedor visible en el detalle de la RFQ.

## Pruebas
- Cancelar invalida enlaces y avisa; adjudicar avisa a ganador y no seleccionados; sin correo no falla (queda para
  WhatsApp); fuga entre empresas.

## Lo que se hizo (2026-12-02)
- **V66** `aviso_proveedor` (empresa, proveedor, rfq u orden, evento, medio EMAIL / SIN_CORREO / CORREO_DESACTIVADO,
  destino, asunto, mensaje). Nunca guarda el enlace para cotizar.
- `AvisoProveedorService.avisar`: correo al contacto del proveedor si tiene y si la empresa no apagó el correo del evento
  (`NotificacionService.correoActivo`), al confirmar la transacción y sin deshacer nada si falla; siempre registra.
  `registrar` / `registrarDe` para lo que ya se envió por otro lado (invitación con su enlace, PDF de la orden).
- Se usa en: invitación (`EnlaceCotizacionService`), RFQ cancelada (`RfqService.cancelar`), cotización seleccionada y no
  seleccionada (`AdjudicacionService.aplicarEfectos`), orden emitida, actualizada y cancelada
  (`OrdenCompraService.avisarProveedor`) y PDF enviado (`ExportacionService.enviarOrdenAlProveedor`).
- Eventos nuevos: `COTIZACION_NO_SELECCIONADA` y `ORDEN_PDF_ENVIADO` (la columna de eventos es texto: sin migración para
  ellos). Los avisos internos al portal se conservan.
- `GET /api/rfqs/{rfqId}/avisos` (`RFQ_VER`, usuario interno): avisos de la RFQ y de las órdenes que salieron de ella.
- Pantalla: `sc-avisos-rfq` en el análisis de la RFQ, con el medio de cada aviso, "Copiar texto" y WhatsApp.
- La revisión del flujo está en `revision-flujo-cotizaciones.md` (hecha leyendo el código; Docker estaba apagado).
