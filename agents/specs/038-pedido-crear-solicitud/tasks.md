# Tasks 038

- [x] T1: Decidir solicitante, pedido sin producto, forma y cierre (D22, 2026-11-30)
- [x] T2: Aprobar la spec y reservar V60 (2026-11-30)
- [x] T3: `V60__pedido_interno_solicitud.sql`, entidad y DTO del pedido con la solicitud ligada
- [x] T4: `POST /api/pedidos-internos/{id}/solicitud` (crear Borrador, ligar, En gestión, aviso, auditoría); pruebas
- [x] T5: Cierre automático al registrar la recepción total; pruebas (orden directa y por adjudicación)
- [x] T6: Vuelta a Pendiente al rechazar o cancelar la solicitud; pruebas
- [x] T7: Prueba de fuga en `AislamientoEmpresasTest` y `PermisosDeMigraciones` con V60
- [x] T8: Frontend: botón en Pedidos internos, formulario de solicitud prellenado desde `?pedido=`, ruta y tipos; pruebas
- [x] T8b: V61 (`SOLICITUD_GESTIONAR` y `SOLICITUD_CANCELAR` a compras y Dueño), pantallas de solicitudes por permiso, "Enviar a aprobación" desde el pedido; pruebas
- [ ] T9: `./mvnw verify` (1062 en verde, 1 omitida), `npm test` (405), tipos regenerados y `tsc` sin errores. **Falta:** e2e del CI (corre en el PR) y revisión en Docker
- [x] T10: Verificar criterios de aceptación y actualizar el índice de specs
