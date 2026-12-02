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
