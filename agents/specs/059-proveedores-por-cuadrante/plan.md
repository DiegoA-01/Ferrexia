# Plan 059

Rama `feature/proveedores-por-cuadrante`, desde `develop` a146b3f (specs hasta la 062, última migración V77).
Migración **V78** (reservada en el índice). Alcance recortado: partes B, C y D; la parte A (pesos de cotizaciones por
cuadrante, D41) queda fuera (ver `spec.md`). Decisiones tomadas el 2026-12-11: D43 = a, D44 = a, D60 = a, D61 = a y D62 = a
(spec aprobada).

## Lo que hay hoy y se reutiliza (no se rehace)
- `ClasificacionService.cuadrantesDe(Collection<Long>)` (~línea 774): cuadrante efectivo por producto (manual o
  calculado; la variante toma el de su general). **Único lugar** donde se decide el cuadrante de un producto.
- `Cuadrante` (`compra/clasificacion/enums`): ESTRATEGICO, APALANCADO, CUELLO_BOTELLA, RUTINARIO, con `critico()`.
- `IndicadoresEvaluacion` (6 indicadores 0–100, `null` = sin datos) y `score()` (promedio simple de los que tienen
  datos). `CalculadoraRecepcion` los calcula; `RecepcionService:275` llama `EvaluacionProveedorService.registrar`.
- `AvisoProveedorService.avisar(p, evento, rfqId, ordenId, mensaje)`: `rfq_id` y `orden_id` admiten `null` (V66).
- `RfqService`: `sugeridos` (habilitados por categoría), `validarInvitados`, `alertas`, `abrir`; `rfq_proveedor`
  (entidad `RfqProveedor`) es la invitación.
- `SolicitudService.aplicarProveedores` (~línea 499) y `proveedoresElegibles()` (`GET /api/solicitudes/proveedores`).
- Patrón de tarea programada por empresa: `ClasificacionJob` (`EmpresaContexto.sinEmpresa` + `EmpresaContexto.como`).
- Patrón de permisos y eventos en migración: V74 (líneas 63-80).

**No se toca:** `config_pesos_evaluacion`, `PesosService`, `AnalisisService`, `MotorComparacion` (parte A, fuera).

## Base de datos: `V78__proveedores_por_cuadrante.sql`
Toda tabla nueva lleva `empresa_id NOT NULL` con FK a `empresa` y su entidad usa `@TenantId`. Consultas en JPQL; si
alguna es nativa, lleva `empresa_id` a mano.

```sql
-- 1. Pesos para calificar proveedores (D60 = a). Una versión activa por (empresa, cuadrante).
CREATE TABLE pesos_calificacion_proveedor (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id    BIGINT NOT NULL,
    cuadrante     ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NOT NULL,
    puntualidad   DECIMAL(5,2) NOT NULL,
    cantidad      DECIMAL(5,2) NOT NULL,
    calidad       DECIMAL(5,2) NOT NULL,
    precio        DECIMAL(5,2) NOT NULL,
    respuesta     DECIMAL(5,2) NOT NULL,
    incidencias   DECIMAL(5,2) NOT NULL,
    activo        TINYINT(1) NOT NULL DEFAULT 1,
    activo_unico  TINYINT GENERATED ALWAYS AS (IF(activo = 1, 1, NULL)) STORED,
    vigente_desde DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    vigente_hasta DATETIME NULL,
    usuario_id    BIGINT NULL,                     -- NULL = siembra
    UNIQUE KEY uq_pesos_calif_activa (empresa_id, cuadrante, activo_unico),
    CONSTRAINT chk_pesos_calif_rango CHECK (puntualidad BETWEEN 0 AND 100 AND cantidad BETWEEN 0 AND 100
        AND calidad BETWEEN 0 AND 100 AND precio BETWEEN 0 AND 100 AND respuesta BETWEEN 0 AND 100
        AND incidencias BETWEEN 0 AND 100),
    CONSTRAINT chk_pesos_calif_suma CHECK (puntualidad + cantidad + calidad + precio + respuesta + incidencias = 100),
    CONSTRAINT fk_pesos_calif_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_pesos_calif_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id)
) ENGINE=InnoDB;
-- Siembra para las empresas existentes (tabla de D60): E 25/15/25/10/15/10, CB 30/25/20/5/10/10,
-- A 15/15/15/35/10/10, R 20/20/10/20/15/15 (orden: puntualidad, cantidad, calidad, precio, respuesta, incidencias).
INSERT INTO pesos_calificacion_proveedor (empresa_id, cuadrante, puntualidad, cantidad, calidad, precio, respuesta, incidencias)
SELECT e.id, v.c, v.pu, v.ca, v.cl, v.pr, v.re, v.inc FROM empresa e CROSS JOIN (
    SELECT 'ESTRATEGICO' c, 25 pu, 15 ca, 25 cl, 10 pr, 15 re, 10 inc
    UNION ALL SELECT 'CUELLO_BOTELLA', 30, 25, 20, 5, 10, 10
    UNION ALL SELECT 'APALANCADO', 15, 15, 15, 35, 10, 10
    UNION ALL SELECT 'RUTINARIO', 20, 20, 10, 20, 15, 15) v;

-- 2. Puntaje mínimo (D61 = a).
ALTER TABLE empresa ADD COLUMN puntaje_minimo_proveedor DECIMAL(5,2) NOT NULL DEFAULT 70.00,
    ADD CONSTRAINT chk_empresa_puntaje_minimo CHECK (puntaje_minimo_proveedor BETWEEN 0 AND 100);

-- 3. Evaluación: cuadrante, versión de pesos y regla con que se calculó (1 = promedio simple anterior a la 059).
ALTER TABLE evaluacion_proveedor
    ADD COLUMN cuadrante ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    ADD COLUMN pesos_calificacion_id BIGINT NULL,
    ADD COLUMN version_calculo TINYINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_evaluacion_pesos_calif FOREIGN KEY (pesos_calificacion_id) REFERENCES pesos_calificacion_proveedor(id),
    ADD KEY ix_evaluacion_periodo (empresa_id, proveedor_id, version_calculo, creado_en);

-- 4. Proveedor: marca "en observación" (D43 = a) y percepción.
ALTER TABLE proveedor
    ADD COLUMN en_observacion_desde  DATETIME NULL,
    ADD COLUMN en_observacion_motivo VARCHAR(300) NULL,
    ADD COLUMN percepcion ENUM('NUCLEO','DESARROLLO','EXPLOTAR','MOLESTIA') NULL;

-- 5. Puntaje de cada proveedor por periodo (D62 = a: mes calendario). Idempotencia del job.
CREATE TABLE periodo_proveedor (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id   BIGINT NOT NULL,
    proveedor_id BIGINT NOT NULL,
    periodo      DATE NOT NULL,                    -- primer día del mes
    puntaje      DECIMAL(5,2) NOT NULL,
    evaluaciones INT NOT NULL,
    minimo       DECIMAL(5,2) NOT NULL,            -- el vigente al procesar
    bajo_minimo  TINYINT(1) NOT NULL,
    creado_en    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_periodo_proveedor (empresa_id, proveedor_id, periodo),
    CONSTRAINT fk_periodo_prov_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_periodo_prov_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedor(id)
) ENGINE=InnoDB;

-- 6. Plan de mejora. Uno solo ABIERTO o EN_CURSO por proveedor.
CREATE TABLE plan_mejora_proveedor (
    id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id             BIGINT NOT NULL,
    proveedor_id           BIGINT NOT NULL,
    periodo_proveedor_id   BIGINT NULL,            -- NULL si lo abrió una persona
    hallazgo               VARCHAR(1000) NOT NULL,   -- interno (puede llevar el mínimo)
    a_mejorar              VARCHAR(300) NULL,        -- indicadores más bajos y su valor: lo único del hallazgo que sale
    accion                 VARCHAR(1000) NULL,
    responsable_usuario_id BIGINT NULL,
    fecha_compromiso       DATE NULL,
    estado                 ENUM('ABIERTO','EN_CURSO','CUMPLIDO','INCUMPLIDO') NOT NULL DEFAULT 'ABIERTO',
    abierto_unico          TINYINT GENERATED ALWAYS AS (IF(estado IN ('ABIERTO','EN_CURSO'), 1, NULL)) STORED,
    aviso_proveedor_id     BIGINT NULL,
    comunicado_en          DATETIME NULL,
    observacion_cierre     VARCHAR(500) NULL,
    creado_en              DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    creado_por_usuario_id  BIGINT NULL,            -- NULL = el job
    cerrado_en             DATETIME NULL,
    cerrado_por_usuario_id BIGINT NULL,
    UNIQUE KEY uq_plan_mejora_abierto (empresa_id, proveedor_id, abierto_unico),
    CONSTRAINT fk_plan_mejora_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_plan_mejora_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedor(id),
    CONSTRAINT fk_plan_mejora_periodo FOREIGN KEY (periodo_proveedor_id) REFERENCES periodo_proveedor(id),
    CONSTRAINT fk_plan_mejora_responsable FOREIGN KEY (responsable_usuario_id) REFERENCES usuario(id),
    CONSTRAINT fk_plan_mejora_aviso FOREIGN KEY (aviso_proveedor_id) REFERENCES aviso_proveedor(id),
    CONSTRAINT fk_plan_mejora_creador FOREIGN KEY (creado_por_usuario_id) REFERENCES usuario(id),
    CONSTRAINT fk_plan_mejora_cerrador FOREIGN KEY (cerrado_por_usuario_id) REFERENCES usuario(id)
) ENGINE=InnoDB;

-- 7. Revisiones del calendario de evaluaciones (con la percepción si aplica).
CREATE TABLE revision_proveedor (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id   BIGINT NOT NULL,
    proveedor_id BIGINT NOT NULL,
    cuadrante    ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    percepcion   ENUM('NUCLEO','DESARROLLO','EXPLOTAR','MOLESTIA') NULL,
    nota         VARCHAR(1000) NOT NULL,
    usuario_id   BIGINT NOT NULL,
    creado_en    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_revision_proveedor (empresa_id, proveedor_id, creado_en),
    CONSTRAINT fk_revision_prov_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_revision_prov_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedor(id),
    CONSTRAINT fk_revision_prov_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id)
) ENGINE=InnoDB;

-- 8. Precios internos por línea de RFQ (nunca públicos).
ALTER TABLE rfq_linea ADD COLUMN precio_objetivo DECIMAL(18,4) NULL, ADD COLUMN precio_maximo DECIMAL(18,4) NULL,
    ADD CONSTRAINT chk_rfq_linea_precios CHECK ((precio_objetivo IS NULL OR precio_objetivo > 0)
        AND (precio_maximo IS NULL OR precio_maximo > 0)
        AND (precio_objetivo IS NULL OR precio_maximo IS NULL OR precio_objetivo <= precio_maximo));

-- 9. Autorización para invitar a un proveedor en observación (rfq_proveedor hereda la empresa de su RFQ).
ALTER TABLE rfq_proveedor ADD COLUMN justificacion_observacion VARCHAR(500) NULL,
    ADD COLUMN autorizado_por_usuario_id BIGINT NULL,
    ADD CONSTRAINT fk_rfq_prov_autorizo FOREIGN KEY (autorizado_por_usuario_id) REFERENCES usuario(id);

-- 10. Plantilla del checklist de negociación (cuadrante NULL = ítem general) y su siembra.
CREATE TABLE checklist_negociacion (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id BIGINT NOT NULL,
    cuadrante  ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    item       VARCHAR(200) NOT NULL,
    orden      INT NOT NULL,
    KEY ix_checklist_neg (empresa_id, cuadrante, orden),
    CONSTRAINT fk_checklist_neg_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id)
) ENGINE=InnoDB;
-- INSERT ... SELECT e.id, ... FROM empresa e CROSS JOIN (lista de abajo)

-- 11. Checklist copiado a cada RFQ al abrirla.
CREATE TABLE rfq_checklist (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id BIGINT NOT NULL,
    rfq_id     BIGINT NOT NULL,
    item       VARCHAR(200) NOT NULL,
    orden      INT NOT NULL,
    cumplido   TINYINT(1) NOT NULL DEFAULT 0,
    usuario_id BIGINT NULL,
    marcado_en DATETIME NULL,
    UNIQUE KEY uq_rfq_checklist (rfq_id, orden),
    CONSTRAINT fk_rfq_checklist_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_rfq_checklist_rfq FOREIGN KEY (rfq_id) REFERENCES rfq(id),
    CONSTRAINT fk_rfq_checklist_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id)
) ENGINE=InnoDB;

-- 12. Permisos (D25: también ADMIN_SISTEMA), igual que la V74.
INSERT INTO permiso (codigo, nombre, modulo) VALUES
    ('PESOS_PROVEEDOR_GESTIONAR', 'Cambiar los pesos para calificar proveedores, el puntaje mínimo y el checklist de negociación', 'PROVEEDORES'),
    ('PLAN_MEJORA_GESTIONAR', 'Gestionar planes de mejora, revisiones y la marca en observación de proveedores', 'PROVEEDORES'),
    ('PROVEEDOR_OBSERVACION_AUTORIZAR', 'Invitar a una RFQ a un proveedor en observación', 'PROVEEDORES');
-- rol_permiso: ADMIN_SISTEMA, ADMINISTRADOR y ADMIN_COMPRAS reciben los tres (WHERE r.empresa_id IS NULL AND NOT EXISTS ...).

-- 13. Eventos para las empresas existentes (sin fila cuenta como activo; se siembran como la V74).
-- PLAN_MEJORA_ABIERTO y PROVEEDOR_EN_OBSERVACION: INTERNA y EMAIL. PLAN_MEJORA_COMUNICADO: EMAIL.
```

Plantilla inicial del checklist (la misma lista en la V78 y en `ChecklistNegociacionService.ITEMS_INICIALES`):
- General: "Revisar el último precio pagado y el precio pactado vigente"; "Fijar el precio objetivo y el máximo antes
  de abrir".
- Estratégico: "Revisar el contrato vigente y su vencimiento"; "Proponer un acuerdo de largo plazo".
- Cuello de botella: "Confirmar por escrito el plazo de entrega"; "Tener identificado un proveedor alterno".
- Apalancado: "Invitar al menos tres proveedores"; "Pedir descuento por volumen".
- Rutinario: "Agrupar con otras compras"; "Considerar la reorden automática".

Al terminar: `./mvnw clean` antes de probar (trampa de migraciones en paralelo).

## Backend

### B0. Comunes
- `Cuadrante`: agregar `int criticidad()` (ESTRATEGICO 4, CUELLO_BOTELLA 3, APALANCADO 2, RUTINARIO 1) y
  `static Optional<Cuadrante> masCritico(Collection<Cuadrante>)`. Solo se suma; no cambia lo existente.
- Enums nuevos en `proveedor/enums`: `PercepcionProveedor`, `EstadoPlanMejora`.
- `Permisos`: las tres constantes nuevas. `EventoNotificacion`: `PLAN_MEJORA_ABIERTO`, `PROVEEDOR_EN_OBSERVACION`,
  `PLAN_MEJORA_COMUNICADO` (asunto "Plan de mejora acordado"). `AccionAuditoria`/`EntidadAuditada`: las acciones de
  abajo (columna VARCHAR, sin migración).
- `EmpresaAltaService.sembrarAdministrador` (lo usan el alta y "Agregar sede" de `EmpresaPlataformaService`): llamar
  `pesosCalificacionService.sembrarIniciales()` y `checklistNegociacionService.sembrarPorDefecto()` junto a
  `pesosService.cambiar(PESOS_INICIALES)`. Así una sede nueva (D54) nace con sus propios pesos y checklist.

### B1. Parte B: pesos, puntaje ponderado y mínimo (`proveedor/calificacion/`)
1. Entidad `PesosCalificacion` (`@TenantId`; no mapear `activo_unico`). Record `PesosIndicadores` (6 BigDecimal).
2. `PesosCalificacionService`:
   - `vigentes()`: las 4 activas + el mínimo de la empresa.
   - `vigenteDe(Cuadrante)`: `Optional` (vacío solo si alguien borró la siembra).
   - `cambiar(Cuadrante, PesosIndicadores)`: cada valor 0–100 con hasta 2 decimales, suma exactamente 100
     (`compareTo`) o `NegocioException("PESOS_NO_SUMAN_100")`; bloquea la activa (`@Lock(PESSIMISTIC_WRITE)`), la
     cierra (`activo=false`, `vigente_hasta=now`) y crea la nueva con `usuario_id`. Auditoría
     `PESOS_CALIFICACION_CAMBIAR`.
   - `historial(Cuadrante, Pageable)`. `sembrarIniciales()` (la tabla de D60, constante en el servicio).
   - `cambiarMinimo(BigDecimal)`: 0–100, auditado `PUNTAJE_MINIMO_CAMBIAR` con valor anterior y nuevo.
3. `IndicadoresEvaluacion.scorePonderado(PesosIndicadores pesos)`: suma `peso × valor` solo de los indicadores con
   dato y divide por la suma de **esos** pesos (2 decimales, HALF_UP). Ningún dato ⇒ `null`; suma de pesos con dato
   = 0 ⇒ `null` (el que llama usa `score()`). `score()` no cambia.
   - Ejemplo de prueba (estratégico, precio sin datos): 80/100/60/–/100/100 ⇒ (25·80 + 15·100 + 25·60 + 15·100 +
     10·100) / 90 = 7500 / 90 = **83,33** (el promedio simple daría 88,00).
4. `EvaluacionProveedorService.registrar(proveedorId, ordenId, productoIds, indicadores)` (nuevo parámetro;
   `RecepcionService:275` pasa los productos de las líneas de la orden):
   - `cuadrante = Cuadrante.masCritico(clasificacionService.cuadrantesDe(productoIds).values())`.
   - Con cuadrante y pesos vigentes y `scorePonderado != null`: guarda puntaje ponderado, `cuadrante`,
     `pesos_calificacion_id`. Si no: `score()`, `cuadrante` (puede ser null) y `pesos_calificacion_id = null`.
   - Siempre `version_calculo = 2`. El `score_actual` del proveedor se sigue recalculando igual.
   - `EvaluacionResponse` suma `cuadrante` y `ponderada` (interno; revisar que el portal no exponga el cuadrante: si
     `mias()` usa el mismo DTO, el portal recibe un DTO sin esos campos).
5. Controlador `CalificacionProveedorController` en `/api/proveedores/calificacion` con `@RequiereModulo(PROVEEDORES)`:
   - `GET /pesos` (`PROVEEDOR_VER`), `PUT /pesos/{cuadrante}` (`PESOS_PROVEEDOR_GESTIONAR`),
     `GET /pesos/historial?cuadrante=` (`PROVEEDOR_VER`), `PUT /minimo` (`PESOS_PROVEEDOR_GESTIONAR`).

### B2. Parte C: periodos, plan de mejora y "en observación"
1. `PeriodoProveedorService.procesar(YearMonth mes)` (una transacción por empresa):
   - Proveedores no eliminados con evaluaciones `version_calculo = 2` y `score` no nulo creadas en el mes, que aún no
     tengan fila de ese mes (idempotente; la `UNIQUE` lo respalda).
   - `puntaje` = promedio de sus `score` (BigDecimal en Java, 2 decimales, HALF_UP; no `AVG` de la base en double).
     `minimo` = `empresa.puntaje_minimo_proveedor`; `bajo_minimo = puntaje < minimo` (estricto).
   - Bajo el mínimo y sin plan ABIERTO/EN_CURSO ⇒ abre plan con hallazgo armado en Java: "Puntaje de {mes}: {p}
     (mínimo {m}). Indicadores más bajos: {los dos promedios más bajos del mes con datos}". Notifica
     `PLAN_MEJORA_ABIERTO` a ADMIN_SISTEMA, ADMINISTRADOR y ADMIN_COMPRAS (`notificarRoles`, como la 058). Auditoría
     `PLAN_MEJORA_ABRIR` (usuario nulo = sistema).
   - Racha (D62 = a): el periodo anterior es la última fila del proveedor con `periodo < mes`. Si los dos están bajo
     el mínimo y el proveedor no está en observación ⇒ `en_observacion_desde = now`, motivo "Dos periodos seguidos
     bajo el mínimo: {mes1} {p1}, {mes2} {p2}", notifica `PROVEEDOR_EN_OBSERVACION`, auditoría
     `PROVEEDOR_OBSERVACION_MARCAR`.
   - Salida automática: proveedor en observación, periodo sobre el mínimo, sin plan ABIERTO/EN_CURSO y con un plan
     CUMPLIDO cerrado en ese mes o antes ⇒ quita la marca, auditoría `PROVEEDOR_OBSERVACION_QUITAR` ("automática").
2. `PeriodoProveedorJob`: `@Scheduled(cron = "${app.proveedores.periodo-cron:0 15 3 * * *}")` (diario; procesa el
   mes anterior; si ya está, no hace nada). Recorre empresas como `ClasificacionJob`; el error de una no frena las
   demás.
3. `PlanMejoraService` (todas las búsquedas por `(id, proveedorId)`; ajeno o de otra empresa ⇒ 404):
   - `abrirManual(proveedorId, hallazgo)`: si ya hay uno abierto ⇒ `PLAN_MEJORA_ABIERTO_EXISTE`.
   - `actualizar(planId, accion, responsableUsuarioId, fechaCompromiso)`: solo ABIERTO/EN_CURSO; el responsable es un
     usuario de la empresa (`findById` filtrado; ajeno ⇒ 404); fecha ≥ hoy.
   - `comunicar(planId)`: exige acción y fecha. El mensaje lo arma Java con "Qué mejorar: {a_mejorar}", la acción
     y la fecha. **No** copia el `hallazgo` completo (ese texto interno lleva el mínimo) ni el cuadrante ni los
     pesos. El job llena `a_mejorar` al abrir el plan; en el plan abierto a mano, `a_mejorar` es el hallazgo que
     escribió la persona (`abrirManual` lo copia, recortado a 300). Llama
     `avisoProveedorService.avisar(p, PLAN_MEJORA_COMUNICADO, null, null, mensaje)`, guarda `aviso_proveedor_id` y
     `comunicado_en`, pasa a EN_CURSO. Auditoría `PLAN_MEJORA_COMUNICAR`.
   - `cerrar(planId, CUMPLIDO|INCUMPLIDO, observacion)`: observación obligatoria; guarda quién y cuándo. Auditoría.
   - `quitarObservacion(proveedorId, motivo)`: motivo obligatorio (≥ 10 caracteres); auditoría.
   - Listas: por proveedor y bandeja de la empresa (`?estado=`), paginadas.
4. Endpoints (`@RequiereModulo(PROVEEDORES)`):
   - `GET /api/proveedores/{id}/periodos`, `GET /api/proveedores/{id}/planes-mejora` (`PROVEEDOR_VER`).
   - `POST /api/proveedores/{id}/planes-mejora`, `PUT .../{planId}`, `POST .../{planId}/comunicar`,
     `POST .../{planId}/cerrar`, `POST /api/proveedores/{id}/observacion/quitar` (`PLAN_MEJORA_GESTIONAR`).
   - `GET /api/proveedores/calificacion/planes?estado=` (`PROVEEDOR_VER`).
   - `POST /api/proveedores/calificacion/periodos/procesar` (`PLAN_MEJORA_GESTIONAR`): procesa **solo el mes
     anterior** de la empresa de la sesión (para la demo y si el job no corrió). Nunca el mes en curso.
5. `ProveedorResponse` (interno) suma `enObservacionDesde`, `enObservacionMotivo`, `percepcion`. Verificar que ningún
   DTO del portal ni del enlace público (`CotizacionPublicaResponse`) los lleve.

### B3. Invitación sin observados y 054 T6
1. `Proveedor.estaEnObservacion()` (`en_observacion_desde != null`). **No** cambia `puedeOperar()` ni el estado.
2. `RfqService.sugeridos`: excluye a los observados.
3. `aplicarDatos`: si los invitados salen de la solicitud (modo ESPECIFICA sin `proveedorIds` en el request), se
   dejan fuera los observados sin error. `alertas()` agrega: "{razón social} está en observación: invítalo a mano con
   justificación" (elegidos por el solicitante no invitados) y "Los proveedores habilitados de {categoría} están en
   observación" (si la categoría solo tiene observados).
4. `RfqDatosRequest` suma `justificacionObservacion` (`@Size(max = 500)`). `validarInvitados(rfq, ids,
   justificacion)`, por cada observado:
   - Ya invitado en esta RFQ con autorización ⇒ se conserva sin pedir nada.
   - Si no: sin `PROVEEDOR_OBSERVACION_AUTORIZAR` (`SesionActual.usuario().tienePermiso`) ⇒
     `AccesoDenegadoException`; justificación vacía o < 10 caracteres ⇒ `NegocioException("JUSTIFICACION_REQUERIDA")`.
   - Con todo: `RfqProveedor` guarda `justificacion_observacion` y `autorizado_por_usuario_id`; auditoría
     `RFQ_INVITAR_OBSERVADO` (RFQ, proveedor y justificación).
5. `abrir()`: invitado en observación sin `autorizado_por_usuario_id` (lo marcaron después de invitarlo) ⇒
   `NegocioException("INVITADO_EN_OBSERVACION")` con su nombre.
6. `RfqResponse` (interno) por invitado: `enObservacion` y `justificacionObservacion`. `RfqPortalResponse` no cambia.
7. **054 T6** en `SolicitudService`:
   - `proveedoresElegibles(Set<Long> productoIds)` (`GET /api/solicitudes/proveedores?productoIds=1,2`, opcional):
     `ProveedorElegidoResponse` suma `enObservacion` y `razonNoInvitable` (`null`, `SIN_CATEGORIA` o
     `EN_OBSERVACION`). Productos de otra empresa no se encuentran y no aportan categorías (sin fuga). Cargar las
     categorías sin N+1 (consulta con `JOIN FETCH`).
   - `aplicarProveedores` (después de armar las líneas): proveedor ESPECIFICA sin ninguna categoría de los productos ⇒
     `NegocioException("PROVEEDOR_SIN_CATEGORIA")` con el mismo texto de la RFQ; en observación se acepta (la
     autorización es en la RFQ). Las solicitudes viejas no se revalidan.

### B4. Calendario de evaluaciones y percepción
1. `CalendarioEvaluacionService.calendario()`: por proveedor no eliminado, cuadrante = el más crítico de sus
   evaluaciones `version_calculo = 2` de los últimos 365 días (sin ellas no aparece). Frecuencia: ESTRATEGICO y
   CUELLO_BOTELLA 1 mes, APALANCADO 3, RUTINARIO 6 (constante del servicio). `proxima = ultimaRevision + frecuencia`
   (sin revisión ⇒ hoy); `pendiente = proxima <= hoy`. Orden: pendientes primero, luego por `proxima`.
2. `registrarRevision(proveedorId, nota, percepcion)`: nota obligatoria (≤ 1000); percepción solo si el cuadrante
   actual es crítico, si no `NegocioException("PERCEPCION_NO_APLICA")`; guarda la revisión con el cuadrante y, si
   trae percepción, actualiza `proveedor.percepcion`. Auditoría `PROVEEDOR_REVISION`.
3. Endpoints: `GET /api/proveedores/calificacion/calendario` y `GET /api/proveedores/{id}/revisiones`
   (`PROVEEDOR_VER`); `POST /api/proveedores/{id}/revisiones` (`PLAN_MEJORA_GESTIONAR`).

### B5. Parte D: precios internos y checklist (`compra/rfq/`)
1. `RfqLinea` suma `precioObjetivo` y `precioMaximo`. **No se agregan a `RfqLineaResponse`**: ese DTO lo comparten
   `RfqResponse`, `RfqPortalResponse` (portal) y `CotizacionPublicaResponse` (enlace público). Los precios internos
   solo salen en `NegociacionResponse`.
2. `NegociacionService` y `NegociacionRfqController` en `/api/rfqs/{id}/negociacion` (`@RequiereModulo(RFQ_COTIZACIONES)`):
   - `GET` (`RFQ_VER`): por línea `rfqLineaId`, producto, cantidad, `precioObjetivo`, `precioMaximo` y
     `ofertasSobreMaximo` [{proveedor, `precioNormalizado`, `diferenciaPct`}] más el checklist. Las ofertas sobre el
     máximo solo se calculan con la RFQ CERRADA o ADJUDICADA (sobre cerrado), con cotizaciones que no estén en
     BORRADOR, comparando `cotizacion_linea.precio_unitario_normalizado` (misma base: unidad del producto, con
     descuento, sin impuesto) contra `precio_maximo`; `diferenciaPct = (normalizado − máximo) / máximo × 100`, 2
     decimales HALF_UP, en Java.
   - `PUT /precios` (`RFQ_GESTIONAR`): lista de {`rfqLineaId`, `precioObjetivo`, `precioMaximo`} (`null` borra).
     Bloquea la RFQ (como `abrir`); solo BORRADOR o ABIERTA, si no `NegocioException("RFQ_PRECIOS_CERRADOS")`; línea
     que no es de esa RFQ ⇒ 404; > 0, escala ≤ 4; objetivo ≤ máximo o `PRECIO_OBJETIVO_SOBRE_MAXIMO`. Auditoría
     `RFQ_PRECIOS_INTERNOS`.
   - `PUT /checklist/{itemId}` (`RFQ_GESTIONAR`) con `{cumplido}`: el ítem debe ser de esa RFQ (si no, 404); no en
     CANCELADA; marca usuario y fecha (al desmarcar los limpia).
3. `RfqService.abrir()` llama `negociacionService.crearChecklist(rfq)` en la misma transacción: cuadrante =
   `masCritico(cuadrantesDe(productos de las líneas))` (puede faltar ⇒ solo generales); copia los ítems generales y
   luego los del cuadrante, con `orden` 1..n. Solo para elegir ítems: la RFQ no guarda cuadrante y el análisis no
   cambia. RFQ abiertas antes de la V78 quedan sin checklist.
4. Plantilla: `GET /api/rfqs/checklist-plantilla` (`RFQ_VER`) y `PUT` (`PESOS_PROVEEDOR_GESTIONAR`) que reemplaza toda
   la lista (≤ 50 ítems, texto 3–200, cuadrante opcional); borra e inserta en una transacción; auditoría.
   `sembrarPorDefecto()` con `ITEMS_INICIALES`.

### Reglas que aplican en todo
- Dinero y puntajes: `BigDecimal` en Java, nunca la IA ni la UI. El stock no se toca.
- `empresa_id` del JWT vía `@TenantId`; nada de `empresa_id` en requests. Todo endpoint nuevo con
  `@RequierePermiso` y `@RequiereModulo`. Javadoc en todo método y record (doclint).
- Ningún dato de esta spec (cuadrante, pesos, mínimo, periodos, observación, percepción, precios internos, checklist)
  sale por `/api/publico/**` ni por el portal.

## Frontend
- Regenerar tipos (`npm run api:tipos`).
- Configuración: la pantalla actual de pesos se titula **"Pesos para comparar cotizaciones"** (solo el título). Nueva
  **"Pesos para calificar proveedores"** (`features/configuracion/pesos-calificacion.*`): cuatro columnas editables,
  la suma la muestra el servidor al guardar (la UI no calcula; muestra el error `PESOS_NO_SUMAN_100`), historial,
  puntaje mínimo y plantilla del checklist.
- Proveedores: en la ficha, chip "En observación" (con motivo y botón "Quitar" con motivo), pestaña "Calificación"
  con periodos, planes (editar, comunicar con vista del texto, cerrar), revisiones y percepción. Pantallas nuevas
  "Calendario de evaluaciones" y "Planes de mejora" (bandeja).
- RFQ (`rfq-nueva.html` y detalle): el aviso de no disponibles suma "en observación"; al marcar un observado pide la
  justificación si el usuario tiene `PROVEEDOR_OBSERVACION_AUTORIZAR`, si no lo deja deshabilitado con la razón.
  Tarjeta "Negociación" con precios objetivo y máximo (editables en BORRADOR y ABIERTA) y el checklist. En el análisis,
  marca "Sobre el máximo" con la `diferenciaPct` que manda el servidor.
- Solicitud: al elegir proveedores específicos, pide la lista con los `productoIds` de las líneas y muestra la razón;
  los SIN_CATEGORIA quedan deshabilitados; los EN_OBSERVACION con aviso.
- Menú y botones con `conPermiso`. Glosario: agregar los términos de la spec en `agents/glosario.md`.

## Pruebas
**JUnit (unitarias):**
- `IndicadoresEvaluacionTest`: `scorePonderado` con todo, con un indicador sin datos (83,33 del ejemplo), sin datos
  (`null`), pesos con dato en 0 (`null`); `score()` igual que antes.
- `Cuadrante.masCritico`: vacío, uno, empate de criticidad, los cuatro.
- `PesosCalificacionServiceTest`: suma 99,99 y 100,01 rechazadas; valor negativo o > 100; cambiar cierra la activa y
  crea otra; mínimo fuera de 0–100.
- `EvaluacionProveedorServiceTest`: orden con productos estratégico y rutinario usa pesos estratégicos y guarda
  cuadrante y versión; orden sin clasificar usa `score()` con `pesos_calificacion_id` nulo; `version_calculo = 2`.
- `PeriodoProveedorServiceTest`: puntaje del mes con varias evaluaciones; igual al mínimo no es "bajo"; bajo abre
  plan y notifica; con plan abierto no abre otro; dos meses evaluados bajo el mínimo (con un mes sin evaluaciones en
  medio) marcan; el mismo mes procesado dos veces no duplica; evaluaciones `version_calculo = 1` no cuentan; plan
  cumplido + mes sobre el mínimo quita la marca; proveedor eliminado se salta.
- `PlanMejoraServiceTest`: comunicar sin acción o fecha falla; el mensaje no contiene cuadrante ni mínimo; cerrar sin
  observación falla; responsable de otra empresa ⇒ 404.
- `RfqServiceTest`: automática sin observados; elegido por el solicitante en observación queda fuera con alerta;
  invitar observado sin permiso ⇒ 403, sin justificación ⇒ error, con todo ⇒ auditado y guardado; volver a guardar
  no pide de nuevo; `abrir` con observado sin autorizar ⇒ `INVITADO_EN_OBSERVACION`; `abrir` copia el checklist
  (generales + cuadrante más crítico; sin clasificar, solo generales).
- `SolicitudServiceTest` (054 T6): razón SIN_CATEGORIA y EN_OBSERVACION; guardar con uno sin categoría ⇒
  `PROVEEDOR_SIN_CATEGORIA`; en observación se acepta.
- `NegociacionServiceTest`: precios en CERRADA ⇒ `RFQ_PRECIOS_CERRADOS`; objetivo > máximo rechazado; línea de otra
  RFQ ⇒ 404; ofertas sobre el máximo solo con la RFQ cerrada y con la diferencia correcta.
- `CalendarioEvaluacionServiceTest`: frecuencias por cuadrante; sin revisión = pendiente hoy; percepción en
  rutinario ⇒ `PERCEPCION_NO_APLICA`.
- **Sobre cerrado (prueba explícita):** con precios internos fijados, la respuesta de `GET /api/publico/cotizar/{token}`
  y de `PortalRfqController.obtener` serializada a JSON no contiene `precioObjetivo`, `precioMaximo` ni los valores.

**`AislamientoEmpresasTest` (MySQL real), A pide lo de B ⇒ 404 o no lo ve:**
- Pesos y mínimo: B cambia los suyos; A sigue viendo los propios.
- Periodos, planes (GET, PUT, comunicar, cerrar), revisiones y `observacion/quitar` sobre un proveedor de B ⇒ 404.
- `GET/PUT /api/rfqs/{idDeB}/negociacion`, precios y `checklist/{itemDeB}` ⇒ 404; la plantilla de B no aparece en A.
- `GET /api/solicitudes/proveedores?productoIds={productosDeB}` no devuelve razones basadas en categorías de B.
- Invitar a una RFQ de A el proveedor observado de B ⇒ 404.
- Job: procesar el periodo de A no crea filas en B.
- Si la infraestructura de la prueba ya arma un grupo (035), repetir uno de los casos con dos empresas del mismo
  grupo (D54).

**Vitest:** pesos de calificación (error de suma del servidor), ficha con chip y pestaña, calendario, RFQ con
observado (con y sin permiso), tarjeta de negociación (editable según estado), solicitud con razones.

**Demo:** un proveedor con dos meses de evaluaciones bajo 70 (procesar el mes anterior desde la pantalla), plan
comunicado en el registro de avisos, RFQ que no lo invita sola y que lo invita con justificación.

Cierre: `./mvnw clean verify` (con doclint) y `npm test`; revisión en Docker con el Dueño y el jefe de compras.
