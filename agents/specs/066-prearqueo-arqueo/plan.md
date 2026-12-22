# Plan 066

Escrito por el arquitecto el 2026-12-22 contra `spec/prearqueo-arqueo` (sacada de `develop`, `aa80665`). Spec
**Aprobada** con D75 a D83 en (a). **Migración V82** (reservada; esquema, sin datos).

**Plan aprobado por la persona el 2026-12-22**, con los puntos P1 a P6 de "Decisiones del plan" tal como están.

**Rama de construcción:** `feature/prearqueo-arqueo`, sacada de `develop` actualizado. Si otra rama mezcla una migración
antes, la V82 se renumera a la siguiente libre (D50) y se corrige la reserva del README.

## Lo que hay hoy (leído en el código)

**Caja** — paquete `caja/` (`backend/src/main/java/com/proyecto/supply_core/caja/`):
- `TurnoCaja` (`turno_caja`, V33 + V45 + V65): `estado` es `ENUM('ABIERTO','CERRADO','APROBADO')` mapeado con
  `@Enumerated(STRING)` y `length = 10` (`EN_ARQUEO` tiene 9: cabe). Las columnas generadas `abierto_caja` y
  `abierto_cajero` valen el id solo con `estado = 'ABIERTO'` y llevan los índices únicos `uq_turno_abierto_caja` y
  `uq_turno_abierto_cajero` (un turno abierto por caja y por cajero). `fk_turno_empresa` se apoya también en
  `idx_turno_estado (empresa_id, estado, abierto_en)`, así que quitar los únicos no rompe la clave foránea.
- `TurnoService.cerrar` (≈l.286): `abiertoOperable` (bloqueo pesimista; propio con `TURNO_OPERAR`, ajeno con
  `TURNO_OPERAR_AJENO`; si no es `ABIERTO` → `TURNO_NO_ABIERTO`), `efectivoContado` (conteo o total,
  `CONTEO_NO_CUADRA`), `CalculoCaja.esperado/contado/diferencias/total/requiereAprobacion`, guarda todo en `turno_caja`,
  audita `TURNO_CERRAR` y avisa `TURNO_DIFERENCIA` a `SUPERVISOR_VENTAS` y `ADMIN_SISTEMA`.
- `TurnoService.respuesta` oculta las ventas y el esperado solo si `estado == ABIERTO && !supervisa()`; `armar` toma
  `cerrado = estado != ABIERTO`; `esperado()` calcula en vivo solo con `ABIERTO`. **Con `EN_ARQUEO` las tres fallarían:**
  el cajero vería las ventas (y podría sumar el esperado) y las columnas de cierre saldrían vacías.
- `supervisa()` = `TURNO_BUSCAR` (dueño, supervisor de ventas, auditor). `TURNO_SUPERVISAR` = dueño y supervisor de
  ventas. `TURNO_VER` = dueño y auditor (el cajero entra por `TURNO_OPERAR` + 404 si no es suyo).
- `TurnoController` (`@RequiereModulo(CAJA)`, `@UsuarioInterno`): `/cerrar` y `/movimientos` **no** llevan
  `@RequierePermiso` desde la 048 (el servicio exige `TURNO_OPERAR` o `TURNO_OPERAR_AJENO`); la foto
  `src/test/resources/seguridad/acceso-antes-022.tsv` lo anota. `@RequierePermiso` admite **un solo** permiso.
- `CalculoCaja.requiereAprobacion`: `|diferencia| > tolerancia` en algún medio (tolerancia de `empresa`, D6).
- `MedioPago`: `EFECTIVO, TARJETA_DEBITO, TARJETA_CREDITO, TRANSFERENCIA, BILLETERA` (mismo ENUM en
  `movimiento_caja.medio_pago`).

**Documentos** — paquete `documento/`: `DocumentoService.subir` valida con la `ReglaAccesoDocumentos` de la entidad y
acepta `TipoArchivo` (PDF, XLSX, XLS, DOCX, PNG, JPEG, WEBP) por extensión **y** firma; borra el archivo si la
transacción se revierte; audita `DOCUMENTO_SUBIR`. `POST /api/documentos` es genérico (cualquier entidad con regla).
`documento.entidad_tipo` y `auditoria.accion` son `VARCHAR`.

**Quién lee el estado del turno** (los puntos de la spec, uno por uno en §2.6): `TurnoCajaRepository` (`abiertoDe`,
`abiertoDeBloqueado`, `existsByCajaIdAndEstado`, `conCajaPorEstado`, `findFirst…EstadoNot…`), `TurnoService`
(`abrir`, `actual`, `ultimoCerrado`, `abiertos`, `respuesta`, `armar`, `esperado`, `abiertoOperable`), `CajaService`
(l.78 y l.119), `AutorizacionService` (l.100), `AnulacionVentaService` (l.121, l.164, l.173, l.209),
`CambioPagoVentaService` (l.128), `VentaService` (l.279, l.569, l.1021), `AbonoService` (l.102), `DomicilioService`
(l.277), `DevolucionService` (l.161), `CuadreDiarioService` (l.110), `CajaReporteService` (l.68 y l.260).

**Frontend** — `features/caja/turno/cierre-turno.ts` (conteo por billete y moneda, "Cierre ciego" → "Confirmar
cierre"; lo usan `mi-turno.ts` y `cajas-abiertas.ts`), `mi-turno.ts` (vistas `CARGANDO`, `SIN_TURNO`, `ABIERTO`,
`RECIEN_CERRADO`), `caja.ts`/`caja.html` (detalle y aprobación), `cajas-abiertas.ts` (048), `pos.ts` y `ventas.ts`
(leen `GET /api/turnos/actual`), `core/servicios/caja.service.ts`, `core/formato/etiquetas.ts`.
`e2e/pruebas/venta-completa.spec.ts` cierra con "Cerrar turno" → "Cierre ciego" → "Confirmar cierre" → "Turno cerrado".
`scripts/prueba_carga.py` llama `POST /api/turnos/{id}/cerrar` (sigue sirviendo, D83); `scripts/sembrar_demo.py` no
cierra turnos.

## Reglas que aplican
1. **Java calcula todo el dinero** (`CalculoCaja`, `BigDecimal`, 2 decimales, `HALF_UP`). La UI no compara nada contra
   lo esperado; el subtotal por billete es ayuda de digitación y Java vuelve a sumar.
2. **Ciego de verdad:** el semáforo no lleva montos **por tipo** (§2.3); los mensajes de error del prearqueo tampoco.
3. **El stock no se toca.** El dinero del turno solo cambia por `movimiento_caja`; esta spec no escribe en ese libro.
4. **Empresa del JWT:** las tres tablas nuevas con `@TenantId`; las consultas nativas que se tocan llevan `empresa_id` a
   mano; prueba de fuga por tabla y por endpoint en `AislamientoEmpresasTest`.
5. **Doble permiso:** `@RequiereModulo(CAJA)` (clase) + `@RequierePermiso` en cada endpoint nuevo (P1); "turno ajeno"
   y "nadie aprueba ni recuenta lo suyo" en el servicio.
6. **Auditoría:** `TURNO_PREARQUEO`, `TURNO_ARQUEO_SOPORTE`, `TURNO_RECUENTO` y `TURNO_CERRAR` (arqueo final).
7. **Migración nueva V82**; no se edita ninguna `V*`; `./mvnw clean` después de crearla. Javadoc en todo método,
   record, constructor y campo nuevo (doclint del CI); sin dependencias nuevas.

## Decisiones del plan (sin decisión D nueva; la persona confirma)
- **P1 · Permiso de los endpoints del cajero.** `POST/GET /prearqueo`, `POST /arqueo` y `POST /soportes` llevan
  `@RequierePermiso(Permisos.TURNO_OPERAR)` (lo pide la regla de oro y la tabla de la spec) y el servicio exige además
  `TURNO_OPERAR_AJENO` si el turno es de otra persona. Consecuencia: quien tuviera **solo** `TURNO_OPERAR_AJENO` como
  permiso suelto (sin `TURNO_OPERAR`) no podría terminar un arqueo ajeno; hoy ningún rol de plantilla está en ese caso
  (`ADMIN_SISTEMA` tiene los dos). Alternativa: dejarlos sin anotación como `/cerrar` (048), anotándolos en la foto
  `acceso-antes-022.tsv`. **Recomendado: con `TURNO_OPERAR`.**
- **P2 · Los soportes entran solo por `POST /api/turnos/{id}/soportes`.** La regla `TurnoCajaReglaDocumentos` rechaza
  siempre la subida por `POST /api/documentos` (así no quedan archivos sin medio), y `DocumentoService` gana
  `subirValidado(entidad, entidadId, archivo, permitidos)` (quien llama ya validó el acceso; limita los tipos a PDF,
  PNG, JPEG y WEBP antes de guardar). Máximo **5 soportes por medio y turno** (`SOPORTES_MAXIMOS`, 409) para que nadie
  llene el disco. La lectura sí va por `GET /api/documentos/{id}/contenido` con la regla.
- **P3 · Ciego también en el turno propio de quien supervisa.** Hoy un supervisor de ventas que abre su propio turno ve
  sus ventas y su esperado (`supervisa()` no mira de quién es el turno), así que podría ver lo esperado de su caja en
  `GET /arqueo` o `GET /esperado` y "cuadrar" sin contar. Se propone: mientras el turno esté `ABIERTO` o `EN_ARQUEO`,
  en **su propio** turno nadie ve esperado, ventas ni intentos con montos, **salvo el dueño** (D72,
  `DuenoVinculos.sesionEsDueno()`, que de todas formas se autoaprueba). Cambia `respuesta()` y `esperado()` para ese
  caso (hoy D20 no aplica a los supervisores en su propio turno). Alternativa: dejarlo como hoy y anotar el hueco.
  **Recomendado: aplicarlo.**
- **P4 · Reglas finas del prearqueo.** (a) En un recuento hay que mandar **todos** los medios en rojo (si falta uno,
  `FALTAN_MEDIOS`); un verde mandado → `MEDIO_YA_CUADRA`. (b) El arqueo final con algún rojo exige
  `aceptoDiferencia = true` en el cuerpo (si no, 409 `CONFIRMAR_DIFERENCIA`), para que "Cerrar con diferencia" sea una
  decisión explícita también por API. (c) El recuento del supervisor pide todos los medios, no tiene límite (quien
  supervisa ya ve todo; cada uno queda en auditoría) y tampoco lo hace quien contó como cajero en ese turno (D80:
  quien usó los recuentos de otro con `TURNO_OPERAR_AJENO`), además del cajero → `RECUENTA_LO_SUYO`.
- **P5 · Las ventas de un turno en arqueo quedan congeladas hasta el arqueo final.** Anular (en el turno o desde otro,
  029) y cambiar el medio de pago (028) de una venta cuyo turno está `EN_ARQUEO` → 409 `TURNO_EN_ARQUEO`. Las
  devoluciones no cambian (ya se hacen en el turno abierto de quien devuelve, como con un turno cerrado).
- **P6 · Esperado oficial.** El arqueo final vuelve a calcular el esperado con el libro del turno (la verdad) y lo
  compara con el del último intento; si difiere (no debería: nada escribe en un turno en arqueo) usa el recalculado y
  deja `log.warn` con el id del turno (sin montos). La prueba de integración demuestra que no cambia.

## 1. Base de datos: V82 (esquema)

Archivo `backend/src/main/resources/db/migration/V82__prearqueo_arqueo.sql`. MySQL no tiene DDL transaccional: cada
sentencia se confirma sola, por eso van separadas (si una falla se sabe dónde quedó).

```sql
-- Spec 066 (D79): estado EN_ARQUEO. La caja y el cajero siguen ocupados mientras dura el arqueo: las columnas
-- generadas valen el id también en EN_ARQUEO. Se quitan y se vuelven a crear porque dependen de "estado".
ALTER TABLE turno_caja
    DROP INDEX uq_turno_abierto_caja,
    DROP INDEX uq_turno_abierto_cajero;

ALTER TABLE turno_caja
    DROP COLUMN abierto_caja,
    DROP COLUMN abierto_cajero;

ALTER TABLE turno_caja
    MODIFY COLUMN estado ENUM('ABIERTO', 'EN_ARQUEO', 'CERRADO', 'APROBADO') NOT NULL DEFAULT 'ABIERTO',
    ADD COLUMN arqueo_iniciado_en DATETIME NULL AFTER abierto_en;

ALTER TABLE turno_caja
    ADD COLUMN abierto_caja   BIGINT GENERATED ALWAYS AS (IF(estado IN ('ABIERTO', 'EN_ARQUEO'), caja_id, NULL)) STORED,
    ADD COLUMN abierto_cajero BIGINT GENERATED ALWAYS AS (IF(estado IN ('ABIERTO', 'EN_ARQUEO'), cajero_usuario_id, NULL)) STORED,
    ADD UNIQUE KEY uq_turno_abierto_caja (empresa_id, abierto_caja),
    ADD UNIQUE KEY uq_turno_abierto_cajero (empresa_id, abierto_cajero);

-- Cada intento de conteo (cajero o supervisor). No se edita ni se borra. El cajero tiene 3 intentos (D75): la base
-- lo garantiza además de Java.
CREATE TABLE turno_arqueo_intento (
    id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id             BIGINT       NOT NULL,
    turno_id               BIGINT       NOT NULL,
    origen                 ENUM('CAJERO', 'SUPERVISOR') NOT NULL,
    numero                 INT          NOT NULL,
    contado_por_usuario_id BIGINT       NOT NULL,
    conteo_denominaciones  JSON         NULL,
    observacion            VARCHAR(500) NULL,
    todo_cuadra            TINYINT(1)   NOT NULL,
    creado_en              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_arqueo_intento (empresa_id, turno_id, origen, numero),
    CONSTRAINT chk_arqueo_intento_numero CHECK (numero >= 1 AND (origen <> 'CAJERO' OR numero <= 3)),
    CONSTRAINT fk_arqueo_intento_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_arqueo_intento_turno FOREIGN KEY (turno_id) REFERENCES turno_caja(id),
    CONSTRAINT fk_arqueo_intento_usuario FOREIGN KEY (contado_por_usuario_id) REFERENCES usuario(id)
) ENGINE=InnoDB;

-- Una fila por medio y por intento (los cinco medios siempre). recontado = 0: se arrastró de un intento anterior en verde.
CREATE TABLE turno_arqueo_medio (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id BIGINT        NOT NULL,
    intento_id BIGINT        NOT NULL,
    medio      ENUM('EFECTIVO', 'TARJETA_DEBITO', 'TARJETA_CREDITO', 'TRANSFERENCIA', 'BILLETERA') NOT NULL,
    contado    DECIMAL(18,2) NOT NULL,
    esperado   DECIMAL(18,2) NOT NULL,
    diferencia DECIMAL(18,2) NOT NULL,
    cuadra     TINYINT(1)    NOT NULL,
    recontado  TINYINT(1)    NOT NULL,
    UNIQUE KEY uq_arqueo_medio (intento_id, medio),
    CONSTRAINT chk_arqueo_medio_contado CHECK (contado >= 0),
    CONSTRAINT chk_arqueo_medio_diferencia CHECK (diferencia = contado - esperado),
    CONSTRAINT fk_arqueo_medio_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_arqueo_medio_intento FOREIGN KEY (intento_id) REFERENCES turno_arqueo_intento(id)
) ENGINE=InnoDB;

-- Soportes opcionales por medio (D76). El archivo vive en documento (entidad_tipo = 'TURNO_CAJA', entidad_id = turno).
CREATE TABLE turno_arqueo_soporte (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id            BIGINT   NOT NULL,
    turno_id              BIGINT   NOT NULL,
    medio                 ENUM('EFECTIVO', 'TARJETA_DEBITO', 'TARJETA_CREDITO', 'TRANSFERENCIA', 'BILLETERA') NOT NULL,
    documento_id          BIGINT   NOT NULL,
    subido_por_usuario_id BIGINT   NOT NULL,
    creado_en             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_arqueo_soporte_documento (documento_id),
    INDEX idx_arqueo_soporte_turno (empresa_id, turno_id, medio),
    CONSTRAINT fk_arqueo_soporte_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_arqueo_soporte_turno FOREIGN KEY (turno_id) REFERENCES turno_caja(id),
    CONSTRAINT fk_arqueo_soporte_documento FOREIGN KEY (documento_id) REFERENCES documento(id),
    CONSTRAINT fk_arqueo_soporte_usuario FOREIGN KEY (subido_por_usuario_id) REFERENCES usuario(id)
) ENGINE=InnoDB;
```

Notas:
- El índice `(empresa_id, turno_id)` que pide la spec para `turno_arqueo_intento` ya lo da el prefijo del único
  `uq_arqueo_intento`: no se crea otro.
- Ningún dato puede romper los índices únicos nuevos: antes de la V82 no hay turnos `EN_ARQUEO`, así que las columnas
  generadas valen lo mismo que antes. MySQL reescribe `turno_caja` (columnas `STORED`); es una tabla pequeña.
- `turno_arqueo_medio.esperado` puede ser negativo en teoría (sin `CHECK`), igual que hoy `esperado_efectivo`.

**Prueba contra una copia de la base de Docker** (T15, antes de reconstruir; mismo método que la V81). Ajustar la base
y la variable de la clave a las del `.env`:
```
docker compose exec mysql sh -c 'mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" supply_core > /tmp/antes-v82.sql'
docker compose exec mysql sh -c 'mysql -u root -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE copia_v82"'
docker compose exec mysql sh -c 'mysql -u root -p"$MYSQL_ROOT_PASSWORD" copia_v82 < /tmp/antes-v82.sql'
docker compose exec -T mysql sh -c 'mysql -u root -p"$MYSQL_ROOT_PASSWORD" copia_v82' < backend/src/main/resources/db/migration/V82__prearqueo_arqueo.sql
```
Revisar en `copia_v82`: `SHOW CREATE TABLE turno_caja` (ENUM con `EN_ARQUEO`, columnas generadas con `IN (...)`, los dos
únicos), `SELECT estado, COUNT(*), COUNT(abierto_caja) FROM turno_caja GROUP BY estado` igual que en `supply_core`
(antes) y las tres tablas nuevas vacías; luego `DROP DATABASE copia_v82`. La copia de `/tmp/antes-v82.sql` sirve de
respaldo si la V82 fallara a mitad en la base real.

**Trampas de Flyway (D50 y V81):**
- Sin `outOfOrder`: si al construir ya hay una migración ≥ 82 mezclada o aplicada en alguna base, renumerar y corregir
  el README. Después de crear o renombrar el archivo, `./mvnw clean` (si no, `target/classes` conserva la vieja).
- Si la V82 falla a mitad en una base real, Flyway deja la fila con `success = 0` y las sentencias ya hechas quedan
  hechas. Arreglo: mirar `SHOW CREATE TABLE turno_caja` y `SHOW TABLES LIKE 'turno_arqueo%'`, terminar o deshacer a mano
  hasta dejar la tabla como antes de la V82 (o restaurar `/tmp/antes-v82.sql`), borrar la fila fallida con
  `DELETE FROM flyway_schema_history WHERE version = '82' AND success = 0;` y arrancar de nuevo.
- La rama con la V82 no arranca contra una base que esté adelantada (trampa "base adelantada" de PROGRESS).

## 2. Backend

Todo en el paquete `caja/` salvo lo que se dice.

### 2.1 Enums, entidades y repositorios
- `caja/enums/EstadoTurno`: suma `EN_ARQUEO` (Javadoc: "El cajero empezó el prearqueo: no se vende ni se mueve dinero;
  caja y cajero siguen ocupados"). Métodos `esVigente()` (`ABIERTO` o `EN_ARQUEO`) y `esCerrado()` (`CERRADO` o
  `APROBADO`); constantes `public static final Set<EstadoTurno> VIGENTES` y `CERRADOS` (inmutables, `EnumSet` copiado
  con `Set.copyOf`).
- `caja/enums/OrigenArqueo` (`CAJERO`, `SUPERVISOR`) y `caja/enums/ResultadoMedio` (`CUADRA`, `NO_CUADRA`).
- `TurnoCaja`: campo `arqueoIniciadoEn` (`arqueo_iniciado_en`).
- `caja/entity/TurnoArqueoIntento` (`turno_arqueo_intento`): `id`, `empresaId` con `@TenantId`
  (`updatable = false`), `turnoId` (Long, como `MovimientoCaja`), `origen` (`@Enumerated(STRING)`), `numero`,
  `contadoPorUsuarioId`, `conteoDenominaciones` (`@JdbcTypeCode(SqlTypes.JSON)`, `String`), `observacion`,
  `todoCuadra`, `creadoEn` (`insertable = false, updatable = false` o fijado en Java, como el resto del paquete).
- `caja/entity/TurnoArqueoMedio` (`turno_arqueo_medio`): `id`, `empresaId` `@TenantId`, `intentoId`, `medio`
  (`MedioPago`), `contado`, `esperado`, `diferencia`, `cuadra`, `recontado`.
- `caja/entity/TurnoArqueoSoporte` (`turno_arqueo_soporte`): `id`, `empresaId` `@TenantId`, `turnoId`, `medio`,
  `documentoId`, `subidoPorUsuarioId`, `creadoEn`.
- Repositorios nuevos: `TurnoArqueoIntentoRepository` (`findByTurnoIdAndOrigenOrderByNumeroAsc`,
  `findFirstByTurnoIdAndOrigenOrderByNumeroDesc`, `countByTurnoIdAndOrigen`, `existsByTurnoIdAndOrigenAndContadoPorUsuarioId`,
  `findByTurnoIdOrderByOrigenAscNumeroAsc`), `TurnoArqueoMedioRepository` (`findByIntentoIdIn`),
  `TurnoArqueoSoporteRepository` (`findByTurnoIdOrderByIdAsc`, `countByTurnoIdAndMedio`).
- `TurnoCajaRepository` (se conservan los métodos viejos que siguen en uso):
  - `vigenteDe(cajeroId)`: igual que `abiertoDe` pero con `t.estado in (ABIERTO, EN_ARQUEO)` (JPQL con la lista
    `:estados`).
  - `existsByCajaIdAndEstadoIn(cajaId, Collection<EstadoTurno>)`.
  - `conCajaPorEstados(Collection<EstadoTurno>)` (reemplaza a `conCajaPorEstado`; borrar el viejo si nadie lo usa).
  - `findFirstByCajeroUsuarioIdAndEstadoInOrderByCerradoEnDescIdDesc` (reemplaza al `…EstadoNot…`).
  - `abiertoDe` y `abiertoDeBloqueado` **no cambian** (solo `ABIERTO`): son el candado que impide vender, abonar,
    cobrar domicilios, devolver y anular en un turno en arqueo.

### 2.2 Cálculo y apoyo compartido
- `CalculoCaja.cuadra(BigDecimal diferencia, BigDecimal tolerancia)` → `|d| <= tolerancia`;
  `CalculoCaja.semaforo(Map<MedioPago,BigDecimal> diferencias, BigDecimal tolerancia)` → `Map<MedioPago,Boolean>` con
  los cinco medios; `requiereAprobacion` pasa a ser `semaforo(...).containsValue(false)` (misma regla, D82).
- `caja/service/ConteoCaja` (final, estático, nuevo): se mudan de `TurnoService` `efectivoContado(...)` y
  `conteoLimpio(...)` (sin cambiar su lógica ni sus mensajes) para que los usen el cierre y el arqueo.
- `caja/service/TurnoAcceso` (`@Component`, nuevo): se mudan `abiertoOperable` (generalizado), `esAjeno`, `notaAjeno`
  y `supervisa`:
  - `operable(Long turnoId, Set<EstadoTurno> permitidos)`: `turnoRepository.bloquear` (404 si no es de la empresa),
    permiso propio/ajeno como hoy; si el estado no está en `permitidos`: `EN_ARQUEO` → 409 `TURNO_EN_ARQUEO` ("El turno
    está en arqueo: termínelo en Mi turno"), cualquier otro → 409 `TURNO_NO_ABIERTO` (texto de hoy).
  - `supervisa()` (`TURNO_BUSCAR`) y `veMontosVivos(TurnoCaja t)` (P3): `supervisa() && (esAjeno(t) || duenoVinculos.sesionEsDueno())`.
  - `TurnoService.abiertoOperable(id)` pasa a `turnoAcceso.operable(id, Set.of(ABIERTO))`.

### 2.3 Prearqueo (`ArqueoService`, nuevo)
`caja/service/ArqueoService` (`@Service`). No depende de `TurnoService` (evita el ciclo: `TurnoService` usa a
`ArqueoService`, no al revés). Dependencias: `TurnoAcceso`, `MovimientoCajaRepository`, `EmpresaRepository`,
repositorios del arqueo, `TurnoCajaRepository`, `UsuarioRepository`, `AuditoriaService`, `NotificacionService`,
`DuenoVinculos`.

`@Transactional SemaforoArqueoResponse prearqueo(Long turnoId, CerrarTurnoRequest req)` (se reutiliza
`CerrarTurnoRequest` como forma del conteo):
1. `t = turnoAcceso.operable(turnoId, VIGENTES)` (bloqueo pesimista: ordena con ventas y movimientos del mismo turno).
2. Valida negativos en `contadoOtros` (`CONTADO_NEGATIVO`, como hoy) y medios repetidos o nulos.
3. Intentos previos del cajero: `n = countByTurnoIdAndOrigen(t, CAJERO)`.
   - `ABIERTO` (n debe ser 0): primer intento. Exige **todos** los medios: efectivo (conteo o total, si no
     `CONTADO_OBLIGATORIO`) y las cuatro claves de `contadoOtros` con valor no nulo (si falta alguna, 409
     `FALTAN_MEDIOS`, mensaje sin montos). Pasa el turno a `EN_ARQUEO` y fija `arqueoIniciadoEn`.
   - `EN_ARQUEO`: recuento. Si `n >= 3` → 409 `INTENTOS_AGOTADOS`. Toma el último intento del cajero y sus medios; un
     medio en verde que venga en el cuerpo (efectivo: `contadoEfectivo` o `conteo` no vacíos) → 409 `MEDIO_YA_CUADRA`;
     falta algún rojo → 409 `FALTAN_MEDIOS`.
4. Esperado: `CalculoCaja.esperado(movimientoRepository.findByTurnoIdOrderByIdAsc(t.getId()))`; tolerancia de la
   empresa; contado por medio: lo recontado (efectivo con `ConteoCaja.efectivoContado`) y, para los verdes, el contado
   del intento anterior (con su `conteo_denominaciones` si el efectivo se arrastra); diferencias y `semaforo`.
5. Guarda `TurnoArqueoIntento` (`origen = CAJERO`, `numero = n + 1`, `contadoPor` = sesión, conteo limpio en JSON,
   observación recortada, `todoCuadra`) y sus **cinco** `TurnoArqueoMedio` (`recontado` según el punto 3). El único
   `uq_arqueo_intento` y el `CHECK` del número protegen un doble envío: `DataIntegrityViolationException` → 409
   `INTENTO_DUPLICADO` (vuelva a cargar).
6. Audita `TURNO_PREARQUEO` en `TURNO_CAJA`: `intento=N; cuadra=[EFECTIVO:true,...]; contado=...; esperado=...` más
   `notaAjeno` (la auditoría no la ve el cajero).
7. Responde `semaforo(t, intento, medios, soportes)`.

`@Transactional(readOnly = true) SemaforoArqueoResponse semaforo(Long turnoId)` (`GET /prearqueo`): turno de la empresa
(404); propio, o ajeno con `TURNO_OPERAR_AJENO`; si no, **404** (no revelar que existe). Sin intentos → 404 "El turno no
tiene prearqueo". Responde el semáforo del último intento del cajero (en cualquier estado).

**DTO sin montos por tipo** (`caja/dto/SemaforoArqueoResponse`):
```java
public record SemaforoArqueoResponse(Long turnoId, EstadoTurno estadoTurno, int intento, int recuentosRestantes,
        boolean todoCuadra, List<MedioSemaforo> medios) {
    public record MedioSemaforo(MedioPago medio, ResultadoMedio resultado, boolean tieneSoporte) { }
}
```
Ningún `BigDecimal`, `Number` ni mapa genérico. `recuentosRestantes = max(0, 3 − intentos del cajero)` (0 si ya está
todo verde o el turno cerró). `tieneSoporte` = hay fila en `turno_arqueo_soporte` para ese medio. Los cinco medios
siempre, en el orden del enum. Javadoc de la clase: "No agregar campos de dinero: lo prueba
`SemaforoArqueoResponseTest`".

### 2.4 Arqueo final y cierre directo
- `ArqueoService.arqueoFinal(Long turnoId, ArqueoFinalRequest req)` → `TurnoCaja` (`@Transactional`):
  `operable(turnoId, Set.of(EN_ARQUEO))`; si el turno está `ABIERTO` → 409 `ARQUEO_NO_INICIADO` ("Haga primero el
  prearqueo"). Último intento del cajero y sus cinco medios. Si `!todoCuadra && !req.aceptoDiferencia()` → 409
  `CONFIRMAR_DIFERENCIA` (P4). Esperado recalculado (P6). Llena `turno_caja` exactamente como hoy `cerrar`:
  `estado = CERRADO`, `cerradoEn`, `cerradoPorUsuarioId` (sesión), `contadoEfectivo`, `contadoOtros`,
  `conteoDenominaciones` (del último intento), `esperadoEfectivo`, `esperadoOtros`, `diferencias`, `diferencia`,
  `requiereAprobacion = !todoCuadra`, `observacionCierre` (la del request; si viene vacía, la del último intento).
  Audita `TURNO_CERRAR` (`arqueo=intento N; diferencia=...; porMedio=...; tolerancia=...; requiereAprobacion=...`
  + `notaAjeno`) y, si requiere aprobación, avisa `TURNO_DIFERENCIA` con el mismo mensaje de hoy.
- `ArqueoFinalRequest(@Size(max = 500) String observacion, boolean aceptoDiferencia)` (`caja/dto`).
- `TurnoService.confirmarArqueo(Long turnoId, ArqueoFinalRequest req)` (`@Transactional`) =
  `respuesta(arqueoService.arqueoFinal(...))`. Así el que responde con `TurnoResponse` sigue siendo `TurnoService`.
- **`TurnoService.cerrar` (D83, "arqueo directo")**: misma firma y respuesta; solo desde `ABIERTO`
  (`operable(id, Set.of(ABIERTO))`; con el turno en arqueo → `TURNO_EN_ARQUEO`). Hace
  `arqueoService.registrarDirecto(t, req)` (intento 1 con los medios ausentes en 0, como hoy, y sin exigir
  `FALTAN_MEDIOS`) y `arqueoService.arqueoFinal(..., new ArqueoFinalRequest(req.observacion(), true))` en la misma
  transacción. El resultado guardado en `turno_caja` es idéntico al de hoy (las pruebas existentes de `/cerrar` no
  cambian salvo el constructor del servicio).

### 2.5 Recuento del supervisor y detalle del arqueo
- `ArqueoService.recuento(Long turnoId, CerrarTurnoRequest req)` (`@Transactional`) → `ArqueoDetalleResponse`:
  `turnoRepository.bloquear` (404); estado `CERRADO` con `requiereAprobacion` (si no, 409 `SIN_APROBACION_PENDIENTE`);
  el cajero del turno o quien tenga un intento `CAJERO` en él → 409 `RECUENTA_LO_SUYO` (dueño incluido, regla 6; P4).
  Todos los medios (como el primer intento). Esperado = el **guardado** en `turno_caja` (el oficial); diferencias y
  semáforo con la tolerancia de la empresa. Guarda intento `SUPERVISOR` (`numero` = siguiente) y sus cinco medios.
  **No toca `turno_caja`** (D81). Audita `TURNO_RECUENTO` con contado y diferencia por medio.
- `ArqueoService.detalle(Long turnoId)` (`readOnly`) → `ArqueoDetalleResponse` (`GET /arqueo`):
  - Turno de la empresa (404). Quien supervisa (`supervisa()`) lo ve siempre, **salvo P3**: en su propio turno
    vigente, solo el dueño. El cajero (o quien no supervisa) solo su propio turno y solo con `estado.esCerrado()`; si
    no, **404**.
  - El cajero no recibe los intentos `SUPERVISOR` (tabla de la spec: "el recuento del supervisor no").
- `caja/dto/ArqueoDetalleResponse(Long turnoId, EstadoTurno estado, LocalDateTime arqueoIniciadoEn,
  Map<MedioPago,BigDecimal> esperado, List<IntentoArqueo> intentos, List<SoporteArqueo> soportes,
  List<MedioPago> sinSoporte, BigDecimal tolerancia)` con
  `IntentoArqueo(Long id, OrigenArqueo origen, int numero, String contadoPor, LocalDateTime creadoEn, String observacion,
  boolean todoCuadra, List<ConteoDenominacion> conteo, List<MedioArqueo> medios)`,
  `MedioArqueo(MedioPago medio, BigDecimal contado, BigDecimal esperado, BigDecimal diferencia, ResultadoMedio resultado,
  boolean recontado)` y `SoporteArqueo(Long id, MedioPago medio, Long documentoId, String nombreArchivo, String subidoPor,
  LocalDateTime creadoEn)`. `esperado` = el del turno cerrado o, en uno vigente, el del último intento.
  `sinSoporte` (lo calcula Java): medios distintos del efectivo con contado > 0 en el último intento del cajero y sin
  ninguna fila de soporte.

### 2.6 Soportes
- `documento/enums/EntidadDocumento`: suma `TURNO_CAJA` ("Soporte del arqueo de un turno de caja: cierre del datáfono,
  reporte de transferencias — spec 066").
- `caja/service/TurnoCajaReglaDocumentos` (`@Component`, como `PagoReglaDocumentos`): `validarSubida` lanza siempre
  `AccesoDenegadoException("Los soportes del arqueo se adjuntan desde el turno")` (P2); `validarLectura`: turno de la
  empresa (404); propio, o `supervisa()`; si no, `NoEncontradoException` (404, no 403).
- `DocumentoService.subirValidado(EntidadDocumento, Long, MultipartFile, Set<TipoArchivo> permitidos)`
  (`@Transactional`): exige que la entidad tenga regla, hace `validarArchivo` y luego, si el tipo no está en
  `permitidos`, `ParametroInvalidoException("Tipo de archivo no permitido. Se aceptan: pdf, png, jpg, jpeg, webp")`
  **antes** de guardar; guarda con el usuario de la sesión (mismo `guardar`). Javadoc: "No valida el acceso: quien
  llama ya lo hizo; no exponerlo en un controller genérico".
- `caja/service/ArqueoSoporteService.subir(Long turnoId, MedioPago medio, MultipartFile archivo)` (`@Transactional`) →
  `SoporteArqueo`: `turnoRepository.bloquear` (404).
  - `ABIERTO` o `EN_ARQUEO`: mismo control que `operable` (propio con `TURNO_OPERAR`, ajeno con `TURNO_OPERAR_AJENO`).
  - `CERRADO` con `requiereAprobacion`: el cajero del turno, o quien tenga `TURNO_SUPERVISAR`.
  - Otro estado → 409 `TURNO_SIN_SOPORTES` ("El turno ya no recibe soportes").
  - `countByTurnoIdAndMedio >= 5` → 409 `SOPORTES_MAXIMOS`.
  - `documentoService.subirValidado(TURNO_CAJA, turnoId, archivo, Set.of(PDF, PNG, JPEG, WEBP))`, fila en
    `turno_arqueo_soporte`, auditoría `TURNO_ARQUEO_SOPORTE` (`medio=...; documento=...` + `notaAjeno`).
  - Texto en la pantalla (no en el backend): "Adjunte el cierre del datáfono o el reporte del banco, no el comprobante
    del cliente".

### 2.7 Endpoints (`TurnoController`, `/api/turnos`, `@RequiereModulo(CAJA)` de la clase)
| Método y ruta | Anotación | Servicio |
|---|---|---|
| `POST /{id}/prearqueo` (JSON `CerrarTurnoRequest`) | `@RequierePermiso(TURNO_OPERAR)` | `arqueoService.prearqueo` → `SemaforoArqueoResponse` |
| `GET /{id}/prearqueo` | `@RequierePermiso(TURNO_OPERAR)` | `arqueoService.semaforo` |
| `POST /{id}/arqueo` (JSON `ArqueoFinalRequest`) | `@RequierePermiso(TURNO_OPERAR)` | `turnoService.confirmarArqueo` → `TurnoResponse` |
| `POST /{id}/soportes` (multipart: `medio`, `archivo`) | `@RequierePermiso(TURNO_OPERAR)` | `arqueoSoporteService.subir` → `SoporteArqueo` (201) |
| `GET /{id}/arqueo` | `@RequierePermiso(TURNO_VER)` | `arqueoService.detalle` |
| `POST /{id}/recuento` (JSON `CerrarTurnoRequest`) | `@RequierePermiso(TURNO_SUPERVISAR)` | `arqueoService.recuento` |
| `POST /{id}/cerrar` (existe) | sin cambio | `turnoService.cerrar` (D83) |

`@PathVariable @Positive` en todos; `@Valid` en los cuerpos. `TURNO_VER` lo tienen `ADMIN_SISTEMA`, `AUDITOR`,
`CAJERO` y `SUPERVISOR_VENTAS` (V43 l.322-325), igual que `GET /{id}`: el cajero lee su arqueo por la misma puerta y el
servicio decide qué ve. No se cambian permisos de roles en esta spec.

### 2.8 Los puntos que leen el estado del turno (uno por uno)
| Punto | Qué se hace |
|---|---|
| `TurnoService.abrir` (l.159, l.162) | `vigenteDe(cajero)` y `existsByCajaIdAndEstadoIn(caja, VIGENTES)`: el cajero en arqueo no abre otro turno (`TURNO_ABIERTO`, texto "Ya tienes un turno abierto o en arqueo en …") y la caja en arqueo está ocupada (`CAJA_OCUPADA`). La base lo garantiza además (V82). |
| `TurnoService.actual` (l.192) | `vigenteDe`: devuelve el turno en arqueo (con `estado = EN_ARQUEO`) para que Mi turno lo muestre y se retome. |
| `TurnoService.ultimoCerrado` (l.202) | `findFirst…EstadoIn(CERRADOS)`: nunca devuelve un turno en arqueo. |
| `TurnoService.abiertos` (l.214, 048) | `conCajaPorEstados(VIGENTES)`; `TurnoAbiertoResponse` suma `estado` al final (las cajas en arqueo salen "En arqueo"). |
| `TurnoService.registrarMovimiento` | `operable(id, {ABIERTO})` → en arqueo 409 `TURNO_EN_ARQUEO`. |
| `TurnoService.respuesta` (l.492, l.496) | `ocultar = estado.esVigente() && !turnoAcceso.veMontosVivos(t)` (P3); `debeRetirar` solo con `ABIERTO`. |
| `TurnoService.armar` (l.536) | `cerrado = estado.esCerrado()` (en arqueo no se muestran columnas de cierre vacías). |
| `TurnoService.esperado` (l.405) | En vivo si `estado.esVigente()`. P3: si el turno es propio y no es el dueño → 404. |
| `TurnoService.obtener` | Sin cambio de permisos; hereda `respuesta`. |
| `TurnoService.aprobar` | Sin cambio (solo `CERRADO` con aprobación; D23/D72). |
| `CajaService.listar` (l.78) | `conCajaPorEstados(VIGENTES)`: la caja en arqueo sale ocupada. |
| `CajaService.editar` (l.119) | `existsByCajaIdAndEstadoIn(id, VIGENTES)`: no se desactiva ni se cambia de bodega con un turno en arqueo (texto "…tiene un turno abierto o en arqueo…"). |
| `AutorizacionService.otorgar` (l.100) | Ya bloquea (`!= ABIERTO`). Solo el mensaje: si es `EN_ARQUEO`, código `TURNO_EN_ARQUEO`. |
| `AnulacionVentaService.anular` (l.121) | Antes del `!= ABIERTO`: si `EN_ARQUEO` → 409 `TURNO_EN_ARQUEO` (hoy diría "registre una devolución", que es falso). |
| `AnulacionVentaService.anularDeOtroTurno` (l.164) | Si el turno original es `EN_ARQUEO` → 409 `TURNO_EN_ARQUEO` (P5). |
| `AnulacionVentaService` (l.173, l.209), `DevolucionService` (l.161), `AbonoService` (l.102), `DomicilioService` (l.277), `VentaService.confirmar` (l.279) | Sin cambio: usan `abiertoDeBloqueado` (solo `ABIERTO`), así que con el turno de la sesión en arqueo responden `TURNO_NO_ABIERTO`/`SIN_TURNO_ABIERTO`. La pantalla no deja llegar ahí (§3). |
| `CambioPagoVentaService` (l.128) | Si el turno original es `EN_ARQUEO` → 409 `TURNO_EN_ARQUEO` (P5). |
| `VentaService.buscar` (l.569) | Sin cambio (`abiertoDe`: en arqueo el cajero ve solo sus ventas, como con un turno cerrado). |
| `VentaService` detalle (l.1021, `turnoAbierto`) | Sin cambio (`false` en arqueo); las dos anulaciones responden `TURNO_EN_ARQUEO`. |
| `CuadreDiarioService` (l.110) | `t.estado IN ('ABIERTO', 'EN_ARQUEO')` (turno olvidado = vigente más de 24 h; sigue con `t.empresa_id = ?`). |
| `CajaReporteService` (l.68, l.260) | Sin cambio: un turno en arqueo no tiene `cerrado_en` ni `diferencia`, así que no cuenta como cerrado ni por aprobar. |
| `TurnoCajaRepository.buscar` | Sin cambio: el filtro `estado = EN_ARQUEO` ya funciona. |
| Dueño (D72) | Solo en `aprobar` (sin cambio) y en P3; el recuento no tiene excepción del dueño. |

### 2.9 Auditoría y avisos
`AccionAuditoria` suma `TURNO_PREARQUEO`, `TURNO_ARQUEO_SOPORTE` y `TURNO_RECUENTO` (con Javadoc). Entidad
`TURNO_CAJA`. `TURNO_DIFERENCIA` sin cambios. Sin acciones nuevas en el frontend de auditoría más que su texto si la
pantalla usa una tabla de nombres (buscar `TURNO_APROBAR` en `frontend/src/app` y sumar las tres al lado).

## 3. Frontend

Primero `npm run api:tipos` con el backend arriba (genera `SemaforoArqueoResponse`, `ArqueoDetalleResponse`,
`ArqueoFinalRequest`, `SoporteArqueo` y `EstadoTurno` con `EN_ARQUEO`). En `core/api/modelos.ts`: `Semaforo`,
`ArqueoDetalle`, `SoporteArqueo`, `OrigenArqueo`, `ResultadoMedio`. **La UI nunca calcula montos ni compara contra lo
esperado**; el total por billete es ayuda y Java vuelve a sumar.

- `core/servicios/caja.service.ts`: `prearqueo(turnoId, datos)`, `semaforo(turnoId)`, `confirmarArqueo(turnoId,
  observacion, aceptoDiferencia)`, `subirSoporte(turnoId, medio, archivo)` (`FormData`), `arqueo(turnoId)`,
  `recuento(turnoId, datos)`. `cerrar()` se conserva (D83) aunque la pantalla ya no lo use.
- `features/caja/turno/conteo-efectivo.ts` (nuevo, `sc-conteo-efectivo`): la tabla de billetes y monedas que hoy vive
  en `cierre-turno.ts` (mismos ids `cc-BILLETE-100000`, subtotal y "Efectivo contado"), con entradas y salidas para el
  conteo. `BILLETES` y `MONEDAS` se mudan a `turno/denominaciones.ts`.
- `features/caja/turno/prearqueo.ts` (nuevo, `sc-prearqueo`, reemplaza a `cierre-turno.ts`, que se borra con sus
  pruebas). Entradas `turnoId` y `enArqueo`; salida `cerrado: Turno`.
  - Título "Prearqueo"; texto "Cuente todo sin ver cuánto debería haber. El sistema le dirá qué medio cuadra y cuál no.".
  - Primer intento: `sc-conteo-efectivo` + un campo por cada otro medio (`#cc-TARJETA_DEBITO`, etc.), todos
    obligatorios (0 vale); "Enviar conteo" deshabilitado hasta tener efectivo y los cuatro medios. Por medio,
    "Adjuntar soporte" (`<input type="file" accept=".pdf,.png,.jpg,.jpeg,.webp">`) y la nota "Cierre del datáfono o
    reporte del banco, no el comprobante del cliente"; tras subir, chip "Con soporte".
  - Con `enArqueo` o tras enviar: pinta el semáforo de la respuesta: por medio sello verde "Cuadra" (campo bloqueado y
    vacío, sin cifra) o rojo "No cuadra, vuelve a contar" (campo editable y vacío). "Te quedan N recuentos".
    Botones: "Recontar" (hay rojos y quedan recuentos; manda solo los rojos), "Cerrar turno" (todo verde) y "Cerrar con
    diferencia" (algún rojo; confirma "El turno quedará por aprobar" y manda `aceptoDiferencia: true`).
  - Al iniciar con `enArqueo` llama `semaforo(turnoId)` (retomar tras recargar u otro día, D80).
  - **Nunca** muestra un número que venga del servidor antes de cerrar: solo pinta `resultado`, `tieneSoporte`,
    `recuentosRestantes`.
  - Errores del servidor con `Avisos.error` (los códigos `INTENTOS_AGOTADOS`, `MEDIO_YA_CUADRA`, `FALTAN_MEDIOS` traen
    su texto).
- `features/caja/mi-turno.ts`: vista nueva `EN_ARQUEO` (si `turno().estado === 'EN_ARQUEO'`): tarjeta "Arqueo en curso"
  (caja, abierto, base) **sin** "Ir a vender", sin selector de acciones ni lista de movimientos, con `<sc-prearqueo
  [turnoId] [enArqueo]="true">`. En `ABIERTO`, la acción `cerrar` muestra `<sc-prearqueo [enArqueo]="false">` y, al
  recibir el primer semáforo, el padre recarga `actual()` y pasa a `EN_ARQUEO` (el componente se vuelve a crear y lee
  el semáforo con `GET`). `RECIEN_CERRADO` sigue igual (tabla esperado / contado / diferencia del `Turno`) y suma
  "Sus intentos" con `sc-arqueo-detalle` (`GET /arqueo`, `TURNO_VER`).
- `features/caja/turno/arqueo-detalle.ts` (nuevo, `sc-arqueo-detalle`, entrada `turnoId`): pide `arqueo(turnoId)` y
  muestra cada intento (origen "Cajero"/"Supervisor", número, quién, hora, observación) con su tabla por medio (contado,
  esperado, diferencia, "Cuadra"/"No cuadra", "recontado"), el conteo por billete, los soportes (enlace a
  `/api/documentos/{id}/contenido` con el servicio de documentos que ya existe) y el chip "Sin soporte" en los medios de
  `sinSoporte`. Solo muestra lo que llega; no calcula.
- `features/caja/turno/recuento-supervisor.ts` (nuevo, `sc-recuento-supervisor`): `sc-conteo-efectivo` + los cuatro
  medios + observación; "Guardar recuento" → `recuento(turnoId, ...)`; emite el detalle nuevo. Texto: "Su recuento queda
  al lado del conteo del cajero; no cambia la diferencia registrada".
- `features/caja/caja.html`/`caja.ts`: chip y texto `EN_ARQUEO` → "En arqueo" (ámbar) en la lista y en el detalle; en
  el detalle de un turno en arqueo o cerrado, sección "Arqueo" con `sc-arqueo-detalle`; con el turno "Por aprobar",
  quien puede aprobar y **no** es el cajero ve "Recontar" (abre `sc-recuento-supervisor`) además de "Aprobar
  diferencia" (sin cambio). La sección "Saldo esperado en caja" sale también en `EN_ARQUEO` (lee `GET /esperado`).
- `features/caja/cajas-abiertas.ts` (048): columna "Estado" ("Abierto"/"En arqueo"); en `EN_ARQUEO` no salen
  Retiro/Gasto/Ingreso ni "Cerrar turno"; sale "Continuar arqueo", que abre la ventana con `<sc-prearqueo
  [enArqueo]="true">`. En `ABIERTO`, "Cerrar turno" abre `<sc-prearqueo [enArqueo]="false">`. Texto de la nota
  actualizado ("…o hacer el arqueo del turno de otra persona…").
- `features/pos/pos.ts`: si `actual()` trae `estado === 'EN_ARQUEO'`, no deja vender: aviso "Su turno está en arqueo:
  termínelo en Mi turno" y lleva a `/app/caja/mi-turno` (como hoy con el 404).
- `features/ventas/ventas.ts`: `miTurno` solo si `estado === 'ABIERTO'` (en arqueo no ofrece anular, devolver ni
  cambiar el pago en su turno).
- `core/formato/etiquetas.ts`: `EN_ARQUEO: ['En arqueo', 'ambar']`. `features/ventas/reportes-ventas.html` l.121
  muestra el estado con esa etiqueta en vez del código.

## 4. Lo que NO se toca
- Migraciones V1 a V81; permisos y roles (sin permisos nuevos; `rol_permiso` igual; el conteo de 127 permisos de
  `AislamientoEmpresasTest` no cambia).
- La fórmula del esperado, la tolerancia D6, `Denominaciones` y el conteo por denominación (023); `movimiento_caja`.
- `TurnoService.aprobar` (D23/D72), notificaciones por rol, `AutorizacionService.consumir`.
- `CajaReporteService`, `AnulacionesReporteService`, exportaciones, tablero del dueño.
- `DevolucionService`, `AbonoService`, `DomicilioService`, `VentaService` (salvo lo dicho en §2.8: nada).
- `scripts/sembrar_demo.py` y `scripts/prueba_carga.py` (siguen con `/cerrar`, D83).
- Las specs 003, 021, 023, 048 y sus documentos (la 066 dice qué cambia de ellas); specs y tareas de Martin (057).
- Pantallas fuera de Mi turno, POS, Ventas (solo `miTurno`), Cajas y turnos, Cajas abiertas y el rótulo del reporte.

## 5. Pruebas

En el CI la base `supply_core_test` está **vacía** y sin usuario de plataforma: toda prueba de integración crea sus
empresas, usuarios, cajas y turnos, y borra lo suyo; no asume ids.

### Unitarias (JUnit 5 + Mockito)
- `CalculoCajaTest`: `cuadra` en el borde (`|d| == tolerancia` → cuadra; un centavo más → no); `semaforo` con los cinco
  medios; `requiereAprobacion` da lo mismo que antes en los casos que ya prueba.
- `SemaforoArqueoResponseTest` (nuevo): recorre por reflexión los componentes del record y de `MedioSemaforo` y falla si
  alguno es `BigDecimal`, `Number` (salvo `turnoId`, `intento`, `recuentosRestantes`), `Map` u `Object`.
- `ArqueoServiceTest` (nuevo):
  1. Primer intento: falta un medio → `FALTAN_MEDIOS`; sin efectivo → `CONTADO_OBLIGATORIO`; negativo →
     `CONTADO_NEGATIVO`; con todo, el turno pasa a `EN_ARQUEO`, `arqueoIniciadoEn` fijado, intento 1 con cinco medios.
  2. Semáforo: verde solo si `|contado − esperado| <= tolerancia`, por medio, con la tolerancia de la empresa.
  3. Los verdes quedan fijos: mandar uno en el recuento → `MEDIO_YA_CUADRA`; el recuento arrastra los verdes con
     `recontado = false` y su conteo de billetes.
  4. Límite persistido: con 3 intentos `CAJERO` guardados (el repositorio los cuenta), el cuarto → `INTENTOS_AGOTADOS`,
     sin importar quién lo pida (cajero o ajeno con permiso).
  5. Abandono (D80): turno `EN_ARQUEO` de otro cajero; sin `TURNO_OPERAR_AJENO` → acceso denegado; con él, el intento
     queda a nombre de la sesión y suma al mismo límite; `arqueoFinal` también lo puede confirmar.
  6. Arqueo final: todo verde → `CERRADO`, `requiereAprobacion = false`, sin aviso; con rojos y sin
     `aceptoDiferencia` → `CONFIRMAR_DIFERENCIA`; con él → "Por aprobar", columnas de `turno_caja` con el último conteo
     de cada medio y aviso `TURNO_DIFERENCIA` a los dos roles; desde `ABIERTO` → `ARQUEO_NO_INICIADO`.
  7. Esperado: si el libro cambiara entre intento y arqueo (simulado) se usa el recalculado (P6).
  8. Recuento del supervisor: en turno propio → `RECUENTA_LO_SUYO` (también el dueño); quien contó como cajero (D80) →
     `RECUENTA_LO_SUYO`; turno no "Por aprobar" → `SIN_APROBACION_PENDIENTE`; guardado como `SUPERVISOR` y **sin
     cambiar** `diferencia`, `diferencias` ni `requiereAprobacion` del turno (D81).
  9. Detalle: el cajero en su turno `EN_ARQUEO` → 404; cerrado → ve sus intentos sin los del supervisor; otro cajero →
     404; quien supervisa → todo; P3: supervisor en su propio turno vigente → 404, el dueño sí; `sinSoporte` marca
     tarjeta con contado > 0 y sin archivo, y no marca el efectivo ni un medio en 0.
  10. Auditoría: cada intento, el arqueo final y el recuento llaman a `AuditoriaService.exito` con su acción.
- `ArqueoSoporteServiceTest` (nuevo): estados permitidos y rechazados (`TURNO_SIN_SOPORTES`), supervisor en "Por
  aprobar", ajeno sin permiso, `SOPORTES_MAXIMOS` al sexto, auditoría.
- `DocumentoServiceTest`: `subirValidado` rechaza un XLSX válido cuando solo se permiten PDF/PNG/JPEG/WEBP (sin llamar
  a `storageClient.guardar`) y acepta un PNG con firma; un `.pdf` con contenido de EXE se rechaza.
- `TurnoCajaReglaDocumentosTest` (nuevo): subida siempre denegada; lectura del propio cajero, de quien supervisa, y 404
  para otro cajero.
- `TurnoServiceTest` (ajustar constructor): `cerrar` (D83) produce lo mismo que antes y guarda un intento 1; en un turno
  `EN_ARQUEO` → `TURNO_EN_ARQUEO`; `actual` devuelve el turno en arqueo; `ultimoCerrado` no; `abrir` con turno en arqueo
  → `TURNO_ABIERTO`; `respuesta` en arqueo oculta ventas al cajero y no rellena columnas de cierre; `registrarMovimiento`
  en arqueo → `TURNO_EN_ARQUEO`; P3 en `respuesta` y `esperado`.
- `CajaServiceTest`: caja con turno en arqueo sale ocupada y no se desactiva.
- `AnulacionVentaServiceTest`, `CambioPagoVentaServiceTest`, `AutorizacionServiceTest`: `TURNO_EN_ARQUEO` en los
  puntos de §2.8. `CuadreDiarioService`: su prueba existente con un turno `EN_ARQUEO` olvidado (si la prueba es de
  integración, en `AislamientoEmpresasTest` o la suya).

### Controlador (`@WebMvcTest`, `caja/controller/TurnoControllerTest` nuevo, extiende `WebTestBase`)
- Sin token → 401 en las seis rutas nuevas. `VENDEDOR` (sin `TURNO_OPERAR`) → 403 `PERMISO_REQUERIDO` en prearqueo,
  arqueo y soportes; `CAJERO` → 403 en `POST /recuento`; `AUDITOR` → 403 en `POST /prearqueo` y 200 en `GET /arqueo`
  (servicio simulado).
- El JSON de `POST /prearqueo` (servicio simulado con un semáforo) solo tiene las claves `turnoId`, `estadoTurno`,
  `intento`, `recuentosRestantes`, `todoCuadra`, `medios[].medio`, `medios[].resultado`, `medios[].tieneSoporte`.
- Validación: `observacion` de 501 caracteres → 400; id 0 → 400; multipart sin `archivo` → 400.

### Fuga entre empresas y flujo real (`AislamientoEmpresasTest`, MySQL real)
Un método nuevo `elPrearqueoEsCiegoLimitadoYNoCruzaEmpresas` (siembra cajas y turnos propios, borra al final) y
`limpiar…` que borre en orden `turno_arqueo_medio`, `turno_arqueo_intento`, `turno_arqueo_soporte`, `documento` de
`TURNO_CAJA`, y luego lo que ya borra:
1. **Semáforo ciego:** el cajero de A inserta una venta en efectivo en el libro (como l.3508) y manda el prearqueo; la
   respuesta se recorre como árbol JSON y falla si hay un número fuera de `turnoId`, `intento`, `recuentosRestantes`, o
   un texto con dígitos y `$`. Lo mismo para el dueño y un supervisor (en turnos ajenos) con `GET /prearqueo`.
2. **En arqueo nada mueve dinero:** con el turno `EN_ARQUEO`: `POST /api/ventas` (cuerpo mínimo válido; el turno se
   revisa antes que las líneas) → 409; `POST /movimientos` → 409 `TURNO_EN_ARQUEO`; `POST /api/autorizaciones` → 409;
   abono de cartera (cliente sembrado) → 409; `POST /api/turnos` del mismo cajero → 409 `TURNO_ABIERTO`; otro cajero en
   la misma caja → 409 `CAJA_OCUPADA`; `GET /api/turnos/actual` → 200 con `EN_ARQUEO`.
3. **Límite en la base:** dos recuentos; el tercero → `INTENTOS_AGOTADOS` con un token **nuevo** del mismo cajero y
   también con el dueño (ajeno). `SELECT COUNT(*) FROM turno_arqueo_intento WHERE empresa_id = A AND turno_id = ? AND
   origen = 'CAJERO'` = 3. Un `INSERT` directo de un cuarto intento `CAJERO` falla por el `CHECK`.
4. **Esperado estable:** `esperado` de los medios del intento 1 = el de `turno_caja` tras el arqueo final.
5. **Visibilidad:** el cajero recibe 404 en `GET /{id}/arqueo` mientras está en arqueo y 200 tras cerrar (sin los
   intentos `SUPERVISOR`); otro cajero de A → 404 en `GET` y `POST /prearqueo`, `POST /arqueo`, `POST /soportes`,
   `GET /arqueo`, `GET /{id}`.
6. **Fuga A↔B por tabla y endpoint:** el dueño de B → 404 en los seis endpoints nuevos sobre el turno de A;
   `GET /api/documentos/{id}/contenido` de un soporte de A con token de B → 404; un intento, un medio y un soporte de A
   no aparecen en `GET /{turnoDeB}/arqueo`; `POST /api/documentos?entidad=TURNO_CAJA` → 403 (P2).
7. **Recuento:** el supervisor de A recuenta un turno "Por aprobar" de otro (200, `diferencia` del turno sin cambio en
   la base); en su propio turno → 409 `RECUENTA_LO_SUYO`; el dueño aprueba con explicación (D23 sin cambio).
8. **Soporte:** un PNG real sube (fila en `turno_arqueo_soporte` y `documento` con `entidad_tipo = 'TURNO_CAJA'`); un
   XLSX real → 400.
9. **D83:** `POST /cerrar` sobre un turno `ABIERTO` sigue cerrando en una petición y deja el intento 1; sobre uno
   `EN_ARQUEO` → 409 `TURNO_EN_ARQUEO`.
10. **Cuadre diario:** un turno `EN_ARQUEO` con `abierto_en` de hace 30 h sale entre los turnos olvidados de A y no en
    los de B.

### Integración del esquema (`common/tenant/PrearqueoEsquemaIntegracionTest`, nuevo, perfil `test`)
Con JDBC y datos propios (empresa, usuario, caja, prefijo `v82-`): (a) un turno `EN_ARQUEO` tiene `abierto_caja` y
`abierto_cajero` con valor; (b) insertar otro `ABIERTO` en la misma caja o con el mismo cajero →
`DuplicateKeyException`; (c) al pasar a `CERRADO` quedan en `NULL` y ya se puede abrir otro; (d) `numero = 4` con
`origen = 'CAJERO'` viola el `CHECK`, con `'SUPERVISOR'` no; (e) `contado = -1` y `diferencia ≠ contado − esperado`
violan sus `CHECK`; (f) `uq_arqueo_medio` rechaza el mismo medio dos veces en un intento.

### Frontend (Vitest)
- `turno/prearqueo.spec.ts` (reemplaza las tres pruebas del cierre en `turno-formularios.spec.ts`):
  1. "Enviar conteo" deshabilitado hasta tener efectivo y los cuatro medios; el envío lleva el conteo por billete y los
     cuatro medios (también los ceros).
  2. Tras la respuesta: verdes bloqueados y vacíos, rojos editables y vacíos, "Te quedan 2 recuentos"; "Recontar" manda
     solo los rojos.
  3. **Sin montos del servidor:** con una respuesta simulada que además trae (por error) `esperado: 123456` y
     `diferencia: -7000`, el DOM no contiene "123.456" ni "7.000" y no hay ningún texto con `$` fuera del conteo propio.
  4. Todo verde → "Cerrar turno" llama `confirmarArqueo(..., false)` y emite el turno; algún rojo → "Cerrar con
     diferencia" pide confirmar y manda `aceptoDiferencia: true`; con 0 recuentos no hay "Recontar".
  5. "Adjuntar soporte" llama `subirSoporte` con el medio y el archivo y muestra "Con soporte".
  6. Con `enArqueo` pide `semaforo()` al iniciar y pinta el estado guardado.
- `mi-turno.spec.ts`: con `estado = EN_ARQUEO` se ve "Arqueo en curso" y el prearqueo, y no "Ir a vender", el selector
  ni los movimientos; ajustar "cambiar a cerrar…" y "el botón Cerrar turno…" al componente nuevo.
- `turno/arqueo-detalle.spec.ts`: intentos con origen, soportes con enlace y chip "Sin soporte".
- `caja.spec.ts`: chip "En arqueo"; "Recontar" solo con "Por aprobar", permiso y turno ajeno; el recuento se envía.
- `cajas-abiertas.spec.ts`: fila `EN_ARQUEO` con "Continuar arqueo" y sin retiro/gasto/ingreso.
- `features/pos/pos.spec.ts`: turno en arqueo → no vende y lleva a Mi
  turno. `ventas.spec.ts`: con `miTurno` en arqueo no ofrece anular en el turno.
- Arreglar la prueba NG0919 conocida solo si estorba (está en PROGRESS como pendiente aparte).

### e2e (`e2e/pruebas/venta-completa.spec.ts`)
El paso 4 cambia porque cambia la pantalla: "Cerrar turno" → heading "Prearqueo" → `#cc-BILLETE-100000` = 1 →
`#cc-TARJETA_DEBITO`, `#cc-TARJETA_CREDITO`, `#cc-TRANSFERENCIA`, `#cc-BILLETERA` = 0 → "Enviar conteo" → cinco
"Cuadra" → `getByRole('button', { name: 'Cerrar turno', exact: true })` → heading "Turno cerrado" y "El turno cuadró
dentro de la tolerancia.". Título del test: "…y cerrar el turno con prearqueo cuadrado". `scripts/sembrar_demo.py` no
cierra turnos: no cambia.

## Puerta de verificación (la corre el hilo principal antes del commit)
```
cd backend && ./mvnw clean && ./mvnw -q verify
cd backend && sh mvnw -B -ntp -q org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc -Ddoclint=all -Dshow=private
   -> ninguna línea "warning:" ni "error:"
cd frontend && npm run api:tipos && npm test && npx ng build
```
Más: las pruebas de fuga de §5 (tres tablas y seis endpoints) y la revisión en Docker solo con filas de la base o
peticiones en los registros.

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Un punto sigue tratando `EN_ARQUEO` como cerrado y mete dinero o muestra montos al cajero | Tabla §2.8 punto por punto; `abiertoDeBloqueado` no cambia (candado); pruebas 2 y 5 de la fuga; `respuesta`/`armar` probadas en `TurnoServiceTest` |
| El semáforo filtra un monto por un DTO reutilizado | DTO propio sin tipos numéricos de dinero (`SemaforoArqueoResponseTest`) + prueba del JSON en MockMvc y en MySQL real + prueba de DOM |
| La V82 falla a mitad (DDL no transaccional) | Probada en `supply_core_test` y en `copia_v82`; respaldo `/tmp/antes-v82.sql`; procedimiento de §1 |
| Doble clic o dos pestañas mandan dos intentos | Bloqueo pesimista del turno + único `uq_arqueo_intento` + `CHECK` del número (`INTENTO_DUPLICADO`) |
| Quien termina un arqueo ajeno (D80) ya ve el esperado en Cajas abiertas y "cuadra" sin contar | Es un permiso de confianza (`TURNO_OPERAR_AJENO`, solo el dueño por defecto); el intento queda a su nombre y en auditoría; no puede recontar como supervisor (P4) |
| El supervisor cuadra su propio turno mirando el esperado | P3 |
| Un soporte con datos completos de tarjeta | Texto en la pantalla; solo PDF e imágenes; lectura solo de quien ve el turno |
| `cerrar` (D83) cambia de comportamiento sin querer | Sigue escribiendo lo mismo en `turno_caja`; pruebas existentes de `/cerrar` (l.3521 y l.3599 de `AislamientoEmpresasTest`) sin cambios |
- **Deuda de pruebas (construcción del backend):** `backend/src/test/resources/spring.properties` sube el cache de contextos de prueba a 64 (`spring.test.context.cache.maxSize`). Los `@WebMvcTest` nuevos pasaron de los 32 contextos por defecto y el cache cerraba contextos completos, dejando el respaldo estático de `PermisosService` apuntando a un pool cerrado (fallaban pruebas ajenas). El ajuste lo tapa, no lo arregla: con más contextos abiertos puede dar "Too many connections" en MySQL. Pendiente de una spec aparte (quitar el estático o reducir contextos).

## Orden de construcción
V82 y su prueba de esquema → enums, entidades, repositorios y `CalculoCaja` → `TurnoAcceso`/`ConteoCaja` y los puntos
del paquete caja → prearqueo → arqueo final y `/cerrar` → recuento y detalle → soportes → controlador → puntos fuera
del paquete caja → fugas e integración → frontend (servicio y prearqueo, Mi turno/POS/Ventas, supervisión y Cajas
abiertas) → e2e → documentos → Docker. Detalle y archivos en `tasks.md`.
