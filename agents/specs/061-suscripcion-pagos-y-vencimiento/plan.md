# Plan 061

Revisado por el arquitecto el 2026-12-10 contra `develop` 41ca780 más lo que deja la 060. Rama de construcción
`feature/suscripcion-pagos`, sacada de `develop` **con la 060 ya mezclada** (usa `suscripcion.vence_en`,
`inicio_periodo` y `dias_prueba` de la V75). **Migración V76** (reservada). Decisiones tomadas el
2026-12-10: **D56 = (a)** (la gracia sigue trabajando normal con aviso diario) y **D57 = (a)** (pago continuo desde el
vencimiento; desde el día del pago si estaba suspendida). Con **D54 = (c)** (060) cada sede es una empresa del grupo con
su propia suscripción: este plan no cambia por eso (un pago y un vencimiento por sede; ver "Sedes" en la spec).

## Lo que hay hoy
- `Suscripcion` (V23 + V75): `empresa_id` único, `plan`, `estado` (PRUEBA, ACTIVA, MOROSA, SUSPENDIDA, CANCELADA),
  `motivo_estado`, `desde`, `actualizada_en`, `inicio_periodo`, `dias_prueba`, `vence_en`. Sin `@TenantId`.
- `EstadoSuscripcion`: `permiteAcceso` (no SUSPENDIDA ni CANCELADA), `permiteEscritura` (PRUEBA y ACTIVA),
  `puedePasarA` (transiciones manuales).
- `EmpresaPlataformaService.cambiarEstado`: motivo obligatorio para MOROSA, SUSPENDIDA y CANCELADA; al quitar acceso
  `refreshTokenRepository.revocarDeEmpresa(id, ahora)`; `accesoEmpresa.invalidar(id)`; auditoría `EMPRESA_ESTADO`.
- `AccesoEmpresaService`: caché de 30 s por empresa; 403 `SUSCRIPCION_SUSPENDIDA` / `SUSCRIPCION_MOROSA` /
  `MODULO_NO_CONTRATADO`.
- `PlataformaAuditoriaService.registrar(usuarioPlataformaId, accion, empresaId, exito, detalle)`: acepta usuario
  `null` (para el proceso automático); guarda en `REQUIRES_NEW`.
- Avisos: `NotificacionService.notificarRol(rol, evento, mensaje)` (bandeja + correo según `config_notificacion`, sin
  fila = activo); el correo sale después del commit por `EmailClient` (hoy `LogEmailClient`). `EventoNotificacion` es
  un enum guardado como `VARCHAR(80)`: un evento nuevo no pide migración. `configuracion()` lista **todos** los
  eventos del enum y `cambiarConfiguracion` deja apagar cualquiera.
- Procesos diarios por empresa: `ReabastecimientoJob` (lista ids con `EmpresaContexto.sinEmpresa`, cada empresa en
  `EmpresaContexto.como` y su propio `try`). Cron apagado en `application-test.yaml` con `"-"`.
- Reloj inyectable: patrón de `ClasificacionService` (constructor público con `Clock.systemDefaultZone()`, otro de
  paquete con `Clock`). Zona: `TZ=America/Bogota` en Docker.
- Front de la empresa: `SesionService.cargarContexto()` lee `/api/empresa/modulos` **una vez** (al entrar o recargar);
  `tieneModulo()`; `seccionesVisibles(tieneRol)` en `core/navegacion/menu.ts` filtra por rol; `shell.html` pinta
  candados (`bloqueada()`, `categoriaBloqueada()`) en el riel (≈18), las pestañas (≈161) y el menú (≈256);
  `inicio.ts/html` hace lo mismo con tarjetas bloqueadas (≈26, ≈116-135). `auth.interceptor.ts` solo trata el 401.
- Consola: `layout/plataforma-shell/plataforma-shell.ts` (enlaces Empresas, Grupos, Auditoría), `PlataformaService`.

## Reglas que aplican
1. **Java calcula fechas y dinero.** Fechas con `LocalDate` y el `Clock`; valores con `BigDecimal` (escala 2, COP);
   totales por estado sumados en Java. La pantalla muestra lo que llega (también la vista previa del periodo).
2. **Pagos inmutables:** no hay `PUT`; solo cambios de estado y anulación con motivo; todo en `auditoria_plataforma`.
3. **Una sola escritura a la vez por empresa:** registrar, recibir, anular y el proceso diario bloquean la fila de
   `suscripcion` (`PESSIMISTIC_WRITE`) antes de leer `vence_en`.
4. **Proceso idempotente:** cada aviso se anota en `aviso_suscripcion` con un único (empresa, vencimiento, tipo, día);
   si ya existe, no se repite. La suspensión vuelve a leer el estado bajo bloqueo.
5. **Empresa del JWT:** `/api/empresa/modulos` busca la suscripción con `EmpresaContexto.requerida()` (la tabla no
   tiene `@TenantId`: el filtro va a mano). Prueba de fuga.
6. **La consola no lee negocio:** el proceso entra a cada empresa solo para avisar a sus `ADMIN_SISTEMA`
   (`EmpresaContexto.como`, como el alta).
7. Pasarela fuera: ningún cobro, solo registro. Javadoc en todo; doclint; sin dependencias; no se edita ninguna `V*`.

## Base de datos (V76)
Archivo: `backend/src/main/resources/db/migration/V76__pagos_suscripcion.sql`.
```sql
-- Spec 061: pagos de la suscripción (solo registro, sin pasarela) y avisos de vencimiento.
CREATE TABLE pago_suscripcion (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id            BIGINT        NOT NULL,
    valor                 DECIMAL(18,2) NOT NULL,
    moneda                CHAR(3)       NOT NULL DEFAULT 'COP',
    metodo                ENUM('TRANSFERENCIA','EFECTIVO','TARJETA_DEBITO','TARJETA_CREDITO','OTRO') NOT NULL,
    referencia            VARCHAR(100)  NULL,
    estado                ENUM('PENDIENTE','EN_PROCESO','RECIBIDO','ANULADO') NOT NULL,
    meses                 TINYINT       NOT NULL,
    fecha_pago            DATE          NOT NULL,
    nota                  VARCHAR(500)  NULL,
    -- Se llenan al recibirlo: el vencimiento que había, y el periodo que cubrió (desde = base, hasta = nuevo vence_en)
    vence_anterior        DATE          NULL,
    periodo_desde         DATE          NULL,
    periodo_hasta         DATE          NULL,
    recibido_en           DATETIME      NULL,
    motivo_anulacion      VARCHAR(500)  NULL,
    anulado_en            DATETIME      NULL,
    registrado_por        BIGINT        NULL,      -- usuario_plataforma
    creado_en             DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_pago_susc_empresa (empresa_id, creado_en),
    INDEX idx_pago_susc_estado (estado, fecha_pago),
    CONSTRAINT fk_pago_susc_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_pago_susc_usuario FOREIGN KEY (registrado_por) REFERENCES usuario_plataforma(id),
    CONSTRAINT chk_pago_susc_valor CHECK (valor > 0),
    CONSTRAINT chk_pago_susc_meses CHECK (meses BETWEEN 1 AND 12),
    CONSTRAINT chk_pago_susc_recibido CHECK (estado <> 'RECIBIDO' OR (periodo_desde IS NOT NULL AND periodo_hasta IS NOT NULL)),
    CONSTRAINT chk_pago_susc_anulado CHECK (estado <> 'ANULADO' OR motivo_anulacion IS NOT NULL)
) ENGINE=InnoDB;

-- Un aviso por empresa, vencimiento, tipo y día: el proceso diario puede correr dos veces sin repetir nada.
CREATE TABLE aviso_suscripcion (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id     BIGINT   NOT NULL,
    vence_en       DATE     NOT NULL,
    tipo           ENUM('POR_VENCER','GRACIA','SUSPENSION') NOT NULL,
    dia            DATE     NOT NULL,
    destinatarios  INT      NOT NULL DEFAULT 0,
    creado_en      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_aviso_susc (empresa_id, vence_en, tipo, dia),
    CONSTRAINT fk_aviso_susc_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id)
) ENGINE=InnoDB;

-- Distingue la suspensión por falta de pago (un pago la reactiva) de la que hace el dueño a mano (no).
ALTER TABLE suscripcion ADD COLUMN suspension_automatica TINYINT(1) NOT NULL DEFAULT 0;
```
Son tablas **de la plataforma** (como `suscripcion`): llevan `empresa_id` pero no `@TenantId`; ninguna ruta de empresa
las lee. `./mvnw clean` después de crear la migración.

## Backend

### B1. Reglas puras (sin Spring, con pruebas propias)
**`plataforma/service/CalculoPeriodo`** (final, estático):
- `base(Suscripcion s, LocalDate hoy)` (D57 = a):
  - `estado == SUSPENDIDA && suspensionAutomatica` → `hoy`;
  - `venceEn != null` → `venceEn`;
  - `inicioPeriodo != null` → `inicioPeriodo`;
  - si no → `hoy`.
- `hasta(LocalDate base, int meses)` = `base.plusMonths(meses)` (Java recorta al último día del mes: 31-ene + 1 =
  28-feb; se acepta y se documenta).
- `Periodo(desde, hasta)` record.

**`plataforma/service/ReglaVencimiento`** (final, estático) con `GRACIA_DIAS = 4` y `AVISO_PREVIO_DIAS = 3`:
- `Situacion situacion(EstadoSuscripcion e, LocalDate venceEn, LocalDate hoy)`: `SIN_VENCIMIENTO` (venceEn null),
  `AL_DIA` (hoy < vence − 3), `POR_VENCER` (vence − 3 ≤ hoy < vence), `EN_GRACIA` (vence ≤ hoy, con acceso),
  `SUSPENDIDA`, `CANCELADA` (por estado). Enum `Situacion` nuevo en `plataforma/enums`.
- `Accion accion(EstadoSuscripcion e, LocalDate venceEn, LocalDate hoy, boolean previoEnviado, LocalDate primerAvisoGracia,
  boolean graciaHoyEnviada)` → `NADA`, `AVISO_PREVIO`, `AVISO_GRACIA` o `SUSPENDER`:
  - solo actúa con `e` en PRUEBA, ACTIVA o MOROSA y `venceEn != null`;
  - `vence − 3 ≤ hoy < vence` y `!previoEnviado` → `AVISO_PREVIO` (si el proceso no corrió el día −3, avisa el −2 o el
    −1);
  - `hoy ≥ vence`: si `primerAvisoGracia == null` → `AVISO_GRACIA`; si `hoy ≥ max(vence + 4, primerAvisoGracia + 4)` →
    `SUSPENDER`; si no y `!graciaHoyEnviada` → `AVISO_GRACIA`; si no → `NADA`.
- `graciaHasta(venceEn)` = `venceEn.plusDays(3)` (último día para pagar, para los textos).

### B2. Entidad, repositorios y DTO
- `PagoSuscripcion` (entidad, `plataforma/entity`), enums `MetodoPagoSuscripcion`, `EstadoPagoSuscripcion`.
- `AvisoSuscripcion` (entidad) y enum `TipoAvisoSuscripcion`.
- `Suscripcion`: `suspensionAutomatica` (boolean).
- `SuscripcionRepository`: `@Lock(PESSIMISTIC_WRITE) @Query("select s from Suscripcion s where s.empresaId = :id")
  Optional<Suscripcion> bloquearPorEmpresa(Long id)`; `findByVenceEnIsNotNullAndEstadoIn(Collection<EstadoSuscripcion>)`.
- `PagoSuscripcionRepository`: búsqueda paginada con filtros opcionales (empresa, estado, fecha desde/hasta) por
  JPQL; `findTopByEmpresaIdAndEstadoOrderByRecibidoEnDescIdDesc` (último recibido); `sumarPorEstado(filtros)` que
  devuelve `(estado, suma)` agrupado (la suma la hace la base sobre `DECIMAL`, el total general lo suma Java en
  `BigDecimal`).
- `AvisoSuscripcionRepository`: `existsByEmpresaIdAndVenceEnAndTipo`, `existsByEmpresaIdAndVenceEnAndTipoAndDia`,
  `primerDia(empresaId, venceEn, tipo)` (`min(dia)`).
- DTO en `plataforma/dto/PagoDtos` (contenedor como `EmpresaCambiosRequests`):
  - `PagoNuevo(@NotNull @Positive empresaId, @NotNull @DecimalMin("1") @Digits(16,2) BigDecimal valor, @NotNull
    metodo, @Size(max=100) referencia, @NotNull estado (PENDIENTE|EN_PROCESO|RECIBIDO), @NotNull @Min(1) @Max(12)
    Integer meses, @NotNull @PastOrPresent LocalDate fechaPago, @Size(max=500) nota)`;
  - `CambioEstadoPago(@NotNull estado)` (EN_PROCESO o RECIBIDO); `AnularPago(@NotBlank @Size(max=500) motivo)`;
  - `FijarVencimiento(@NotNull @FutureOrPresent LocalDate venceEn, @NotBlank @Size(max=500) motivo)`;
  - `PagoResponse(id, empresaId, empresaNombre, valor, moneda, metodo, referencia, estado, meses, fechaPago, nota,
    periodoDesde, periodoHasta, recibidoEn, motivoAnulacion, anuladoEn, registradoPor (nombre), creadoEn)`;
  - `VistaPrevia(periodoDesde, periodoHasta, reactiva)`; `ResumenPagos(List<TotalEstado>, BigDecimal totalRecibido)`;
  - `SuscripcionResponse(estado, inicioPeriodo, diasPrueba, venceEn, situacion, graciaHasta, diasParaVencer,
    suspensionAutomatica, ultimoPagoRecibido)`.
- `empresaNombre` lo arma el servicio con un mapa id → nombre comercial de `EmpresaRepository` (una consulta por
  página, no una por fila).

### B3. `PagoSuscripcionService` (nuevo, `plataforma/service`)
Con `Clock` (patrón de `ClasificacionService`). Todos los métodos de escritura `@Transactional` y con
`PlataformaActual.usuario().id()` en la auditoría.
- `registrar(PagoNuevo)`: empresa existe (404); suscripción `bloquearPorEmpresa`; CANCELADA → 409
  `SUSCRIPCION_CANCELADA`; referencia obligatoria si método ≠ EFECTIVO (400 `REFERENCIA_OBLIGATORIA`); valor con
  escala 2 (`setScale(2, HALF_UP)` solo si viene con más decimales: mejor rechazar con `@Digits`); guarda en el estado
  pedido; si es RECIBIDO, `aplicar(pago, s)`. Auditoría `PAGO_REGISTRAR` `"empresa=..; valor=..; meses=..; estado=.."`.
- `cambiarEstado(id, CambioEstadoPago)`: PENDIENTE → EN_PROCESO o RECIBIDO; EN_PROCESO → RECIBIDO o PENDIENTE; lo demás
  409 `TRANSICION_INVALIDA`. Bloquear la suscripción **antes** de leer el pago (mismo orden de bloqueo que
  `registrar`). Al pasar a RECIBIDO, `aplicar`. Auditoría `PAGO_ESTADO`.
- `aplicar(pago, s)` (privado):
  1. `base = CalculoPeriodo.base(s, hoy)`; `hasta = CalculoPeriodo.hasta(base, pago.meses)`.
  2. `pago.venceAnterior = s.venceEn`; `periodoDesde = base`; `periodoHasta = hasta`; `recibidoEn = ahora`; estado
     RECIBIDO.
  3. `s.venceEn = hasta`; si `s.estado` es PRUEBA o MOROSA → ACTIVA (motivo `null`); si SUSPENDIDA y
     `suspensionAutomatica` y `hasta.isAfter(hoy)` → ACTIVA, `suspensionAutomatica = false`, motivo `null` y auditoría
     `SUSCRIPCION_REACTIVAR_AUTO`. `actualizadaEn = ahora`.
  4. `accesoEmpresa.invalidar(empresaId)` **después del commit** (`TransactionSynchronization.afterCommit`; si se
     invalida antes, otra petición puede volver a cachear el estado viejo).
- `anular(id, AnularPago)`: bloquear suscripción; ANULADO → 409; si RECIBIDO: debe ser el último recibido **y**
  `s.venceEn.equals(pago.periodoHasta)` (si no, 409 `PAGO_NO_ES_EL_ULTIMO` "Anule primero los pagos posteriores o
  fije el vencimiento a mano"); entonces `s.venceEn = pago.venceAnterior`. No cambia el estado de la suscripción (si
  queda vencida, el proceso diario la lleva por el ciclo normal, con avisos). Guarda motivo y fecha. Auditoría
  `PAGO_ANULAR` con el vencimiento antes y después.
- `vistaPrevia(empresaId, meses)` (solo lectura, sin bloqueo): `Periodo` con las mismas funciones, y `reactiva` si la
  aplicación la reactivaría. **Misma lógica que `aplicar`** (extraer a un método común para que no se separen).
- `buscar(filtros, pageable)` (`@PageableDefault(size = 20)`, orden `creadoEn desc`) y `resumen(filtros)`.
- `historialDe(empresaId)`: todos los pagos de la empresa (para el detalle).

### B4. Suscripción en la consola (`EmpresaPlataformaService` o un `SuscripcionPlataformaService` nuevo)
- `GET /api/plataforma/empresas/{id}/suscripcion` → `SuscripcionResponse` (situación y días con `ReglaVencimiento`).
- `PUT /api/plataforma/empresas/{id}/vencimiento` (`FijarVencimiento`): bloquear; CANCELADA → 409; guarda `venceEn`;
  no cambia el estado. Auditoría `SUSCRIPCION_VENCIMIENTO` con antes, después y motivo.
- `cambiarEstado` (existe): al pasar a **ACTIVA** desde SUSPENDIDA o MOROSA, si `venceEn != null && venceEn <= hoy` →
  409 `SUSCRIPCION_VENCIDA` ("Registre un pago o fije un vencimiento"). Al pasar a SUSPENDIDA a mano,
  `suspensionAutomatica = false`. Al reactivar, `suspensionAutomatica = false`.
- `ajustarPrueba` (060 B5): sin cambio; ya exige PRUEBA y un pago recibido la pasa a ACTIVA.
- `EmpresaPlataformaResponse` suma `situacion` (para la lista: "Por vencer", "En gracia").

### B5. Proceso diario
- `VencimientoSuscripcionJob` (`@Component`): `@Scheduled(cron = "${app.plataforma.vencimientos-cron:0 30 6 * * *}")`
  `revisar()`: lista con `EmpresaContexto.sinEmpresa(() -> suscripcionRepository.findByVenceEnIsNotNullAndEstadoIn(
  PRUEBA, ACTIVA, MOROSA))`; por cada una, en su propio `try` (como `ReabastecimientoJob`):
  `EmpresaContexto.como(empresaId, () -> paso.revisar(empresaId, hoy))`. Log del total avisado y suspendido.
  `application-test.yaml`: `vencimientos-cron: "-"`. `application.yaml`: la línea comentada con el valor por defecto.
- `VencimientoSuscripcionPaso` (`@Service`, `@Transactional` por empresa):
  1. `s = bloquearPorEmpresa(empresaId)`; recalcular con `ReglaVencimiento.accion(...)` (el estado pudo cambiar).
  2. `AVISO_PREVIO` / `AVISO_GRACIA`: insertar `AvisoSuscripcion(empresa, vence, tipo, hoy)` y `flush`; si choca el
     único (`DataIntegrityViolationException`), salir sin avisar (otra instancia ya lo hizo). Luego
     `notificacionService.notificarRol(Roles.ADMIN_SISTEMA, evento, mensaje)` y guardar `destinatarios`.
  3. `SUSPENDER`: `estado = SUSPENDIDA`, `motivoEstado = "Suspendida por falta de pago: venció el dd/MM/yyyy"`,
     `suspensionAutomatica = true`, `actualizadaEn`; `refreshTokenRepository.revocarDeEmpresa(empresaId, ahora)`;
     aviso `SUSPENSION` (mismo único) y notificación `SUSCRIPCION_SUSPENDIDA`; `accesoEmpresa.invalidar` después del
     commit; auditoría global `SUSCRIPCION_SUSPENDER_AUTO` con usuario `null`.
  4. `AVISO_*` también en la auditoría global (`SUSCRIPCION_AVISO`, detalle con tipo y destinatarios).
- Textos (fechas `dd/MM/yyyy`, sin montos):
  - previo: "Tu suscripción a Ferrexia vence el 10/01/2027. Registra tu pago antes de esa fecha para no perder el
    servicio.";
  - gracia: "Tu suscripción venció el 10/01/2027. Tienes hasta el 13/01/2027 para pagar; el 14/01/2027 se suspende el
    servicio.";
  - suspensión: "Suspendimos el servicio de tu empresa por falta de pago. Comunícate con Ferrexia para reactivarlo."
  - En prueba, "Tu periodo de prueba termina el ..." en lugar de "Tu suscripción vence el ...".

### B6. Eventos obligatorios
- `EventoNotificacion`: `SUSCRIPCION_POR_VENCER`, `SUSCRIPCION_EN_GRACIA`, `SUSCRIPCION_SUSPENDIDA`, con Javadoc, y un
  método `boolean obligatorio()` (true para estos tres).
- `NotificacionService.canalActivo`: si `evento.obligatorio()` → `true` sin mirar la configuración.
  `configuracion()` los omite; `cambiarConfiguracion(...)` con uno de ellos → 409 `EVENTO_OBLIGATORIO`.
- `AccionPlataforma`: `PAGO_REGISTRAR`, `PAGO_ESTADO`, `PAGO_ANULAR`, `SUSCRIPCION_VENCIMIENTO`, `SUSCRIPCION_AVISO`,
  `SUSCRIPCION_SUSPENDER_AUTO`, `SUSCRIPCION_REACTIVAR_AUTO`.

### B7. Vencimiento para el Dueño de la empresa
- `ModulosEmpresaResponse` suma `Vencimiento vencimiento` (record `venceEn`, `situacion`, `graciaHasta`,
  `diasParaVencer`), **solo** si `SesionActual.usuario().roles()` contiene `ADMIN_SISTEMA` (roles propios, como
  D23/D24) y la situación es `POR_VENCER` o `EN_GRACIA`; si no, `null`.
- `EmpresaController.modulos()` lo arma con `suscripcionRepository.findByEmpresaId(EmpresaContexto.requerida())`
  (no usar la caché de `AccesoEmpresaService` para esto: la fecha debe estar al día; es una lectura por carga de
  contexto).

### B8. Rutas de la consola
`PlataformaPagoController` (`/api/plataforma/pagos`):
| Método | Ruta | Qué |
|---|---|---|
| GET | `/api/plataforma/pagos?empresaId&estado&desde&hasta&page&size` | Lista paginada (20) |
| GET | `/api/plataforma/pagos/resumen?empresaId&estado&desde&hasta` | Totales por estado (Java) |
| GET | `/api/plataforma/pagos/vista-previa?empresaId&meses` | Periodo que cubriría |
| POST | `/api/plataforma/pagos` | Registrar (201) |
| PATCH | `/api/plataforma/pagos/{id}/estado` | En proceso / recibido |
| POST | `/api/plataforma/pagos/{id}/anular` | Anular con motivo |

Y en `/api/plataforma/empresas/{id}`: `GET /suscripcion`, `GET /pagos` (historial), `PUT /vencimiento`. Javadoc de cada
método con sus códigos de error.

## Frontend

### F1. Módulos que desaparecen (punto 8)
- `core/navegacion/menu.ts`: `seccionesVisibles(tieneRol, tieneModulo)` filtra también `o => tieneModulo(o.modulo)`;
  las secciones vacías salen. Actualizar Javadoc y los que la llaman (`shell.ts`, `inicio.ts`, y cualquier otro).
- `layout/shell/shell.html` y `.ts`: quitar las ramas `@if (bloqueada(op))` / `categoriaBloqueada(seccion)` (riel,
  pestañas y menú) y los métodos que queden sin uso; quitar el CSS de `.bloqueada`/`.candado` si nadie más lo usa.
- `features/inicio/inicio.{ts,html}`: sin tarjetas bloqueadas; `bloqueada()` y su uso se van.
- `core/sesion/sesion.service.ts`: método `recargarModulos()` (vuelve a pedir `/api/empresa/modulos` y fija la señal);
  llamarlo en `refrescar()` tras guardar el token nuevo (cada renovación, ≤15 min).
- `core/http/auth.interceptor.ts`: ante un **403** cuyo cuerpo trae `codigo` `MODULO_NO_CONTRATADO`,
  `SUSCRIPCION_MOROSA` o `SUSCRIPCION_SUSPENDIDA`, llamar `sesion.recargarModulos()` (sin reintentar la petición) y
  dejar pasar el error.

### F2. Franja del Dueño
- `layout/shell/shell.html`: si `sesion.modulos()?.vencimiento` existe, una franja arriba (rol `status`): "Tu
  suscripción vence el 10/01/2027 (en 3 días)" o "Tu suscripción venció. Tienes hasta el 13/01/2027 para pagar." con
  los datos tal como llegan (fechas formateadas con el pipe `fecha`; los días vienen calculados del servidor).

### F3. Consola: sección Pagos
- Ruta `plataforma/pagos` (`app.routes.ts`), enlace "Pagos" en `plataforma-shell.ts`.
- `features/plataforma/pagos.{ts,html}`: filtros (empresa, estado, desde, hasta); tarjetas con los totales del
  resumen; tabla (fecha del pago, empresa, valor, método, referencia, meses, periodo, estado) paginada de 20; acciones
  por fila según estado (En proceso, Marcar recibido, Anular con motivo).
- "Registrar pago" (`sc-ventana-vidrio`): empresa (buscador de la lista de empresas), valor (`scCifra`), método,
  referencia (obligatoria si no es efectivo), estado, meses (1 a 120; botones 1, 3, 6, 12, 24, 36, 60; ajustado el 2026-12-16, V79), fecha del pago, nota. Al
  cambiar empresa o meses pide `vista-previa` y muestra "Cubre del ... al ..." y "Reactiva la empresa" si aplica.
- `features/plataforma/empresas.html` (detalle): tarjeta **Suscripción** (estado, situación, inicio, vence, gracia
  hasta, botón **Fijar vencimiento**) y su **historial de pagos**; la lista de empresas muestra la situación ("Por
  vencer", "En gracia") junto al estado.
- `PlataformaService`: `pagos`, `resumenPagos`, `vistaPrevia`, `registrarPago`, `cambiarEstadoPago`, `anularPago`,
  `suscripcion`, `pagosDeEmpresa`, `fijarVencimiento`.
- Textos de las acciones nuevas en `auditoria-global.ts`.

### F4. Tipos
`npm run api:tipos` (o a mano y anotarlo).

## Pruebas

### Backend unitarias
- **`CalculoPeriodoTest`**: al día (vence 10-ene, 3 meses → 10-abr); en prueba (vence = fin de prueba → base);
  sin vencimiento con inicio (inicio 1-dic, 1 mes → 1-ene); sin nada (hoy); suspendida automática (hoy + 1 mes);
  suspendida a mano con vence → desde vence (no reactiva, ver servicio); 31-ene + 1 → 28-feb.
- **`ReglaVencimientoTest`** (tabla de casos, vence 10-ene): 6-ene NADA; 7-ene AVISO_PREVIO; 8-ene con previo enviado
  NADA; 9-ene sin previo AVISO_PREVIO (recupera); 10-ene AVISO_GRACIA; 11-ene con gracia de hoy enviada NADA; 13-ene
  AVISO_GRACIA; 14-ene con primer aviso el 10 → SUSPENDER; 20-ene sin ningún aviso de gracia → AVISO_GRACIA (no
  suspende); 24-ene con primer aviso el 20 → SUSPENDER; SUSPENDIDA/CANCELADA → NADA; `venceEn` null → NADA;
  situaciones `AL_DIA`, `POR_VENCER`, `EN_GRACIA`.
- **`PagoSuscripcionServiceTest`** (reloj fijo, repositorios simulados):
  - recibido de 3 meses sobre ACTIVA vence 10-ene → `venceEn` 10-abr, `venceAnterior` 10-ene, periodo 10-ene..10-abr;
  - pendiente no cambia `venceEn`; marcarlo recibido sí; PENDIENTE → ANULADO; RECIBIDO → EN_PROCESO 409;
  - PRUEBA que paga → ACTIVA; MOROSA que paga → ACTIVA;
  - SUSPENDIDA automática que paga 1 mes el 20-ene → ACTIVA, vence 20-feb, auditoría `SUSCRIPCION_REACTIVAR_AUTO`;
  - SUSPENDIDA a mano que paga → sigue SUSPENDIDA, vence se extiende desde el vencimiento;
  - CANCELADA → 409; transferencia sin referencia → 400 `REFERENCIA_OBLIGATORIA`; efectivo sin referencia pasa;
  - anular el último recibido → `venceEn` vuelve a `venceAnterior`; anular uno anterior → 409 `PAGO_NO_ES_EL_ULTIMO`;
  - `vistaPrevia` da el mismo periodo que luego guarda `aplicar` (misma entrada, mismo resultado);
  - `resumen` suma en `BigDecimal` (3 pagos de 150.000,50 → 451.501,50).
- **`VencimientoSuscripcionPasoTest`**: aviso previo inserta `aviso_suscripcion` y llama `notificarRol(ADMIN_SISTEMA,
  SUSCRIPCION_POR_VENCER, ...)`; si el insert choca (`DataIntegrityViolationException`) no notifica; suspender deja
  SUSPENDIDA con `suspensionAutomatica`, revoca refresh tokens y audita con usuario `null`; si al bloquear ya está
  ACTIVA con vence futuro (pagó mientras tanto) → NADA.
- **`VencimientoSuscripcionJobTest`**: un error en una empresa no impide seguir con la siguiente.
- **`NotificacionServiceTest`**: un evento obligatorio se entrega aunque la empresa tenga su fila apagada;
  `configuracion()` no lo lista; `cambiarConfiguracion` → 409 `EVENTO_OBLIGATORIO`.
- **`EmpresaPlataformaServiceTest`**: reactivar a mano con `venceEn` pasado → 409 `SUSCRIPCION_VENCIDA`; con
  `venceEn` futuro → ACTIVA y `suspensionAutomatica = false`; suspender a mano deja `suspensionAutomatica = false`.
- **`EmpresaController` / `ModulosEmpresaResponse`**: con `ADMIN_SISTEMA` y vence en 2 días trae `vencimiento`; con
  CAJERO no; AL_DIA no.

### Integración (MySQL real)
- **`VencimientoSuscripcionIntegracionTest`** (nuevo, perfil `test`): empresa en PRUEBA con `vence_en` = hoy − 4 y un
  aviso de gracia del día hoy − 4 → `paso.revisar` la suspende; correrlo otra vez no crea otro aviso (`COUNT(*)` de
  `aviso_suscripcion` igual) ni otra auditoría; el admin de esa empresa tiene la notificación `SUSCRIPCION_EN_GRACIA`
  de días anteriores y los usuarios sin `ADMIN_SISTEMA` no tienen ninguna.

### Fuga entre empresas (`AislamientoEmpresasTest`)
- `elVencimientoDelDuenoEsDeSuEmpresa`: A con vence en 2 días y B al día. `GET /api/empresa/modulos` con el Dueño de B
  no trae `vencimiento`; con el Dueño de A trae la fecha de A; con un CAJERO de A no trae nada.
- `unTokenDeEmpresaNoEntraALosPagosDeLaConsola`: con el token del Dueño de A, `GET /api/plataforma/pagos`,
  `POST /api/plataforma/pagos` y `GET /api/plataforma/empresas/{A}/suscripcion` → 401/403 (no 2xx).
- `losAvisosDeVencimientoSoloLlegaALosDuenosDeSuEmpresa`: el paso de A no crea notificaciones en B (contar por
  `empresa_id`).

### Frontend (Vitest)
- `menu` / `shell.spec.ts` / `inicio.spec.ts`: con `COMPRAS` apagado no aparece ninguna opción de compras ni su
  categoría (y no hay candados en el DOM).
- `auth.interceptor` (spec): un 403 `MODULO_NO_CONTRATADO` llama `recargarModulos`; un 403 de otro código no.
- `sesion.service.spec.ts`: `refrescar()` recarga los módulos.
- Franja: el Dueño con `vencimiento` la ve con el texto tal cual; sin `vencimiento` no hay franja.
- `pagos.spec.ts`: la referencia es obligatoria salvo efectivo; la vista previa se muestra tal como llega; anular pide
  motivo; los totales se muestran tal como llegan (la pantalla no suma).

### Cierre
- `cd backend && ./mvnw verify` (doclint) y `cd frontend && npm test`.
- Docker (o local con `app.plataforma.vencimientos-cron` cada minuto en `application-local.yaml`): crear una empresa
  en prueba de 3 días → aviso previo en la bandeja del Dueño (y no en la del cajero) y la franja; "Fijar vencimiento"
  a hoy → aviso de gracia; correr dos veces y ver que no se repite. La suspensión al quinto día se comprueba con
  `VencimientoSuscripcionIntegracionTest` (no se espera 4 días en Docker). Registrar un pago recibido de 1 mes y ver el
  nuevo vencimiento y el historial. Apagar un módulo desde la consola y ver que desaparece del menú tras renovar la
  sesión o al primer 403.
- Con un grupo de dos sedes (060): registrar un pago solo a una y comprobar que la otra conserva su vencimiento; el
  super administrador ve el aviso de la sede por vencer al entrar a ella.
