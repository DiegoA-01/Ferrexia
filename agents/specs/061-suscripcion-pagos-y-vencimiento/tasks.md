# Tasks 061

Detalle de cada paso en `plan.md`. Una task a la vez; se marca `[x]` solo con sus pruebas en verde.

## Antes de programar
- [x] T0a: D56 = (a) (la gracia sigue activa con aviso diario) y D57 = (a) (pago continuo desde el vencimiento; desde
      el día del pago si estaba suspendida por falta de pago) tomadas el 2026-12-10; spec y plan corregidos; V76
      reservada
- [x] T0b (2026-12-10): La persona aprueba la spec (falta, antes de construir, que la 060 esté mezclada en `develop`)

## Construcción (rama `feature/suscripcion-pagos`, V76)
- [ ] T1: `V76__pagos_suscripcion.sql` (`pago_suscripcion`, `aviso_suscripcion`, `suscripcion.suspension_automatica`);
      entidades, enums y repositorios (con el bloqueo de la suscripción); `./mvnw clean`; `contextLoads` en verde
- [ ] T2: `CalculoPeriodo` y `ReglaVencimiento` (reglas puras) con `CalculoPeriodoTest` y `ReglaVencimientoTest`
      escritas antes
- [ ] T3: `PagoSuscripcionService` (registrar, cambiar estado, aplicar, anular, vista previa, lista, resumen,
      historial) y `PagoSuscripcionServiceTest`
- [ ] T4: Suscripción en la consola: `GET /suscripcion`, `PUT /vencimiento`, `GET /{id}/pagos`; reactivar a mano
      exige vencimiento futuro; marca de suspensión manual; `PlataformaPagoController`; `AccionPlataforma` nuevas;
      pruebas
- [ ] T5: Eventos obligatorios en `EventoNotificacion` y `NotificacionService` (siempre activos, fuera de la
      configuración, 409 al apagarlos); pruebas
- [ ] T6: Proceso diario: `VencimientoSuscripcionJob` y `VencimientoSuscripcionPaso` (avisos idempotentes, suspensión
      bajo bloqueo, auditoría con usuario `null`, cron apagado en pruebas); `VencimientoSuscripcionPasoTest`,
      `VencimientoSuscripcionJobTest` y `VencimientoSuscripcionIntegracionTest`
- [ ] T7: `vencimiento` en `/api/empresa/modulos` solo para el Dueño; fugas en `AislamientoEmpresasTest`
      (vencimiento del Dueño, token de empresa en pagos, avisos por empresa)
- [ ] T8: Front de la empresa: módulos que desaparecen (menú, pestañas, Inicio), `recargarModulos` al renovar y en el
      403, franja del Dueño; Vitest
- [ ] T9: Front de la consola: sección Pagos (filtros, totales, tabla, registrar con vista previa, cambiar estado,
      anular), tarjeta Suscripción e historial en el detalle, situación en la lista, textos de auditoría;
      `npm run api:tipos`; Vitest
- [ ] T10: `./mvnw verify`, `npm test`; revisión en Docker (aviso previo y franja solo al Dueño, gracia sin repetir,
      pago recibido extiende, módulo apagado desaparece); marcar criterios de aceptación y el índice
