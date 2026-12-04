# Tasks 045

- [x] T1: D27 tomada al empezar (2026-12-02): presentación por producto, precio propio opcional o unidad × cantidad;
      no hizo falta unir antes la spec de unidades
- [x] T2: V67 `producto_presentacion` y `presentacion_id` en las líneas de venta y de pedido de venta
- [x] T3: Presentaciones en el producto (alta, edición, código de barras, activar y desactivar); pruebas
- [x] T4: Valor por unidad, precio sugerido y costo calculados en el servidor; precio propio solo con permiso de precios;
      pruebas
- [x] T5: Comprar y recibir por presentación (segunda parte, rama `feature/presentaciones-compra`, V73). Partida en
      T5.0 a T5.9; el detalle de cada una está en `plan.md` › "Segunda parte". Se marca cuando estén todas.
  - [x] T5.0: La persona toma D45, D46 y D47 (README) y aprueba el plan de la segunda parte. Sin esto no se programa.
  - [x] T5.1: `ConversionPresentacion` (aUnidades, enPresentaciones, precioPresentacion, exigirEntera) con
        `ConversionPresentacionTest`. Regla 1 del plan.
  - [x] T5.2: `V73__presentacion_en_compras.sql` (foto en `solicitud_compra_linea`, `rfq_linea`, `orden_compra_linea`)
        y los tres campos en las entidades. Correr `./mvnw test` contra la base de prueba para ver que Flyway la aplica.
  - [x] T5.3: Solicitud: `presentacionId` en `LineaSolicitudRequest` (con el constructor viejo), validaciones (404,
        `PRESENTACION_INACTIVA`, `PRESENTACION_UNIDAD`, `CANTIDAD_PRESENTACION_ENTERA`), cantidad en unidades + foto,
        respuesta con `cantidadPresentaciones`; pruebas en `SolicitudServiceTest`. Regla 2.
  - [x] T5.4: RFQ y orden: copiar la foto (solicitud → RFQ, RFQ → orden, nueva versión, solicitud → orden directa con
        `CalculoContrato.Linea.origen`), respuestas de RFQ y de orden con cantidad y precio por presentación; pruebas en
        `RfqServiceTest`, `OrdenServiceTest`, `OrdenDirectaServiceTest`, `ContratoServiceTest`. Reglas 3 y 4. Los montos
        de la orden no cambian: si una prueba existente de montos cambia, está mal.
  - [x] T5.5: Recepción: `enPresentaciones` en `LineaRecepcionRequest` (con el constructor viejo), conversión con la
        foto antes de repartir, `LINEA_SIN_PRESENTACION`, respuesta con `presentacionNombre` y `aceptadaPresentaciones`,
        "en cajas" en la auditoría; pruebas en `RecepcionServiceTest` y la de factura en `FacturaServiceTest`. Regla 5.
        El stock solo sube por `registrarEntradaCompra`.
  - [x] T5.6: PDF de la orden (`OrdenPdfGenerador`) con la presentación y el precio de la caja tomados de la respuesta;
        ajustar `ExportacionServiceTest` si construye `OrdenResponse.Linea`.
  - [x] T5.7: Prueba de fuga en `AislamientoEmpresasTest`: solicitud con la presentación de B → 404, con la propia →
        200 UND con foto; recepción en cajas de A suma 200 en `movimiento_inventario` de A y B no la puede recibir (404);
        limpieza de `presentacion_id` en las tres tablas antes de borrar presentaciones.
  - [x] T5.8: Frontend: `npm run api:tipos`; solicitud (selector unidad / presentación, editar devuelta), aprobaciones y
        detalle, RFQ / análisis / extracción (etiqueta), enlace del proveedor (texto y prellenado), orden (detalle y
        directa), recepción (conmutador Cajas / Unidades); pruebas en `solicitud-form.spec.ts`, recepción, orden y
        `cotizar-enlace.spec.ts`. La UI no multiplica ni divide: muestra lo que manda el servidor.
  - [x] T5.9: Javadoc en todo método nuevo o cambiado (doclint, `backend.md` › Calidad obligatoria).
- [x] T6: Vender por presentación en el POS y en el pedido de venta, también leyendo el código de barras de la caja;
      pruebas (incluida una contra MySQL real: Caja de 12 = $143.160)
- [x] T7: Prueba de fuga: otra empresa no puede usar la presentación
- [x] T7-bis: Código de barras del producto contra las presentaciones (plan › Segunda parte › regla 7):
      `codigoBarrasEnUsoPorPresentacion` (JPQL con `@TenantId`) usado en `PreciosService`, `VarianteService` y
      `ProductoService.restaurar` (incluye revisar las presentaciones del producto que se restaura); pruebas unitarias de
      los tres y, en `AislamientoEmpresasTest`, que B sí puede usar el código de una presentación de A y A no (409).
- [ ] T8: Cierre. Primera parte: `./mvnw verify` (1114 de 1115; la que falla es `contextLoads` por el historial de la base
      local), `npm test` (509), revisada en Docker (crear "Rollo de 100" y venderlo leyendo su código). Segunda parte:
      `./mvnw verify` y `npm test` en verde (anotar los números), revisión en Docker con el recorrido de `plan.md` ›
      Pruebas › Docker, marcar los criterios de `spec.md`, pasar la spec a **Hecha** en el índice del README y anotar
      el cierre en `PROGRESS.md`.
