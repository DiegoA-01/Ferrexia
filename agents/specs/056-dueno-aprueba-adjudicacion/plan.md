# Plan 056

Rama de construcción `feature/dueno-aprueba-adjudicacion`, sacada de `develop` actualizado. **Sin migración**: la
columna `adjudicacion.aprobado_por_usuario_id` ya existe y la marca de autoaprobación va en el detalle de la auditoría
(como la 050), con las acciones que ya existen (`ADJUDICACION_DECIDIR`, `PAGO_REGISTRAR`, `ORDEN_EMITIR_DIRECTA`,
`FACTURA_APROBAR`). No se toca la base para la adjudicación 1: se aprueba desde la app.

Este plan asume **D35 = (b)** y **D36 = sí** (las recomendadas). Si la persona elige otra cosa, se corrige primero la
spec y este plan (ver "Si D35 = (a)" y "Si D36 = no" al final).

## Lo que hay hoy (revisado el 2026-12-03 en `develop` bc018f2)
- `AdjudicacionService.decidir` (≈208-244): 403 si `a.getUsuarioId().equals(sesion.id())`; luego
  `delegaciones.autorizar(sesion, rol, a.getUsuarioId())` exige el rol de la política o una delegación.
- `AdjudicacionService.pendientes` (≈279) llama `adjudicacionRepository.pendientesPara(roles, usuarioId, pageable)`;
  la JPQL (≈68-76) tiene `a.usuarioId <> :usuarioId`.
- `DecisionAdjudicacionRequest`: `aprobar` obligatorio; observaciones obligatorias solo al rechazar.
- Precedente exacto: `AprobacionSolicitudService.decidir` (≈104-121) y `SolicitudCompraRepository.pendientesPara`
  (≈128-148) de la 050. **Copiar ese criterio**: Dueño = `sesion.roles().contains(Roles.ADMIN_SISTEMA)` (roles
  propios; nunca `rolesEfectivos`, que suma los delegados).
- `PagoService.registrar` (≈159-164): 403 si el usuario está en `involucrados(o, versiones)`.
- `OrdenDirectaService.emitir` (≈108-111): 403 si es el solicitante.
- `FacturaService.aprobar` (≈198-202): 403 si registró la factura.
- Front: `features/adjudicaciones/adjudicaciones.{ts,html}` (bandeja, `esMia`, `puedeDecidir`),
  `features/cotizaciones/analisis.{ts,html}` (tarjeta "Adjudicación", ≈141-172), `core/servicios/adjudicaciones.service.ts`
  (`decidir(id, aprobar, observaciones)`). Precedente de aviso: `features/solicitudes/aprobaciones.{ts,html}`.

## Backend

### B1. `AdjudicacionService.decidir` (Parte A)
```java
boolean propia = a.getUsuarioId().equals(sesion.id());
// D35/056: solo el Dueño decide lo suyo (autoaprobación), explicándolo; los demás siguen sin poder
boolean autoaprobacion = propia && sesion.roles().contains(Roles.ADMIN_SISTEMA);
if (propia && !autoaprobacion) { throw new AccesoDenegadoException("No puede aprobar su propia adjudicación (segregación de funciones)"); }
if (autoaprobacion && (req.observaciones() == null || req.observaciones().isBlank())) {
    throw new ParametroInvalidoException("OBSERVACION_AUTOAPROBACION",
            "Para decidir su propia adjudicación explique el motivo en las observaciones");
}
```
- El orden de validaciones queda: bloquear → existe (404) → estado PENDIENTE (409 `TRANSICION_INVALIDA`) → propia /
  autoaprobación → observación → rol.
- La búsqueda de la política (`politicaRepository.findWithRolById`) se mantiene (si falta, `IllegalStateException`
  como hoy), pero `delegacionId = autoaprobacion ? null : delegaciones.autorizar(...)`: el Dueño que decide lo suyo **no
  pasa por `autorizar`** (no necesita `APROBADOR`), igual que la 050.
- Auditoría `ADJUDICACION_DECIDIR`: agregar al detalle `"; autoaprobacion=true"` si aprueba o `"; autodecision=true"`
  si rechaza (mismos textos que la 050).
- Lo demás (efectos al aprobar, aviso al rechazar) no cambia. Al aprobar, `aplicarEfectos` notifica a `a.getUsuarioId()`
  (el mismo Dueño): se deja así, es inofensivo.
- Actualizar el Javadoc de la clase (la viñeta "Nadie aprueba su propia adjudicación" → "salvo el Dueño, D35") y del
  método (`@throws ParametroInvalidoException` con `OBSERVACION_AUTOAPROBACION`; `@throws AccesoDenegadoException` "salvo
  el Dueño").

### B2. Bandeja (Parte A)
- `AdjudicacionRepository.pendientesPara`: nuevo parámetro `@Param("esDueno") boolean esDueno` y JPQL:
```
select a from Adjudicacion a
where a.estado = ...PENDIENTE_APROBACION
  and ((a.usuarioId <> :usuarioId
        and a.politicaAprobacionId in (select p.id from PoliticaAprobacion p where p.rolAprobador.codigo in :roles))
       or (a.usuarioId = :usuarioId and :esDueno = true))
```
  Las propias del Dueño salen aunque la política pida un rol que no tiene (el usuario 1 solo tiene `ADMIN_SISTEMA`).
  Javadoc del método actualizado.
- `AdjudicacionService.pendientes`: pasar `sesion.roles().contains(Roles.ADMIN_SISTEMA)`. Javadoc: "sin las propias,
  salvo las del Dueño (D35)".
- La consulta es JPQL sobre una entidad con `@TenantId`: Hibernate agrega `empresa_id`. Igual se prueba la fuga (P6).

### B3. Pago (Parte B, D36)
`PagoService.registrar`:
```java
boolean participo = involucrados(o, versiones).contains(usuario.id());
boolean porDueno = participo && usuario.roles().contains(Roles.ADMIN_SISTEMA);
if (participo && !porDueno) { throw new AccesoDenegadoException(...mismo texto...); }
```
- Auditoría `PAGO_REGISTRAR`: sumar `"; porDueno=true"` cuando `porDueno`.
- No pide observación extra (el pago ya lleva método, valor, fecha y referencia). El resto de reglas (saldo, tipo,
  anticipo, factura cuadrada) **no cambian**: el dinero lo sigue calculando y validando Java.
- Javadoc de la clase (viñeta de segregación: "salvo el Dueño, D36") y `@throws` del método.

### B4. Orden por contrato (Parte B, D36)
`OrdenDirectaService.emitir`: si es el solicitante y tiene `ADMIN_SISTEMA`, sigue; si no, 403 como hoy. Auditoría
`ORDEN_EMITIR_DIRECTA`: sumar `"; porDueno=true"` cuando aplica. Javadoc de la clase (lista de reglas) y del método.

### B5. Factura con diferencia (Parte B, D36)
`FacturaService.aprobar`: si la registró y tiene `ADMIN_SISTEMA`, sigue (el motivo ya es obligatorio); si no, 403.
Auditoría `FACTURA_APROBAR`: sumar `"; autoaprobacion=true"`. Javadoc del método.

### Reglas de oro que aplican
- Sin endpoints nuevos: no hace falta `@RequierePermiso` nuevo. (Nota: `GET /adjudicaciones/pendientes` y
  `POST /adjudicaciones/{id}/decision` no llevan `@RequierePermiso` porque deciden por rol de la política en el Service;
  no se cambia aquí.)
- Dinero: ningún cálculo nuevo; solo se relaja quién puede actuar.
- Empresa: no hay SQL nativo nuevo; la JPQL va filtrada por `@TenantId`; prueba de fuga en `AislamientoEmpresasTest`.
- Auditoría: toda excepción del Dueño queda marcada en el detalle.
- Todo método tocado conserva o actualiza su Javadoc.

## Frontend

### F1. Bandeja de adjudicaciones (`features/adjudicaciones/adjudicaciones.{ts,html}`)
- `esDueno = computed(() => this.sesion.tieneRol(['ADMIN_SISTEMA']))` (como `aprobaciones.ts` de la 050; es regla de
  quién es el usuario, permitido por D33).
- `autoaprobacion = computed(() => esMia() && esDueno())`.
- `puedeDecidir`: `PENDIENTE_APROBACION && (!esMia() || esDueno()) && !soloLectura()`.
- Si `esMia() && !esDueno()`: el aviso actual ("La adjudicaste tú: la aprueba otra persona").
- Si `autoaprobacion()`: aviso "La adjudicaste tú: al aprobarla queda como autoaprobación. Escribe el motivo en las
  observaciones para poder decidir." y etiqueta del campo "Observaciones (obligatorias)"; los botones Aprobar y Rechazar
  quedan deshabilitados mientras la observación esté vacía (y `decidir()` avisa si llega vacía, como la 050).
- "Quién la aprueba": si `autoaprobacion()`, "Tú, como dueño de la empresa (autoaprobación)".
- Quitar el `!esMia() &&` de los dos botones del pie (ya lo cubre `puedeDecidir`).

### F2. Atajo en el análisis (`features/cotizaciones/analisis.{ts,html}`, D35 = b)
- En la tarjeta "Adjudicación", rama `PENDIENTE_APROBACION`: si `adj.usuarioId === sesion.usuario()?.id` y la sesión
  tiene `ADMIN_SISTEMA` y no es solo lectura, en lugar del aviso actual mostrar:
  - texto "La adjudicaste tú. Como dueño puedes aprobarla ahora; queda como autoaprobación.";
  - `textarea` de observaciones (máx. 500, obligatoria);
  - botones "Aprobarla yo" y "Rechazarla" (deshabilitados sin observación o mientras trabaja).
- Llamar al servicio de adjudicaciones (`AdjudicacionesService.decidir`; inyectarlo en `analisis.ts`). Al responder,
  `this.adjudicacion.set(r)`; si quedó APROBADA aparece el formulario "Emitir la orden" que ya existe (llamar a
  `cargarBodegas()`, como hace `cargar()` cuando la adjudicación llega APROBADA; no duplicarlo). Avisos con `Avisos`.
- Para los demás, el aviso de hoy sin cambios.

### F3. Textos
- `core/servicios/adjudicaciones.service.ts`: Javadoc de `decidir` ("salvo el Dueño, como autoaprobación").
- Pago, orden por contrato y factura: el front hoy no esconde botones por participación (lo decide el backend), así que
  no hay cambio de pantalla; solo verificar en Docker que el 403 ya no sale para el Dueño.

## Pruebas

### Backend unitarias
**`AdjudicacionServiceTest`** (ampliar el helper `sesion(id, rol)` para aceptar varios roles):
- P1 `elDuenoApruebaSuPropiaAdjudicacionComoAutoaprobacion`: adjudica el 14 con `ADMIN_SISTEMA` (política con
  `APROBADOR`); decide el mismo 14 con observación → APROBADA, efectos aplicados (cotización SELECCIONADA, RFQ
  ADJUDICADA), `aprobadoPorUsuarioId = 14`, `delegaciones.autorizar` **nunca** llamado, auditoría con
  `autoaprobacion=true` (capturar el detalle con `ArgumentCaptor`).
- P2 `elDuenoSinObservacionRecibe400`: misma situación sin observación → `ParametroInvalidoException` con código
  `OBSERVACION_AUTOAPROBACION`; la adjudicación sigue PENDIENTE.
- P3 `elDuenoSinRolAprobadorTambienApruebaLoSuyo`: sesión solo con `ADMIN_SISTEMA` → APROBADA.
- P4 `elDuenoRechazaLoSuyo`: rechaza con observación → RECHAZADA, RFQ sigue CERRADA, auditoría `autodecision=true`.
- P5 `unNoDuenoSigueSinAutoaprobar`: adjudica y decide el mismo usuario con `APROBADOR` (sin `ADMIN_SISTEMA`) → 403
  `AccesoDenegadoException`, nada cambia. Mantener verde `conPoliticaQuedaPendienteYSoloDecideElRolSinSegregacion`.
- P5b `elDuenoNoApruebaLoAjenoSinElRol`: el Dueño (solo `ADMIN_SISTEMA`) decide la de otro → 403 por rol (sin cambio).
- P5c bandeja: `pendientes` pasa `esDueno = true` para `ADMIN_SISTEMA` y `false` para los demás (verificar el argumento
  al repositorio mockeado).

**`PagoServiceTest`** (D36):
- `elDuenoRegistraElPagoAunqueHayaParticipado`: el que adjudicó tiene `ADMIN_SISTEMA` → REGISTRADO, auditoría con
  `porDueno=true`; las reglas de saldo siguen (un valor mayor al saldo sigue dando `PAGO_EXCEDE_SALDO`).
- Mantener `segregacionDeFunciones` (no Dueño → 403).

**`OrdenDirectaServiceTest`** (D36): el Dueño emite la orden de su propia solicitud (auditoría `porDueno=true`); el
solicitante sin `ADMIN_SISTEMA` sigue con 403.

**`FacturaServiceTest`** (D36): el Dueño aprueba la factura que registró (auditoría `autoaprobacion=true`); el que la
registró sin `ADMIN_SISTEMA` sigue con 403.

### Repositorio y fuga (MySQL real, `AislamientoEmpresasTest`)
- P6 `laBandejaDelDuenoIncluyeSusAdjudicacionesYNoLasDeOtraEmpresa`: insertar (JDBC con `empresa_id`, como las pruebas
  vecinas) una adjudicación PENDIENTE del Dueño de A y otra de B. El Dueño de A, en `GET /api/adjudicaciones/pendientes`,
  ve la suya y no la de B; `POST /api/adjudicaciones/{idB}/decision` → 404. Un usuario de A sin `ADMIN_SISTEMA` no ve su
  propia pendiente. Si montar la adjudicación completa es muy costoso, reutilizar el armado de la prueba ≈1076
  (anticipo y pago final) o la de ≈225-232 (orden con `adjudicacion_id`), que ya insertan datos de compra.

### Frontend
- `adjudicaciones.spec.ts`: (a) Dueño con su propia pendiente ve el aviso de autoaprobación y los botones, deshabilitados
  sin observación; con observación llama `decidir`. (b) No Dueño con su propia pendiente ve el aviso de "la aprueba otra
  persona" y sin botones (ya existe; mantener).
- `analisis.spec.ts` (no existe; crearlo en `features/cotizaciones/`): Dueño con adjudicación propia
  PENDIENTE ve "Aprobarla yo"; al aprobar se muestra "Emitir la orden". Otro usuario ve el aviso de hoy.

### Cierre
- `cd backend && ./mvnw verify` (incluye doclint) y `cd frontend && npm test`.
- Docker: reconstruir; con el usuario 14 abrir la RFQ de la adjudicación 1, "Aprobarla yo" con motivo, emitir la orden,
  registrar un anticipo; revisar la auditoría (`autoaprobacion=true`, `porDueno=true`). Con un usuario sin
  `ADMIN_SISTEMA` comprobar que sigue el 403.

## Si D35 = (a)
Además de todo lo anterior (la (b) sigue haciendo falta para la adjudicación 1): en `adjudicar`, si hay política y la
sesión tiene `ADMIN_SISTEMA`, poner `aprobadoPorUsuarioId = sesión`, `aprobadoEn = ahora`, estado APROBADA,
`aplicarEfectos(a)` y auditar `ADJUDICACION_CREAR` con `"; autoaprobacion=alAdjudicar"`; sin aviso al rol aprobador.
Prueba: el Dueño adjudica con política → nace APROBADA. Se quita F2.

## Si D36 = no
Se quitan B3, B4, B5, sus pruebas y el criterio de aceptación de la Parte B; quedan para otra spec.
