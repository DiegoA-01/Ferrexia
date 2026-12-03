# 056 - El Dueño aprueba su propia adjudicación (y termina la compra él solo)

**Estado:** Aprobada (2026-12-03) · **Rama:** `spec/056-dueno-aprueba-adjudicacion` (la construcción va en
`feature/dueno-aprueba-adjudicacion`) · **Depende de:** 050, 051 · **Responsable:** DiegoA-01 · **Migración:** no
· **Decisiones:** D35 = (b) un clic, D36 = sí a los tres (tomadas el 2026-12-03)

## Objetivo
Que una compra hecha de punta a punta por el Dueño (quien tiene el rol `ADMIN_SISTEMA`) no quede trabada esperando a
otra persona: adjudicar, aprobar la adjudicación, emitir la orden y registrar el pago.

Pedido de la dueña del repositorio (2026-12-03): "el Dueño tiene todos los permisos; debería poder hacer todo: crear
cotizaciones, recibirlas, adjudicarlas y mandar órdenes de pago".

## Problema de hoy
- La adjudicación 1 de la empresa 2 ($297.500) está en `PENDIENTE_APROBACION`. La adjudicó el usuario 14 (tiene
  `ADMIN_SISTEMA`, `ADMIN_COMPRAS`, `COMPRADOR`, `APROBADOR` y más). La política ADJUDICACION de la empresa (0 a sin
  tope) exige el rol `APROBADOR` y nadie más lo tiene.
- `AdjudicacionService.decidir` rechaza siempre "No puede aprobar su propia adjudicación (segregación de funciones)" y
  la bandeja `/api/adjudicaciones/pendientes` esconde las propias. La orden solo se emite con la adjudicación APROBADA,
  así que la compra no avanza.
- La misma regla "no hago lo mío" aparece más adelante en el flujo y trabaría al Dueño igual:
  - `PagoService.registrar`: no registra el pago quien pidió, aprobó, adjudicó o emitió la orden.
  - `OrdenDirectaService.emitir`: no emite la orden por contrato quien pidió la solicitud.
  - `FacturaService.aprobar`: no aprueba la factura con diferencia quien la registró.
- La 050 (D30) ya resolvió lo mismo para la solicitud: el Dueño la aprueba como **autoaprobación** con observación;
  D23 (diferencia del turno) y D24 (sin PIN) siguen el mismo criterio.

## Quién es "el Dueño"
El mismo criterio de la 050 y D23/D24: la sesión tiene el rol **`ADMIN_SISTEMA`** entre sus roles propios
(`sesion.roles()`), no por una delegación. No es "el usuario que creó la empresa": cualquier usuario con
`ADMIN_SISTEMA` cuenta (hoy en la empresa 2 son el usuario 1 y el usuario 14).

## Comportamiento

### Parte A: adjudicación (núcleo, siempre entra)
1. El Dueño puede **aprobar o rechazar su propia adjudicación** pendiente. Queda en la auditoría como
   **autoaprobación** (o autodecisión si la rechaza), igual que la 050.
2. Decidir lo propio exige **observación** (motivo), igual que la 050; sin ella, 400 `OBSERVACION_AUTOAPROBACION`.
3. El Dueño que decide lo suyo **no necesita el rol de la política** (`APROBADOR`): lo respalda ser el Dueño (igual que
   la 050). Así el usuario 1, que solo tiene `ADMIN_SISTEMA`, también puede aprobar lo que él mismo adjudique.
4. En su bandeja de Adjudicaciones le aparecen sus propias pendientes con el aviso "La adjudicaste tú: al aprobarla
   queda como autoaprobación".
5. Los demás siguen sin poder aprobar lo suyo (403), y nadie aprueba por delegación lo que adjudicó el delegante.
6. Cómo llega el Dueño a aprobar: lo decide **D35** (abajo).

### Parte B: el resto del flujo con la misma regla (según D36)
7. **Pago:** el Dueño registra el pago de una compra en la que participó; queda auditado como "registrado por el Dueño
   habiendo participado". Los demás siguen con el 403.
8. **Orden por contrato:** el Dueño emite la orden directa de su propia solicitud; queda auditado igual. Los demás
   siguen con el 403.
9. **Factura con diferencia:** el Dueño aprueba la factura que él mismo registró (ya exige motivo); queda auditado como
   autoaprobación. Los demás siguen con el 403.

### La adjudicación pendiente de hoy (id 1, empresa 2)
No se toca la base. Con la Parte A construida, el usuario 14 (que tiene `ADMIN_SISTEMA`) la ve en su bandeja y la
aprueba con observación; queda auditada como autoaprobación. Esto funciona igual con cualquier opción de D35.

## Decisiones

### D35 - ¿Cómo aprueba el Dueño su propia adjudicación? (tomada: b, un clic)
- **(a) Automática al adjudicar.** Si el Dueño adjudica y la política pide aprobación, la adjudicación nace APROBADA
  (auditada "aprobada por el Dueño al adjudicar"). Un paso menos. En contra: la política deja de tener efecto para el
  Dueño sin que él lo note; no cubre la adjudicación 1 (ya está pendiente), así que igual hace falta la aprobación
  manual; y se aparta de D30, donde el Dueño aprueba con un acto propio y un motivo.
- **(b) Un clic desde la bandeja o desde el análisis (recomendada).** La adjudicación queda PENDIENTE como hoy; el
  Dueño la aprueba con observación desde su bandeja **o desde la misma tarjeta "Adjudicación" del análisis de la RFQ**
  (botón "Aprobarla yo (autoaprobación)"), sin cambiar de pantalla. Mismo criterio que D30 y D23; cubre la
  adjudicación 1; la política sigue visible; si otro aprobador la ve primero, también puede decidirla.

**Recomendación: (b)**, con el atajo en el análisis para que sea un clic. Es lo mismo que la persona ya aprobó en la
050, no deja la política sin efecto en silencio y resuelve la pendiente de hoy con el mismo código.

### D36 - ¿La excepción del Dueño se extiende a pago, orden por contrato y factura? (tomada: sí, a los tres)
- **Recomendación: sí, a los tres** (Parte B). Son la misma regla de segregación y la persona pidió explícitamente
  "mandar órdenes de pago": sin el pago, el Dueño que adjudicó queda trabado otra vez al pagar. El riesgo que cubre la
  segregación (que un empleado se pague a sí mismo) no aplica al dueño del dinero, que es el criterio de D24.
- Alternativa: solo la Parte A ahora y la B en otra spec.
- Al tomarla, anotar en D25 que las excepciones del Dueño son D23, D24, D30, D35 y D36.

## Fuera de alcance
- **Recepción:** no tiene regla de "no recibir lo propio" (revisado en `RecepcionService`); el Dueño ya recibe.
- **Emitir la orden desde una adjudicación** (`OrdenCompraService`): no tiene regla de segregación; ya la emite quien
  tenga `ORDEN_GESTIONAR` (el Dueño lo tiene por V64).
- **Aprobar adjudicaciones ajenas sin el rol de la política:** el Dueño que no tiene `APROBADOR` sigue sin decidir lo
  que adjudicó otro. Si se quiere, se le asigna el rol `APROBADOR` desde Usuarios (es configuración, no código).
  Recomendación: dejarlo así.
- Cambiar la política de aprobación de la empresa, delegaciones o SLA.
- Aprobar la solicitud propia (ya resuelto en la 050).

## Criterios de aceptación
- [ ] El Dueño aprueba su propia adjudicación con observación; queda APROBADA, aplica los efectos (cotizaciones, RFQ,
      solicitud, avisos) y la auditoría dice `autoaprobacion=true`.
- [ ] Sin observación, el Dueño recibe 400 `OBSERVACION_AUTOAPROBACION`.
- [ ] El Dueño sin el rol `APROBADOR` (solo `ADMIN_SISTEMA`) también aprueba lo suyo.
- [ ] El Dueño puede rechazar lo suyo (auditado `autodecision=true`) y la RFQ queda CERRADA para adjudicar de nuevo.
- [ ] Un usuario sin `ADMIN_SISTEMA` sigue recibiendo 403 al aprobar lo suyo, aunque tenga `APROBADOR`.
- [ ] La bandeja del Dueño muestra sus propias pendientes con el aviso; la de los demás sigue sin mostrar las suyas.
- [ ] Ninguna empresa ve ni decide adjudicaciones de otra (prueba de fuga: 404).
- [ ] (D35 = b) Desde el análisis de la RFQ el Dueño aprueba su adjudicación pendiente sin ir a la bandeja.
- [ ] (D36 = sí) El Dueño registra el pago, emite la orden por contrato y aprueba la factura aunque haya participado;
      queda auditado; los demás siguen con 403.
- [ ] La adjudicación 1 de la empresa 2 se aprueba en Docker con el usuario 14 y la orden se emite.
