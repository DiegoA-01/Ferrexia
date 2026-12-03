# Revisión del flujo de cotizaciones (spec 051, punto 19 de la reunión 3)

Revisado leyendo el código de `develop` (`86a1e1f`) el 2026-12-02. Docker estaba apagado: el recorrido en pantalla con
cada rol queda para la revisión en Docker de la spec.

## El flujo, paso a paso

| # | Paso | Quién | Dónde | Qué ve o recibe el proveedor |
|---|---|---|---|---|
| 1 | Solicitud de compra (abierta a la categoría o a proveedores específicos, spec 033) | Solicitante | Solicitudes | Nada |
| 2 | Aprobación de la solicitud (o autoaprobación del Dueño, spec 050) | Aprobador | Solicitudes | Nada |
| 3 | Crear la RFQ en borrador desde la solicitud aprobada; invitados = los elegidos en la solicitud o todos los habilitados de la categoría | Comprador | Cotizaciones › Nueva | Nada |
| 4 | Abrir la RFQ: la solicitud pasa a "En cotización" y se crea un enlace de un solo uso por invitado | Comprador | Cotizaciones | **Correo con el enlace** (si tiene correo); compras copia el enlace para WhatsApp |
| 5 | El proveedor cotiza desde el enlace, sin cuenta (con anti-bot) | Proveedor | `/cotizar/...` | La página pública de la RFQ |
| 6 | Cierre de la RFQ: manual o automático a la fecha límite; los enlaces dejan de servir | Comprador / sistema | Cotizaciones | Nada |
| 7 | Análisis (normalización y comparación, con IA si está configurada) | Comprador | Análisis | Nada |
| 8 | Adjudicación y su aprobación según la política | Comprador / aprobador | Análisis | Nada al ganador ni a los demás (ver hallazgo 1) |
| 9 | Orden de compra emitida desde la adjudicación (o directa por contrato, 18-b) | Comprador | Órdenes | Nada automático; botón "Enviar al proveedor" con el PDF |
| 10 | Respuesta del proveedor (aceptó, rechazó, en preparación, despachó): la registra compras | Comprador | Órdenes | — |
| 11 | Recepción, factura y pago | Bodega / tesorería | Recepción, Órdenes | — |
| — | Cancelar la RFQ (borrador o abierta): la solicitud vuelve a "Aprobada" | Comprador | Cotizaciones | Nada (ver hallazgo 1) |

## Hallazgos

1. **Los avisos al proveedor no llegan.** Cancelar la RFQ (`RfqService.cancelar`), seleccionar su cotización
   (`AdjudicacionService.aplicarEfectos`) y emitir, cambiar o cancelar una orden (`OrdenCompraService.avisarProveedor`)
   avisan **solo a los usuarios del portal del proveedor**. Desde la spec 031 los proveedores no tienen cuenta (sus
   usuarios quedaron desactivados), así que esos avisos no le llegan a nadie. Solo la invitación sale por correo.
   → Se corrige en esta spec (D31): todos van al correo del proveedor y quedan registrados.
2. **A los que no ganan no se les dice nada.** → Aviso nuevo "Su cotización no fue seleccionada".
3. **No hay registro de qué se le avisó a cada proveedor.** Compras no puede saber si el correo salió o si el proveedor
   no tiene correo (y hay que mandarlo por WhatsApp). → Registro de avisos en la RFQ, con el texto para copiar.
4. **Al cancelar, el enlace ya deja de servir** (la página pública exige la RFQ abierta), pero el proveedor no lo sabe
   hasta que intenta entrar. → Lo resuelve el aviso de cancelación.
5. **La solicitud no se puede cancelar mientras está en cotización** (solo la RFQ). Está bien así: cancelar la RFQ la
   devuelve a "Aprobada" y desde ahí se puede cancelar. No requiere cambio.
6. **La orden se envía al proveedor solo con el botón del PDF.** Se mantiene (el PDF es el documento formal); además, al
   emitirla sale un aviso corto automático y el envío del PDF queda en el mismo registro.

## Fuera de esta spec
- Recordatorio automático al proveedor antes de la fecha límite si no ha cotizado (posible spec nueva).
- WhatsApp automático (hoy se copia el texto; enviarlo solo requiere un proveedor de mensajería).
