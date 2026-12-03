# Tasks 045

- [x] T1: D27 tomada al empezar (2026-12-02): presentación por producto, precio propio opcional o unidad × cantidad;
      no hizo falta unir antes la spec de unidades
- [x] T2: V67 `producto_presentacion` y `presentacion_id` en las líneas de venta y de pedido de venta
- [x] T3: Presentaciones en el producto (alta, edición, código de barras, activar y desactivar); pruebas
- [x] T4: Valor por unidad, precio sugerido y costo calculados en el servidor; precio propio solo con permiso de precios;
      pruebas
- [ ] T5: Comprar y recibir por presentación (segunda parte)
- [x] T6: Vender por presentación en el POS y en el pedido de venta, también leyendo el código de barras de la caja;
      pruebas (incluida una contra MySQL real: Caja de 12 = $143.160)
- [x] T7: Prueba de fuga: otra empresa no puede usar la presentación
- [ ] T8: `./mvnw verify` (1114 de 1115; la que falla es `contextLoads` por el historial de la base local),
      `npm test` (509), revisada en Docker (crear "Rollo de 100" y venderlo leyendo su código). Falta la segunda parte
