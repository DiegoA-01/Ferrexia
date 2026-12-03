# Tasks 051

- [x] T1: Revisión del flujo en `revision-flujo-cotizaciones.md` (leyendo el código; el recorrido en pantalla queda para
      la revisión en Docker)
- [x] T2: D31 tomada al empezar (2026-12-02): invitación, cancelación y adjudicación, más las órdenes, al correo del
      proveedor y registradas
- [x] T3: V66 `aviso_proveedor`, eventos `COTIZACION_NO_SELECCIONADA` y `ORDEN_PDF_ENVIADO`, `AvisoProveedorService`;
      pruebas
- [x] T4: Cancelar una RFQ abierta avisa a cada invitado (su enlace ya no sirve porque la RFQ dejó de estar abierta);
      prueba
- [x] T5: Adjudicar avisa al ganador y a los no seleccionados; prueba
- [x] T6: Registro de avisos visible en la RFQ (`GET /api/rfqs/{id}/avisos` y `sc-avisos-rfq`); pruebas
- [x] T7: Arreglo encontrado en la revisión: los avisos de órdenes y adjudicación iban al portal desactivado (spec 031);
      ahora van al correo del proveedor
- [ ] T8: `./mvnw verify`, `npm test` (508 en verde), revisión en Docker y actualizar el índice
