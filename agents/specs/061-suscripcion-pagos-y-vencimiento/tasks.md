# Tasks 061

Detalle de cada paso en `plan.md`. Una task a la vez; se marca `[x]` solo con sus pruebas en verde.

## Antes de programar
- [x] T0a: D56 = (a) (la gracia sigue activa con aviso diario) y D57 = (a) (pago continuo desde el vencimiento; desde
      el día del pago si estaba suspendida por falta de pago) tomadas el 2026-12-10; spec y plan corregidos; V76
      reservada
- [x] T0b (2026-12-10): La persona aprueba la spec (falta, antes de construir, que la 060 esté mezclada en `develop`)

## Construcción (rama `feature/suscripcion-pagos`, V76)
- [x] T1: `V76__pagos_suscripcion.sql` (`pago_suscripcion`, `aviso_suscripcion`, `suscripcion.suspension_automatica`);
      entidades, enums y repositorios (con el bloqueo de la suscripción); `./mvnw clean`; `contextLoads` en verde
- [x] T2: `CalculoPeriodo` y `ReglaVencimiento` (reglas puras) con `CalculoPeriodoTest` y `ReglaVencimientoTest`
      escritas antes
- [x] T3: `PagoSuscripcionService` (registrar, cambiar estado, aplicar, anular, vista previa, lista, resumen,
      historial) y `PagoSuscripcionServiceTest`
- [x] T4: Suscripción en la consola: `GET /suscripcion`, `PUT /vencimiento`, `GET /{id}/pagos`; reactivar a mano
      exige vencimiento futuro; marca de suspensión manual; `PlataformaPagoController`; `AccionPlataforma` nuevas;
      pruebas
- [x] T5: Eventos obligatorios en `EventoNotificacion` y `NotificacionService` (siempre activos, fuera de la
      configuración, 409 al apagarlos); pruebas
- [x] T6: Proceso diario: `VencimientoSuscripcionJob` y `VencimientoSuscripcionPaso` (avisos idempotentes, suspensión
      bajo bloqueo, auditoría con usuario `null`, cron apagado en pruebas); `VencimientoSuscripcionPasoTest`,
      `VencimientoSuscripcionJobTest` y `VencimientoSuscripcionIntegracionTest`
- [x] T7: `vencimiento` en `/api/empresa/modulos` solo para el Dueño; fugas en `AislamientoEmpresasTest`
      (vencimiento del Dueño, token de empresa en pagos, avisos por empresa)
- [x] T8: Front de la empresa: módulos que desaparecen (menú, pestañas, Inicio), `recargarModulos` al renovar y en el
      403, franja del Dueño; Vitest
- [x] T9: Front de la consola: sección Pagos (filtros, totales, tabla, registrar con vista previa, cambiar estado,
      anular), tarjeta Suscripción e historial en el detalle, situación en la lista, textos de auditoría;
      `npm run api:tipos`; Vitest
- [x] T9-bis (revisión del arquitecto, 2026-12-10): correcciones antes de T10
  - [x] a) **Bloqueante.** `PagoSuscripcionService.cambiarEstado` y `anular` cargan el pago con `findById` ANTES de
        bloquear la suscripción; el segundo `findById` devuelve la misma instancia del contexto de persistencia (no
        relee). Dos "recibir" a la vez (doble clic) aplican el pago dos veces (vencimiento extendido 2N meses) y un
        "anular" concurrente con un "recibir" deja el pago ANULADO con el vencimiento extendido. Arreglo: sacar el
        `empresa_id` con una consulta escalar que no carga la entidad (`@Query("select p.empresaId from
        PagoSuscripcion p where p.id = :id") Optional<Long> empresaDe(Long id)` en `PagoSuscripcionRepository`),
        bloquear la suscripción y solo después `findById` del pago. Prueba unitaria: `findById` del pago se llama
        después de `bloquearPorEmpresa` (`InOrder`); si hay prueba de integración, dos hilos que reciben el mismo
        pago dejan una sola extensión.
  - [x] b) **Importante.** `EmpresaPlataformaService` escribe la suscripción sin bloqueo (`suscripcion(id)` en
        `cambiarEstado` y los demás métodos que la modifican: líneas ~411, 436, 475, 516, 589). Hibernate actualiza
        todas las columnas, así que un cambio de estado a la vez que un pago recibido o que el proceso diario
        devuelve `vence_en`/`estado`/`suspension_automatica` a lo que leyó (se pierde la extensión pagada). Arreglo:
        un `suscripcionBloqueada(id)` con `bloquearPorEmpresa` para los métodos que escriben; las lecturas siguen
        con `findByEmpresaId`. Prueba: `cambiarEstado` usa `bloquearPorEmpresa`.
  - [x] c) **Menor.** `auth.interceptor.ts`: cada 403 de contrato dispara un `GET /api/empresa/modulos` (una pantalla
        con 5 llamadas que fallan pide 5 veces). Arreglo: en `SesionService.recargarModulos` no lanzar otra si hay
        una en vuelo (bandera o `shareReplay` como `refrescando`). Vitest: dos 403 seguidos = una sola lectura.
  - [x] d) **Menor.** `PagoSuscripcionService.anular` de un pago que reactivó una empresa suspendida: el vencimiento
        vuelve al viejo pero el estado queda ACTIVA hasta las 06:30 del día siguiente (el proceso la suspende ese día
        sin aviso nuevo, porque los de gracia de ese vencimiento ya existen). Es aceptable por la spec ("el proceso
        la lleva por el ciclo normal"); solo documentarlo en el Javadoc de `anular` y en el texto de la ventana de
        anular de `pagos.html` ("si este pago reactivó la empresa, se suspenderá en la próxima revisión").
- [ ] T10: `./mvnw verify`, `npm test`; revisión en Docker (aviso previo y franja solo al Dueño, gracia sin repetir,
      pago recibido extiende, módulo apagado desaparece); marcar criterios de aceptación y el índice
