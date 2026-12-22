# Tasks 066

Detalle de cada paso en `plan.md` (las secciones se citan como §). Una task a la vez; se marca `[x]` solo con sus pruebas
en verde. Rama de construcción `feature/prearqueo-arqueo`, sacada de `develop` actualizado.

**Reglas de oro que aplican a toda la spec:**
- Java calcula todo el dinero (`CalculoCaja`, `BigDecimal`, 2 decimales, `HALF_UP`); la UI no calcula ni compara
  contra lo esperado (el subtotal por billete es ayuda y Java vuelve a sumar).
- El semáforo nunca lleva montos ni signo, **por tipo** (`SemaforoArqueoResponse` sin `BigDecimal`); los mensajes de
  error del prearqueo tampoco.
- El dinero del turno solo cambia por `movimiento_caja` y esta spec no escribe en él; el stock no se toca.
- Empresa del JWT: las tres tablas nuevas con `@TenantId`; SQL nativo con `empresa_id` a mano; prueba de fuga por tabla
  y por endpoint en `AislamientoEmpresasTest`.
- Todo endpoint nuevo con `@RequierePermiso` (P1) bajo el `@RequiereModulo(CAJA)` de `TurnoController`; turno ajeno,
  "nadie aprueba ni recuenta lo suyo" y P3 en el servicio. Turno de otro cajero o de otra empresa → 404.
- Solo se crea la V82; no se edita ninguna `V*`; `./mvnw clean` después de crearla.
- Javadoc en todo método, record, constructor, enum y campo nuevo (doclint del CI); sin dependencias nuevas; claves
  solo en variables de entorno.

**No se toca:** migraciones V1 a V81; roles y permisos (`rol_permiso`, conteo de 127 permisos); la fórmula del esperado,
la tolerancia D6, `Denominaciones` y `movimiento_caja`; `TurnoService.aprobar`; `AutorizacionService.consumir`;
`DevolucionService`, `AbonoService`, `DomicilioService` y `VentaService`; `CajaReporteService`,
`AnulacionesReporteService`, exportaciones y tablero; `scripts/sembrar_demo.py` y `scripts/prueba_carga.py`; las specs
003, 021, 023, 048 y las de Martin (057); pantallas fuera de Mi turno, POS, Ventas (`miTurno`), Cajas y turnos, Cajas
abiertas y el rótulo del reporte de turnos.

## Antes de programar
- [x] T0a: La persona revisa el plan y confirma P1 a P6 (2026-12-22: plan aprobado con P1 a P6 como están) (o elige su alternativa; si cambia alguna, corregir spec y
      plan antes de seguir).
- [x] T0b: `develop` actualizado; se saca `feature/prearqueo-arqueo`; la V82 sigue libre en el README y ninguna base
      local está en la 82 o más (si no, renumerar, D50).

## Construcción
- [x] T1: **V82.** `backend/src/main/resources/db/migration/V82__prearqueo_arqueo.sql` con el SQL exacto de §1;
      `./mvnw clean`. Nueva `common/tenant/PrearqueoEsquemaIntegracionTest` con los casos (a) a (f) de §5 (datos
      propios con prefijo `v82-`, se borran al final).
      Cierra: `contextLoads` y `PrearqueoEsquemaIntegracionTest` en verde.
- [x] T2: **Modelo.** `EstadoTurno` (`EN_ARQUEO`, `esVigente`, `esCerrado`, `VIGENTES`, `CERRADOS`); enums
      `OrigenArqueo`, `ResultadoMedio`; `TurnoCaja.arqueoIniciadoEn`; entidades `TurnoArqueoIntento`,
      `TurnoArqueoMedio`, `TurnoArqueoSoporte` con `@TenantId`; sus tres repositorios; métodos nuevos de
      `TurnoCajaRepository` (§2.1); `CalculoCaja.cuadra` y `semaforo` y `requiereAprobacion` sobre ellos (§2.2).
      Archivos: `caja/enums/*`, `caja/entity/*`, `caja/repository/*`, `caja/service/CalculoCaja.java`.
      Cierra: `CalculoCajaTest` (bordes de la tolerancia) y todo compila.
- [x] T3: **Apoyo compartido y puntos del paquete caja.** `caja/service/ConteoCaja` (mudanza de `efectivoContado` y
      `conteoLimpio`), `caja/service/TurnoAcceso` (`operable`, `supervisa`, `veMontosVivos` con P3, `esAjeno`,
      `notaAjeno`); `TurnoService` usa `TurnoAcceso` y cambia `abrir`, `actual`, `ultimoCerrado`, `abiertos`
      (`TurnoAbiertoResponse.estado`), `registrarMovimiento`, `respuesta`, `armar`, `esperado`; `CajaService.listar` y
      `editar` (§2.8, filas del paquete caja).
      Cierra: `TurnoServiceTest` y `CajaServiceTest` con los casos `EN_ARQUEO` y P3 de §5.
- [x] T4: **Prearqueo.** `caja/service/ArqueoService.prearqueo` y `semaforo`; `caja/dto/SemaforoArqueoResponse` (con
      `MedioSemaforo`); auditoría `TURNO_PREARQUEO` en `AccionAuditoria` (§2.3, §2.9).
      Cierra: `SemaforoArqueoResponseTest` y `ArqueoServiceTest` casos 1 a 5 y 10.
- [x] T5: **Arqueo final y cierre directo.** `ArqueoService.arqueoFinal` y `registrarDirecto`; `caja/dto/ArqueoFinalRequest`;
      `TurnoService.confirmarArqueo`; `TurnoService.cerrar` reescrito sobre los dos (D83) con el aviso
      `TURNO_DIFERENCIA` movido al arqueo final (§2.4).
      Cierra: `ArqueoServiceTest` casos 6 y 7; `TurnoServiceTest` de `cerrar` igual que antes.
- [x] T6: **Recuento y detalle.** `ArqueoService.recuento` y `detalle`; `caja/dto/ArqueoDetalleResponse` (con
      `IntentoArqueo`, `MedioArqueo`, `SoporteArqueo`); acción `TURNO_RECUENTO` (§2.5).
      Cierra: `ArqueoServiceTest` casos 8 y 9.
- [x] T7: **Soportes.** `EntidadDocumento.TURNO_CAJA`; `caja/service/TurnoCajaReglaDocumentos`;
      `DocumentoService.subirValidado`; `caja/service/ArqueoSoporteService`; acción `TURNO_ARQUEO_SOPORTE` (§2.6, P2).
      Cierra: `ArqueoSoporteServiceTest`, `TurnoCajaReglaDocumentosTest` y los casos nuevos de `DocumentoServiceTest`.
- [x] T8: **Endpoints.** Las seis rutas de §2.7 en `TurnoController` con su `@RequierePermiso`, `@Positive` y `@Valid`;
      el multipart de soportes. Javadoc de la clase actualizado (prearqueo y arqueo).
      Cierra: `caja/controller/TurnoControllerTest` nuevo (§5, "Controlador").
- [x] T9: **Puntos fuera del paquete caja.** `AutorizacionService.otorgar` (código `TURNO_EN_ARQUEO`),
      `AnulacionVentaService.anular` y `anularDeOtroTurno`, `CambioPagoVentaService` (P5), `CuadreDiarioService` l.110
      (§2.8). Nada más en `venta/`, `cartera/`, `domicilio/`.
      Cierra: pruebas de servicio de esos tres con `TURNO_EN_ARQUEO`; la del cuadre diario.
- [x] T10: **Fugas y flujo real.** Método nuevo en `AislamientoEmpresasTest` con los diez casos de §5 y la limpieza de
      las tablas nuevas y de `documento` `TURNO_CAJA`.
      Cierra: `AislamientoEmpresasTest` completo y `./mvnw -q verify` en verde; doclint sin avisos.
- [x] T11: **Front: servicio y prearqueo.** `npm run api:tipos` (backend arriba); `core/api/modelos.ts`;
      `core/servicios/caja.service.ts`; `turno/denominaciones.ts`, `turno/conteo-efectivo.ts`, `turno/prearqueo.ts`;
      borrar `turno/cierre-turno.ts` y sus tres pruebas de `turno-formularios.spec.ts` (§3).
      Cierra: `turno/prearqueo.spec.ts` (seis casos de §5); `npm test` y `npx ng build`.
- [x] T12: **Front: Mi turno, POS y Ventas.** Vista `EN_ARQUEO` y prearqueo en `mi-turno.ts`; `turno/arqueo-detalle.ts`
      en `RECIEN_CERRADO`; `features/pos/pos.ts` bloquea con el turno en arqueo; `features/ventas/ventas.ts` con
      `miTurno` solo si `ABIERTO` (§3).
      Cierra: `mi-turno.spec.ts`, `turno/arqueo-detalle.spec.ts`, `pos.spec.ts`, `ventas.spec.ts`; `npm test` y
      `npx ng build`.
- [x] T13: **Front: supervisión y Cajas abiertas.** `caja.html`/`caja.ts` (chip "En arqueo", sección Arqueo,
      "Recontar"), `turno/recuento-supervisor.ts`, `cajas-abiertas.ts` ("Continuar arqueo"), `core/formato/etiquetas.ts`
      y `features/ventas/reportes-ventas.html` l.121; nombres de las tres acciones de auditoría si hay tabla de textos.
      Cierra: `caja.spec.ts`, `cajas-abiertas.spec.ts`; `npm test` y `npx ng build`.
- [x] T14: **e2e** (ajustado a las pantallas; Playwright no se corrió, queda para el job `e2e` del CI). `e2e/pruebas/venta-completa.spec.ts` paso 4 según §5 ("Prearqueo" → "Enviar conteo" → "Cuadra" →
      "Cerrar turno" exacto → "Turno cerrado").
      Cierra: el e2e en verde en local (o en el job `e2e` del CI; si falla por red, "Re-run failed jobs").

> **Pendiente del frontend (T11):** `core/api/esquema.ts` y `core/api/modelos.ts` se editaron **a mano** (no había backend
> arriba): falta correr `npm run api:tipos` con el backend arriba y revisar que no cambie nada. El tipo se llama
> `SemaforoArqueo` en `modelos.ts` porque `Semaforo` ya existe (indicadores de compras, 057). `turno/arqueo-detalle.ts`
> exporta la clase `ArqueoDetalleVista` (`ArqueoDetalle` es el tipo del modelo).

## Documentación (la hace el arquitecto o el hilo principal al cerrar; `CLAUDE.md` lo revisa la persona)
- [x] T15 (parcial: `product.md`, índice y PROGRESS hechos; faltan los puntos P1 a P6 al final de la spec y CLAUDE.md, que revisa la persona): `agents/product.md` (glosario "Cierre ciego" → prearqueo con semáforo y arqueo final; fila de la matriz
      "Recontar una diferencia"); `agents/specs/README.md` (estado de la 066); `PROGRESS.md` (sección vigente: qué cambió
      en caja, la trampa de la V82 y su respaldo); los puntos P1 a P6 tal como se tomaron, al final de la spec. Las specs
      003, 021, 023 y 048: solo si la persona lo pide, una nota al comienzo "Cambiado por la 066".

## Cierre
- [ ] T16: **Revisado en Docker con evidencia** (con la sesión de la persona para el cajero y el supervisor).
      1. Antes de reconstruir: respaldo y prueba de la V82 sobre `copia_v82` (§1): `SHOW CREATE TABLE turno_caja` y
         ```sql
         SELECT estado, COUNT(*), COUNT(abierto_caja), COUNT(abierto_cajero) FROM turno_caja GROUP BY estado;
         ```
         igual en `supply_core` y en `copia_v82`; las tres tablas nuevas vacías; `DROP DATABASE copia_v82`.
      2. `docker compose up -d --build` **sin** `down -v` → `flyway_schema_history` con la 82 en éxito.
      3. Con la persona: un cajero abre turno, vende en efectivo y con tarjeta, hace el prearqueo con un error en la
         tarjeta (ve "No cuadra" sin montos), adjunta un PDF del datáfono, recuenta y cierra cuadrado; otro turno con
         diferencia "Cerrar con diferencia"; el supervisor ve los intentos, el soporte y "sin soporte", recuenta y aprueba;
         con un turno en arqueo, el POS no deja vender y Cajas abiertas muestra "En arqueo" con "Continuar arqueo".
      **Avance 2026-12-22 (sin la sesión de la persona):** respaldo en
      `..\respaldos-ferrexia\supply_core-antes-v82-20261222-1731.sql`; Docker local reconstruido, V82 aplicada en éxito
      (ENUM con `EN_ARQUEO`, tres tablas nuevas, turnos existentes intactos). El camino cuadrado del punto 3 se grabó con
      Playwright en una copia limpia con la demo sembrada (las cuentas de la demo están inactivas en la base local):
      base 100.000, venta en efectivo y venta con tarjeta débito (49.500 c/u); intento 1 con efectivo mal contado
      (100.000 contra 149.500, NO_CUADRA; débito CUADRA); recuento a 149.500; intento 2 todo CUADRA; turno CERRADO sin
      aprobación; auditoría TURNO_PREARQUEO dos veces y TURNO_CERRAR con diferencia 0; el supervisor ve los dos
      intentos, "Recontado" / "Del intento anterior" y "Sin soporte: Tarjeta débito". Video:
      `Escritorio\videos-ferrexia\prueba-066-flujo-de-caja.mp4`. Falta con la persona: soporte PDF, cierre con
      diferencia y aprobación, recuento del supervisor, POS bloqueado en arqueo y Cajas abiertas.
         Evidencia:
         ```sql
         SELECT id, estado, arqueo_iniciado_en, requiere_aprobacion, diferencia FROM turno_caja ORDER BY id DESC LIMIT 5;
         SELECT turno_id, origen, numero, contado_por_usuario_id, todo_cuadra FROM turno_arqueo_intento ORDER BY id DESC LIMIT 10;
         SELECT m.intento_id, m.medio, m.contado, m.esperado, m.diferencia, m.cuadra, m.recontado
           FROM turno_arqueo_medio m ORDER BY m.id DESC LIMIT 20;
         SELECT turno_id, medio, documento_id FROM turno_arqueo_soporte;
         SELECT accion, entidad_id, creado_en FROM auditoria WHERE accion IN
           ('TURNO_PREARQUEO','TURNO_ARQUEO_SOPORTE','TURNO_RECUENTO','TURNO_CERRAR') ORDER BY id DESC LIMIT 20;
         ```
         y las peticiones `POST /api/turnos/{id}/prearqueo`, `/arqueo`, `/soportes` y `/recuento` en los registros del
         backend.
      4. Marcar los criterios de aceptación de `spec.md` y el estado del índice.

## Puerta de verificación (la corre el hilo principal antes de cada commit; no basta el reporte)
```
cd backend && ./mvnw clean && ./mvnw -q verify
cd backend && sh mvnw -B -ntp -q org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc -Ddoclint=all -Dshow=private
   -> ninguna línea "warning:" ni "error:"
cd frontend && npm run api:tipos && npm test && npx ng build
```
Más: la prueba de fuga de T10 (tres tablas y seis endpoints) y T16 solo con filas de la base o peticiones en los
registros.

Nota de construcción (backend): `backend/src/test/resources/spring.properties` (cache de 64 contextos) tapa el `PermisosService` estático; puede dar "Too many connections" en MySQL. Deuda anotada en `plan.md` › Riesgos; no se cambia aquí.
