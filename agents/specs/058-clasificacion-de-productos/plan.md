# Plan 058

Revisado por el arquitecto el 2026-12-04 contra `develop` (8a9d0d8, con la 057 y la V70 mezcladas) y la rama
`feature/presentaciones-compra` (045, V73). Rama de construcción: `feature/clasificacion-productos`, desde `develop`.
Se construye en **dos entregas** (ver "Entregas"); la 059 solo necesita la entrega A.

**Migración: V74 (reservada, D50 tomada).** No V71: la base de Docker de DiegoA-01 ya aplicó la V73 de la 045 y Flyway no
tiene `outOfOrder`, así que una V71 que llegue después falla la validación ("Detected resolved migration not applied
to database"). La 045 (V73) se mezcla antes que esta spec; si no, quien aplique la V74 sin la V73 queda con el mismo
problema al revés.

## Entregas
| Entrega | Qué trae | Migración |
|---|---|---|
| **058-A Clasificación y riesgo** | V74 completa; motor, servicio, tarea mensual y "Recalcular ahora"; matriz Kraljic, lista, detalle con historia, corrección manual, umbrales, etiquetas, fuente única con aviso, proveedores en riesgo, exportar; casilla "sin sustituto" en el producto | V74 |
| **058-B Uso de la clasificación** | Ruta de compra sugerida (y el arreglo de `puedeEmitirse`), reabastecimiento con ABC-XYZ (D48), cronograma de compras, demo de 12 meses | — |

Cada entrega es un PR. La A se puede revisar en Docker sola (la matriz ya se ve con datos de la demo actual, aunque
salgan muchos rutinarios provisionales).

## Lo que hay hoy (develop 8a9d0d8)
- **Gasto:** `orden_compra_linea (producto_id, cantidad, subtotal)` (V1). Estados reales de la orden: `EMITIDA`,
  `ACEPTADA_PROVEEDOR`, `RECHAZADA_PROVEEDOR`, `EN_PREPARACION`, `DESPACHADA`, `RECIBIDA_PARCIAL`, `RECIBIDA_TOTAL`,
  `CERRADA`, `CANCELADA`, `REEMPLAZADA`. **No existen "anulada" ni "rechazada"**: la regla correcta es la de la 057,
  `IndicadoresComprasService.ORDEN_NO_VALIDA = ('CANCELADA','REEMPLAZADA','RECHAZADA_PROVEEDOR')`. Sin excluir
  `REEMPLAZADA` el gasto de una orden con nuevas versiones se cuenta dos veces. La fecha de la orden es la de su
  versión 1 (`EMITIDA` de la misma clase). La V73 (045) agrega la foto de la presentación a la línea pero la cantidad
  sigue en unidades del producto y el subtotal no cambia: no afecta esta spec.
- **Proveedores por categoría:** `proveedor_categoria (proveedor_id, categoria_producto_id)` **no tiene `empresa_id`**
  (hereda la del proveedor): el SQL nativo debe unir `proveedor p` y filtrar `p.empresa_id = ?`. "Activo" =
  `Proveedor.puedeOperar()` = `estado = 'HABILITADO' AND eliminado_en IS NULL` (V68).
- **Producto:** `categoria_producto_id` NOT NULL; `plazo_entrega_dias` y `dias_seguridad` propios o los de la empresa
  (`empresa.plazo_entrega_dias_defecto`, `dias_seguridad_defecto`, V26), ambos en días hábiles; `costo_promedio`
  (V36); `es_agrupador`, `agrupador_id` (V50): el agrupador no tiene stock, no se vende ni se compra, y sus
  variantes heredan su categoría (`VarianteService`); `es_servicio` (V53); `activo`; `eliminado_en` (V68).
- **Salidas:** `movimiento_inventario (empresa_id, producto_id, tipo, cantidad, costo_unitario, creado_en)`;
  `costo_unitario` existe desde la V36 (lo anterior queda en NULL). `RotacionService` ya define "salidas" =
  `SALIDA_VENTA + SALIDA_CONSUMO − ANULACION_VENTA − ANULACION_DESPACHO − DEVOLUCION_CLIENTE` (sin traslados).
- **Evaluación:** `evaluacion_proveedor (empresa_id, proveedor_id, orden_compra_id, puntualidad,
  cumplimiento_cantidad, incidencias, ..., creado_en)`, cada indicador de 0 a 100 o NULL.
- **Reabastecimiento:** `ReabastecimientoService.planBase` arma `Parametros(plazo, plazoPropio, seguridad,
  cobertura)` por producto y llama al estático `calcular(...)`. `ClaseRotacion` **no entra en ese cálculo** (solo se
  muestra en Rotación), así que no hay dos reglas que reconciliar: ABC-XYZ solo cambia los días de seguridad.
- **Ruta por contrato:** ya existe `ContratoService.ofertas(solicitudId)` (`GET /api/contratos/ofertas`, permiso
  `CONTRATO_OFERTAS`), que valora la solicitud aprobada contra cada contrato vigente, respeta la 033
  (`proveedorPermitido`) y devuelve `puedeEmitirse`. **Fallo encontrado:** `CalculoContrato.puedeEmitirse()` no mira
  `contrato.getProveedor().puedeOperar()`, pero `OrdenDirectaService.emitir` sí (`PROVEEDOR_NO_HABILITADO`): hoy la
  pantalla puede ofrecer un contrato con proveedor suspendido o eliminado que después falla al emitir.
- **Precedentes:** `MotorComparacion` (motor puro), `PesosService` y `MetaComprasService` (vigencias),
  `ReabastecimientoJob` / `IndicadoresEnRojoJob` (empresa por empresa con `EmpresaContexto.como`),
  `IndicadoresComprasService` (JDBC de solo lectura con `empresa_id` a mano), `ExportacionController` (Excel y PDF).

## Reglas que aplican
1. **Java calcula todo** (participaciones, puntajes, clases, coeficiente, días de seguridad, valores del cronograma).
   La IA no participa en esta spec. La UI no calcula: muestra lo que llega.
2. **`empresa_id` en todo:** la tabla nueva lo lleva y su entidad usa `@TenantId`; todo SQL nativo/JDBC lleva
   `x.empresa_id = ?` con `EmpresaContexto.requerida()` en **cada** tabla de negocio que toque (incluidas las de los
   `JOIN` y subconsultas). `proveedor_categoria` se filtra por la empresa del proveedor.
3. **El stock no cambia:** esta spec solo lee `movimiento_inventario`; el reabastecimiento sigue sugiriendo.
4. **Permisos:** todo endpoint con `@RequierePermiso` y el controlador con `@RequiereModulo(Modulos.COMPRAS)`.
   Permisos nuevos sembrados también a ADMIN_SISTEMA (D25).
5. **Auditoría** de recálculo manual, corrección, quitar corrección y cambio de umbrales.
6. **Javadoc** en todo método; doclint en verde.
7. No se edita ninguna `V*`; no se agregan dependencias.

## Base de datos (V74, entrega A)
Archivo: `backend/src/main/resources/db/migration/V74__clasificacion_productos.sql`.
```sql
-- Spec 058: clasificación de productos (Kraljic y ABC-XYZ). Una fila por unidad clasificada y recálculo; la vigente
-- tiene vigente = 1 y la columna generada impide dos vigentes del mismo producto (como los únicos de la V68).
CREATE TABLE clasificacion_producto (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id           BIGINT        NOT NULL,
    producto_id          BIGINT        NOT NULL,
    tipo_unidad          ENUM('SIMPLE','AGRUPADOR','VARIANTE') NOT NULL,
    -- Kraljic (SIMPLE y AGRUPADOR; NULL en VARIANTE)
    cuadrante_calculado  ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    cuadrante_manual     ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    justificacion_manual VARCHAR(500)  NULL,
    manual_usuario_id    BIGINT        NULL,
    manual_en            DATETIME      NULL,
    provisional          TINYINT(1)    NOT NULL DEFAULT 0,
    gasto_12m            DECIMAL(18,2) NULL,
    participacion_gasto  DECIMAL(7,4)  NULL,     -- porcentaje 0..100
    compras_12m          INT           NULL,     -- órdenes distintas (consecutivos)
    proveedores_activos  INT           NULL,
    plazo_dias           INT           NULL,     -- días hábiles usados
    cumplimiento         DECIMAL(5,2)  NULL,     -- 0..100, NULL sin evaluaciones
    puntaje_riesgo       DECIMAL(5,2)  NULL,     -- 0..100
    -- ABC-XYZ (SIMPLE y VARIANTE; NULL en AGRUPADOR)
    clase_abc            CHAR(1)       NULL,
    clase_xyz            CHAR(1)       NULL,     -- NULL sin salidas
    valor_salidas_12m    DECIMAL(18,2) NULL,
    coef_variacion       DECIMAL(9,4)  NULL,
    -- versión
    usuario_id           BIGINT        NULL,     -- quien pidió el recálculo o la corrección; NULL = tarea programada
    calculado_en         DATETIME      NOT NULL,
    vigente              TINYINT(1)    NOT NULL DEFAULT 1,
    vigente_producto     BIGINT GENERATED ALWAYS AS (IF(vigente = 1, producto_id, NULL)) STORED,
    UNIQUE KEY uq_clasif_vigente (empresa_id, vigente_producto),
    KEY ix_clasif_historia (empresa_id, producto_id, calculado_en),
    CONSTRAINT fk_clasif_empresa  FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_clasif_producto FOREIGN KEY (producto_id) REFERENCES producto(id),
    CONSTRAINT fk_clasif_usuario  FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT fk_clasif_manual_usuario FOREIGN KEY (manual_usuario_id) REFERENCES usuario(id),
    CONSTRAINT chk_clasif_abc CHECK (clase_abc IS NULL OR clase_abc IN ('A','B','C')),
    CONSTRAINT chk_clasif_xyz CHECK (clase_xyz IS NULL OR clase_xyz IN ('X','Y','Z')),
    CONSTRAINT chk_clasif_riesgo CHECK (puntaje_riesgo IS NULL OR puntaje_riesgo BETWEEN 0 AND 100),
    CONSTRAINT chk_clasif_manual CHECK (cuadrante_manual IS NULL OR justificacion_manual IS NOT NULL)
) ENGINE=InnoDB;

-- Umbrales por empresa (D40). Los mínimos de proveedores en cuatro columnas (no un texto 'E2,A3,C2,R1').
ALTER TABLE empresa
    ADD COLUMN kraljic_umbral_impacto  DECIMAL(5,2) NOT NULL DEFAULT 80.00,
    ADD COLUMN kraljic_umbral_riesgo   DECIMAL(5,2) NOT NULL DEFAULT 50.00,
    ADD COLUMN xyz_umbral_x            DECIMAL(4,2) NOT NULL DEFAULT 0.50,
    ADD COLUMN xyz_umbral_z            DECIMAL(4,2) NOT NULL DEFAULT 1.00,
    ADD COLUMN min_prov_estrategico    TINYINT      NOT NULL DEFAULT 2,
    ADD COLUMN min_prov_apalancado     TINYINT      NOT NULL DEFAULT 3,
    ADD COLUMN min_prov_cuello_botella TINYINT      NOT NULL DEFAULT 2,
    ADD COLUMN min_prov_rutinario      TINYINT      NOT NULL DEFAULT 1,
    ADD CONSTRAINT chk_empresa_kraljic_impacto CHECK (kraljic_umbral_impacto BETWEEN 50 AND 95),
    ADD CONSTRAINT chk_empresa_kraljic_riesgo  CHECK (kraljic_umbral_riesgo BETWEEN 1 AND 99),
    ADD CONSTRAINT chk_empresa_xyz CHECK (xyz_umbral_x > 0 AND xyz_umbral_x < xyz_umbral_z AND xyz_umbral_z <= 5),
    ADD CONSTRAINT chk_empresa_min_prov CHECK (min_prov_estrategico BETWEEN 1 AND 10
        AND min_prov_apalancado BETWEEN 1 AND 10 AND min_prov_cuello_botella BETWEEN 1 AND 10
        AND min_prov_rutinario BETWEEN 1 AND 10);

ALTER TABLE producto ADD COLUMN sin_sustituto TINYINT(1) NOT NULL DEFAULT 0;

-- Permisos (D25: también al Dueño). Igual que la V70.
INSERT INTO permiso (codigo, nombre, modulo) VALUES
    ('KRALJIC_VER', 'Ver la clasificación de productos y los proveedores en riesgo', 'COMPRAS'),
    ('KRALJIC_GESTIONAR', 'Recalcular y corregir la clasificación y cambiar sus umbrales', 'COMPRAS');
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r JOIN permiso p ON (r.codigo, p.codigo) IN (
    ('ADMIN_SISTEMA', 'KRALJIC_VER'), ('ADMIN_SISTEMA', 'KRALJIC_GESTIONAR'),
    ('ADMINISTRADOR', 'KRALJIC_VER'), ('ADMINISTRADOR', 'KRALJIC_GESTIONAR'),
    ('ADMIN_COMPRAS', 'KRALJIC_VER'), ('ADMIN_COMPRAS', 'KRALJIC_GESTIONAR'),
    ('COMPRADOR', 'KRALJIC_VER'), ('APROBADOR', 'KRALJIC_VER'), ('AUDITOR', 'KRALJIC_VER')
)
WHERE r.empresa_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM rol_permiso x WHERE x.rol_id = r.id AND x.permiso_id = p.id);

-- Evento de aviso para las empresas que ya existen (sin fila cuenta como activo).
INSERT INTO config_notificacion (empresa_id, evento, canal, activo)
SELECT e.id, v.evento, v.canal, 1 FROM empresa e
JOIN (SELECT 'FUENTE_UNICA' AS evento, 'INTERNA' AS canal UNION ALL SELECT 'FUENTE_UNICA', 'EMAIL') v;
```
- APROBADOR recibe `KRALJIC_VER` porque la etiqueta se ve en la aprobación (comportamiento 5). ADMINISTRADOR como en
  la V70. Los roles propios de cada empresa (V44) no se tocan: su admin les da el permiso.
- Una sola tabla para Kraljic y ABC-XYZ (mismo recálculo, misma historia), en vez de `clasificacion_kraljic` de la guía.
- Volumen: una fila por unidad y mes (10 000 productos ≈ 120 000 filas al año por empresa); aceptable con los índices.

## Definiciones exactas (las usa el motor; las pruebas las verifican con números a mano)
**Ventana:** los 364 días que terminan hoy (52 semanas exactas), `desde = hoy − 363`, hasta mañana 00:00.

**Unidades (D39 recomendada):**
- `SIMPLE`: producto sin variantes (`es_agrupador = 0` y `agrupador_id IS NULL`). Tiene Kraljic y ABC-XYZ.
- `AGRUPADOR`: `es_agrupador = 1`. Solo Kraljic; su gasto, compras y plazo salen de sus variantes.
- `VARIANTE`: `agrupador_id IS NOT NULL`. Solo ABC-XYZ; su cuadrante es el de su agrupador.
- Entran solo productos con `activo = 1`, `eliminado_en IS NULL` y `es_servicio = 0`. Un agrupador sin variantes
  activas no se clasifica.
- **Cuadrante efectivo** de cualquier producto = `COALESCE(cuadrante_manual, cuadrante_calculado)` de la fila
  vigente de su unidad Kraljic (él mismo si es SIMPLE o AGRUPADOR; su agrupador si es VARIANTE). Un solo método:
  `ClasificacionService.cuadrantesDe(Collection<Long> productoIds)`.

**Impacto (Kraljic):**
- `gasto_12m` = Σ `orden_compra_linea.subtotal` de órdenes con `estado NOT IN ORDEN_NO_VALIDA` cuya versión 1 se
  emitió en la ventana; para un agrupador, la suma de sus variantes (incluidas las variantes eliminadas: su gasto
  fue real).
- `participacion_gasto` = gasto / Σ gasto de todas las unidades Kraljic clasificadas × 100, escala 4, HALF_UP.
  Si el gasto total es 0, todas tienen 0 e impacto bajo.
- Orden: gasto descendente y, a igualdad, `producto_id` ascendente. **Impacto alto** si el acumulado *antes* de la
  unidad es menor que `kraljic_umbral_impacto` (la unidad que cruza el 80 % es alta; con un solo producto con
  gasto, ese producto es alto). Gasto 0 ⇒ impacto bajo siempre.
- `compras_12m` = órdenes distintas (`consecutivo`) con la unidad (o alguna de sus variantes) en la ventana.
  Menos de 3 ⇒ `provisional = 1` y `cuadrante_calculado = RUTINARIO`, aunque se guarden los factores.

**Riesgo de suministro (0 a 100), suma de cuatro factores:**
| Factor | Dato | Puntos |
|---|---|---|
| Proveedores activos | proveedores `puedeOperar` en `proveedor_categoria` de la categoría del producto | 0 o 1 = 40 · 2 = 24 · 3 o más = 8 |
| Plazo | `plazo_entrega_dias` propio o el de la empresa; agrupador: el mayor de sus variantes activas (o el propio, o el de la empresa) | > 15 = 30 · 6 a 15 = 18 · ≤ 5 = 6 |
| Cumplimiento | promedio de `(puntualidad + cumplimiento_cantidad)/2` (solo los no NULL) de las evaluaciones de la ventana de las órdenes que contienen la unidad | 20 × (100 − cumplimiento) / 100, escala 2, HALF_UP; sin evaluaciones = D49 |
| Sin sustituto | `producto.sin_sustituto` (agrupador: el suyo) | 10 si está marcado |
**Riesgo alto** si `puntaje_riesgo ≥ kraljic_umbral_riesgo`.

**Cuadrante:** impacto alto + riesgo alto = ESTRATEGICO; alto + bajo = APALANCADO; bajo + alto = CUELLO_BOTELLA;
bajo + bajo = RUTINARIO (salvo provisional, que siempre es RUTINARIO).

**ABC (SIMPLE y VARIANTE):** `valor_salidas_12m` = Σ cantidad × `COALESCE(m.costo_unitario, p.costo_promedio,
p.costo_referencia, 0)` de las salidas de la ventana, con los mismos tipos y signos que `RotacionService`
(anulaciones y devoluciones restan; si el neto da negativo, 0). Mismo orden y regla del acumulado que el impacto:
A si el acumulado previo < 80 %, B si < 95 %, C el resto. Valor 0 ⇒ C. (80/95 son constantes de la clase, no
umbrales editables.)

**XYZ:** cantidades netas de salida por semana (semana `i` = `(fecha − desde) / 7`, 0..51), **contando las semanas
en cero**. Media μ y desviación estándar poblacional σ de las 52 semanas; `coef_variacion = σ / μ`, escala 4,
HALF_UP (raíz con `BigDecimal.sqrt(MathContext.DECIMAL64)`). X si CV < `xyz_umbral_x`, Z si CV > `xyz_umbral_z`,
Y en medio (incluidos los dos bordes). μ = 0 ⇒ `clase_xyz = NULL` (sin consumo).

**Fuente única:** unidad Kraljic con cuadrante efectivo ESTRATEGICO o CUELLO_BOTELLA y `proveedores_activos ≤ 1`.
**Bajo la meta de proveedores:** `proveedores_activos < min_prov_<cuadrante efectivo>` (se muestra; no avisa).

**Proveedores en riesgo** (se calcula al pedirlo, sin tabla):
- Proveedores `puedeOperar` con al menos una orden válida en la ventana.
- Probabilidad: promedio de `puntualidad`, `cumplimiento_cantidad` e `incidencias` (no NULL) de sus evaluaciones de
  la ventana: ≥ 90 = 1, de 75 a < 90 = 2, < 75 = 3; sin evaluaciones = 2.
- Impacto: el cuadrante efectivo más crítico de los productos de esas órdenes: ESTRATEGICO o CUELLO_BOTELLA = 3,
  APALANCADO = 2, RUTINARIO o sin clasificar = 1.
- Riesgo = probabilidad × impacto; 6 a 9 = ALTO, 3 a 4 = MEDIO, 1 a 2 = BAJO. Orden: riesgo desc, razón social.

## Backend
Paquete nuevo `com.proyecto.supply_core.compra.clasificacion` (`controller`, `dto`, `entity`, `enums`,
`repository`, `service`).

### Entrega A
1. **Enums:** `Cuadrante` (con `objetivo`, `estrategia`, `accion` en texto para la pantalla, una vez por cuadrante,
   y `critico()` para fuente única), `TipoUnidad`.
2. **Entidad** `ClasificacionProducto` con `@TenantId`, mapeando la tabla (sin mapear `vigente_producto`, o con
   `insertable = false, updatable = false`). Repositorio JPA con `vigentes()`, `vigenteDe(productoId)`,
   `historia(productoId, Pageable)` y `cerrarVigentes()` (`update ... set vigente = false where vigente = true`, el
   filtro de empresa lo pone `@TenantId`).
3. **`MotorClasificacion`** (Java puro, sin Spring ni base, como `MotorComparacion`): recibe `List<DatosUnidad>`
   (record con gasto, compras, proveedores, plazo, cumplimiento, sinSustituto) y `List<DatosSalidas>` (valor y las
   52 semanas) más `Umbrales`; devuelve `List<ResultadoKraljic>` y `List<ResultadoAbcXyz>` con todas las reglas de
   "Definiciones exactas". Métodos estáticos y públicos para probarlos uno a uno: `puntosProveedores`,
   `puntosPlazo`, `puntosCumplimiento`, `riesgo`, `marcarAcumulado` (sirve a impacto y ABC), `coeficiente`,
   `claseXyz`, `cuadrante`.
4. **`DatosClasificacionRepository`** (JDBC, `JdbcTemplate`, solo lectura, `empresa_id` a mano en cada tabla):
   `unidades()`, `gastoYCompras(desde, hasta)`, `proveedoresActivosPorCategoria()`, `cumplimientoPorProducto(desde)`,
   `salidasPorDia(desde, hasta)` (agrupa por producto y `DATE(creado_en)`; Java arma las semanas), `riesgoProveedores
   (desde)`. Mueve `ORDEN_NO_VALIDA` y `EMITIDA` de `IndicadoresComprasService` a una clase compartida
   `reporte/service/SqlCompras` (constantes públicas) y úsalas en los dos lados, sin cambiar su texto.
5. **`ClasificacionService`:**
   - `recalcular(Long usuarioId)`: `@Transactional`; primero `SELECT id FROM empresa WHERE id = ? FOR UPDATE` (dos
     recálculos de la misma empresa no se cruzan); lee datos, llama al motor, guarda el estado vigente anterior
     (para el aviso), `cerrarVigentes()` e inserta las filas nuevas por lotes (`saveAll` con lotes de 500 o
     `batchUpdate`). **Arrastra la corrección manual** (`cuadrante_manual`, justificación, usuario y fecha) de la
     vigente anterior a la nueva. Productos que ya no entran (eliminados, inactivos) quedan sin vigente. Devuelve
     `RecalculoResponse` (unidades, por cuadrante, fuentes únicas, duración). Con usuario: auditoría
     `CLASIFICACION_RECALCULAR`.
   - Aviso `FUENTE_UNICA` (por el servicio de notificaciones existente) solo por las unidades que **pasan a** fuente
     única en este recálculo; una línea por producto, un aviso por recálculo. **Destino (como quedó construido):** los
     roles fijos ADMIN_SISTEMA, ADMINISTRADOR y ADMIN_COMPRAS (`notificarRoles`), porque `NotificacionService` no
     notifica por permiso (solo a un usuario, un rol o varios roles); un rol propio de la empresa con
     `KRALJIC_GESTIONAR` no lo recibe. Mejora futura: notificar por permiso.
   - `corregir(productoId, cuadrante, justificacion)`: producto de la empresa (404 si no), unidad SIMPLE o AGRUPADOR
     (VARIANTE ⇒ 409 `CLASIFICAR_AGRUPADOR`); justificación obligatoria de 10 a 500 caracteres (400); cierra la
     vigente y crea una copia con los campos manuales; si el producto aún no tiene clasificación (nuevo), crea una
     fila con `provisional = 1`, factores NULL y el manual. Auditoría `CLASIFICACION_CORREGIR` con antes y después.
   - `quitarCorreccion(productoId)`: 409 `SIN_CORRECCION` si no hay manual; nueva versión sin manual; auditoría.
   - `matriz()`, `lista(filtros, Pageable)`, `detalle(productoId)` (factores, puntos de cada factor, historia de las
     últimas 24 versiones, proveedores activos de su categoría), `etiquetas(Collection<Long> ids)` (máximo 200; ids
     ajenos o sin clasificación se omiten), `cuadrantesDe(ids)`, `clasesDe(ids)` (ABC y XYZ vigentes, para el reabastecimiento), `proveedoresEnRiesgo()`.
   - `umbrales()` / `cambiarUmbrales(req)`: validación de rangos igual a los CHECK (400 `UMBRAL_INVALIDO`);
     auditoría `CLASIFICACION_UMBRALES` con antes y después; **no recalcula solo** (la respuesta dice "se aplican en
     el próximo recálculo").
6. **`ClasificacionJob`**: `@Scheduled(cron = "${app.compras.clasificacion-cron:0 30 2 1 * *}")` (día 1, 2:30;
   `"-"` lo apaga). Igual que `ReabastecimientoJob`: `EmpresaContexto.sinEmpresa(empresaRepository::todosLosIds)`
   y `EmpresaContexto.como(empresaId, () -> servicio.recalcular(null))`, un error por empresa se registra y no
   detiene a las demás. Agregar la clave comentada en `application.yaml`; en `application-test.yaml` `"-"`.
7. **`ClasificacionController`** `@RequiereModulo(Modulos.COMPRAS)`, `/api/compras/clasificacion`:
   | Método y ruta | Permiso | Notas |
   |---|---|---|
   | `GET /matriz` | `KRALJIC_VER` | 4 cuadrantes: productos, gasto, fuentes únicas, objetivo/estrategia/acción; fecha del último recálculo |
   | `GET /productos?cuadrante&abc&xyz&fuenteUnica&q&page&size` | `KRALJIC_VER` | página de 20 (máx. 100) |
   | `GET /productos/{productoId}` | `KRALJIC_VER` | 404 si es de otra empresa |
   | `GET /etiquetas?productoIds=1,2` | `KRALJIC_VER` | para la solicitud y su aprobación (la adjudicación cuando liste productos, fuera de la entrega A) |
   | `POST /recalcular` | `KRALJIC_GESTIONAR` | |
   | `PUT /productos/{productoId}/correccion` | `KRALJIC_GESTIONAR` | `{cuadrante, justificacion}` |
   | `DELETE /productos/{productoId}/correccion` | `KRALJIC_GESTIONAR` | |
   | `GET /umbrales` · `PUT /umbrales` | `KRALJIC_VER` · `KRALJIC_GESTIONAR` | |
   | `GET /proveedores-riesgo` | `KRALJIC_VER` | |
   Exportar: en `ExportacionController`, `GET /api/exportaciones/compras/clasificacion?formato=` con `KRALJIC_VER`,
   reutilizando `ClasificacionService.lista` (sin consultar por su cuenta).
8. Agregar `KRALJIC_VER` y `KRALJIC_GESTIONAR` a `Permisos`; `CLASIFICACION_*` a `AccionAuditoria`;
   `FUENTE_UNICA("Producto crítico con un solo proveedor activo")` a `EventoNotificacion`.
9. **Producto:** `sin_sustituto` en `Producto`, `ProductoRequest`/`ProductoResponse` y la carga por Excel no lo
   exige (por defecto falso). Lo edita quien ya edita productos (`PRODUCTO_GESTIONAR`).

### Entrega B (sin migración)
Revisado contra el código de `feature/clasificacion-productos` (4d08a5f) el 2026-12-04. **No necesita migración:**
lee `clasificacion_producto` (V74), usa los permisos que ya existen (`CONTRATO_OFERTAS`, `REABASTECIMIENTO_VER`,
`KRALJIC_VER`) y las tablas de contratos; no se reserva ningún número. Decisiones **D51** (cómo queda
el estado de un CZ "bajo pedido") y **D52** (cómo se siembran 12 meses de historia en la demo): Tomada (2026-12-04): la recomendada (a) en las
dos; el plan va escrito con esa opción.

10. **Ruta sugerida (T11, sin endpoint nuevo).**
    - `contrato/dto/CalculoContrato.java`: método nuevo `proveedorPuedeOperar()` = `contrato.getProveedor().puedeOperar()`
      y `puedeEmitirse()` = `cubreTodo() && dentroDelTope() && dentroDeLoAprobado() && proveedorPuedeOperar()` (Javadoc
      actualizado). Así la oferta exige lo mismo que `OrdenDirectaService.emitir`, que valida, en orden: solicitud
      `APROBADA`; contrato `ACTIVO` y vigente hoy (`ContratoService.exigirVigente`; las ofertas ya solo traen esos por
      `ContratoRepository.vigentesConProductos`); `ContratoService.proveedorPermitido` (las ofertas ya lo filtran);
      `puedeOperar()` del proveedor (**lo que faltaba**); cubre todo; tope; monto completo y dentro de lo aprobado.
      `emitir` no cambia (sigue lanzando `PROVEEDOR_NO_HABILITADO` antes de calcular).
    - `contrato/dto/OfertaContratoResponse.java`: campo nuevo `boolean proveedorHabilitado` justo después de
      `dentroDeLoAprobado`, con su `@param`; `of(...)` lo llena con `c.proveedorPuedeOperar()`. La orden directa lo
      usa para decir por qué no se puede.
    - La segregación (el solicitante no emite la orden de su propia solicitud, salvo ADMIN_SISTEMA, D36) depende de
      quién mira, no del contrato: **no** entra en `puedeEmitirse`; el front oculta el enlace.
    - Front `features/solicitudes/aprobaciones.ts` y `.html` (la ventana del detalle, donde ya está "Crear RFQ" con
      `puedeCrearRfq`): bloque "Ruta sugerida" solo si la seleccionada está `APROBADA`,
      `sesion.tienePermiso('CONTRATO_OFERTAS')` y `sesion.tieneModulo('COMPRAS')`. Al abrir el detalle llama una vez a
      `OrdenesService.ofertasContrato(id)` (ya existe); si falla, no muestra el bloque (sin aviso de error).
      - Alguna oferta con `puedeEmitirse` ⇒ "Orden por contrato (OC global)" con el número y el proveedor de la
        **primera** oferta emitible (el back ya las ordena: emitibles primero y la más barata antes). Enlace
        `routerLink="/app/ordenes/directa" [queryParams]="{ solicitud: s.id }"` solo si
        `sesion.tieneRol(ROLES_EMITIR_ORDEN)`, `sesion.tieneModulo('ORDENES_PAGOS')`, `!sesion.soloLectura()` y no
        (`esMia()` y no ADMIN_SISTEMA); si es suya, el texto "La orden la emite otra persona".
      - Ninguna ⇒ "Crear RFQ (OC puntual)" con el motivo de la primera oferta si hay una (no cubre todos los
        productos / pasa el tope / supera lo aprobado / proveedor no habilitado, leído de los booleanos) y el botón
        "Crear RFQ" que ya existe (con `puedeCrearRfq`). Sin ofertas: "Ningún contrato vigente cubre esta solicitud".
      - El front no suma ni compara montos: solo lee booleanos.
    - Front `features/ordenes/orden-directa.ts`: `readonly solicitud = input<string>()` (query param `?solicitud=`,
      igual que `rfq-nueva`; `withComponentInputBinding` ya está en `app.config.ts`); en `ngOnInit`, si es un número,
      `elegirSolicitud(id)`. En `orden-directa.html`, la oferta con `!proveedorHabilitado` dice "Proveedor no
      habilitado".

11. **Reabastecimiento con ABC-XYZ (T12, D48 y D51).** Archivos: `reorden/service/ReabastecimientoService.java` y
    `reorden/dto/ReabastecimientoItem.java`.
    - Inyectar `ClasificacionService` en los **dos** constructores (el público y el de pruebas con `Clock`). No hay
      ciclo: `ClasificacionService` no depende de nada de `reorden`.
    - En `planBase`, después de cargar `productos`: `Map<Long, ClaseAbcXyz> clases = clasificacionService.clasesDe(ids)`
      y, solo si `verClasificacion = SesionActual.opcional().map(u -> u.tienePermiso(Permisos.KRALJIC_VER)).orElse(false)`,
      `Map<Long, Cuadrante> cuadrantes = clasificacionService.cuadrantesDe(ids)`. Dos consultas por plan (no por
      producto). `opcional()` porque `ReabastecimientoAvisoService` corre en una tarea sin sesión.
    - Estáticos nuevos en `ReabastecimientoService` (se prueban con números a mano):
      `static int seguridadPorClase(int defecto, ClaseAbcXyz clase)`: AY o BZ ⇒ `ceil(defecto × 1,5)`; AZ ⇒
      `defecto × 2`; cualquier otra o `null` ⇒ `defecto`. `static boolean esBajoPedido(ClaseAbcXyz clase)` = abc `C` y
      xyz `Z`. Los factores son constantes de la clase (D48: no se editan).
    - `Parametros` pasa a `(int plazo, boolean plazoPropio, int seguridad, int cobertura, boolean bajoPedido)`.
      Seguridad = `p.getDiasSeguridad()` si el producto tiene días propios; si no,
      `seguridadPorClase(empresa.diasSeguridadDefecto(), clases.get(id))`. `bajoPedido = esBajoPedido(clase)` aunque
      el producto tenga días propios (los días propios solo mandan sobre la seguridad).
    - En `calcular(...)`, si `prm.bajoPedido()` (**D51 (a), tomada 2026-12-04**): no se proyecta por consumo.
      `cantidad = stock < mínimo ? ceil(max(0, mínimo − disponible)) : 0` (sin llevar al máximo ni a la cobertura; en
      la vista por sede el mínimo es el de la sede, como hoy). Estado `PEDIR_YA` con motivo "Comprar bajo pedido (CZ):
      está bajo el mínimo." y `pedirAntesDe = hoy` si `cantidad > 0`; si no, `OK` con motivo "Comprar bajo pedido
      (CZ): se pide cuando haya un pedido del cliente." y `pedirAntesDe = null`. Consumo, cobertura y agotamiento se
      siguen calculando y mostrando. (D51 tomada (a): no se implementan (b) ni (c).)
    - `ReabastecimientoItem`: cinco campos nuevos **al final** del record (después de `cantidadComprar`), con su
      `@param`: `String claseAbc`, `String claseXyz`, `String cuadrante`, `boolean bajoPedido`,
      `BigDecimal cantidadProximaCompra`. `conTraslado` los copia; método nuevo
      `conClasificacion(String abc, String xyz, String cuadrante)` (copia). `calcular` deja las tres etiquetas en
      `null` y `planBase` llama a `conClasificacion` solo con `verClasificacion` (comportamiento 5 de la spec:
      ALMACENISTA tiene `REABASTECIMIENTO_VER` y no `KRALJIC_VER`, así que no recibe las etiquetas). `bajoPedido` y
      los días de seguridad se aplican siempre: son el cálculo, no la etiqueta.
    - `cantidadProximaCompra` (la usa el cronograma), en `calcular`: `cantidad` si es mayor que 0; si no, con consumo
      y sin bajo pedido, `max(0, objetivo − puntoPedido)` redondeado hacia arriba a entero (lo que se pediría el día
      en que lo disponible baje al punto de pedido, con el mismo tope del máximo que ya se aplica a `objetivo`); sin
      consumo o bajo pedido, 0. **Corrección de la revisión:** sin esto el cronograma solo vería lo que hay que pedir
      hoy (un producto en `OK` tiene hoy cantidad 0) y los meses 2 a 6 saldrían vacíos.
    - Quienes leen `estado` (`ReabastecimientoAvisoService`, `TableroService`, `CatalogoService.oportunidades`) no se
      tocan: con D51 (a) un CZ sobre su mínimo deja de salir como urgente en el aviso diario y en el tablero.
    - Front `features/inventario/reabastecimiento.ts` y `.html`: columnas "ABC-XYZ" (texto `AZ`) y "Cuadrante"
      (pastilla con el texto que llega, sin llamar a `/etiquetas`; las dos columnas no se pintan si ningún item trae
      `claseAbc`) y la marca "Bajo pedido" en la fila. `elegirTodos()`, `todosElegidos()` y la casilla del encabezado
      usan `pedibles().filter(i => !i.bajoPedido)`; un "bajo pedido" con cantidad se puede marcar a mano.
      **Aceptado en la revisión:** la selección por defecto al cargar (urgentes y pedir ya) tampoco marca los "bajo
      pedido" (es la misma regla de D48: lo automático los salta), y `cuadrante` lleva el nombre legible
      (`Cuadrante.nombre()`, "Cuello de botella"), no el código del enum: la pantalla solo lo muestra.

12. **Cronograma de compras (T13).**
    - DTO nuevo `reorden/dto/CronogramaResponse.java` (records anidados, con Javadoc):
      `CronogramaResponse(LocalDate hoy, List<MesCronograma> meses)`;
      `MesCronograma(String mes, List<CompraPrevista> compras, List<ContratoPorVencer> contratos,
      BigDecimal totalEstimado, int comprasSinCosto)` (`mes` como `"2026-12"`);
      `CompraPrevista(Long productoId, String codigo, String nombre, String unidad, EstadoReabastecimiento estado,
      LocalDate fecha, BigDecimal cantidad, BigDecimal costoUnitario, BigDecimal valorEstimado, boolean bajoPedido)`;
      `ContratoPorVencer(Long contratoId, String numero, String proveedor, LocalDate vigenteHasta, long diasRestantes)`.
    - `contrato/repository/ContratoRepository.activosQueVencenEntre(LocalDate desde, LocalDate hasta)`: JPQL con
      `@EntityGraph(attributePaths = "proveedor")`, `c.estado = ACTIVO and c.vigenteHasta between :desde and :hasta
      order by c.vigenteHasta, c.id` (la empresa la pone el `@TenantId` de `Contrato`).
    - `ReabastecimientoService.cronograma(int meses)`, `@Transactional(readOnly = true)`: `meses` fuera de 1..6 ⇒
      `ParametroInvalidoException("MESES_INVALIDO", ...)` (400). Ventana: del mes de `hoy` (con el `reloj`) al mes
      `hoy + meses − 1`. Base: `plan(null)` (toda la empresa; el cronograma no es por sede ni lleva traslados).
      - Compras: items con `cantidadProximaCompra > 0`; `fecha = pedirAntesDe`, o `hoy` si es `null`; van al mes de
        `fecha` y lo que cae después de la ventana se omite (URGENTE y PEDIR_YA tienen `pedirAntesDe = hoy`, así que
        caen en el mes actual). Orden: fecha y nombre.
      - Valor: `costoUnitario = COALESCE(costoPromedio, costoReferencia)` del `Producto` (una sola
        `productoRepository.findAllById` con los ids que entran); `valorEstimado = cantidad × costoUnitario`, escala
        2, HALF_UP; sin costo ⇒ `costoUnitario` y `valorEstimado` en `null` y suma 1 a `comprasSinCosto`.
      - Contratos: `activosQueVencenEntre(hoy, último día del último mes)`; `diasRestantes` = días de calendario
        desde hoy. El contrato no tiene un monto único, así que **no suma dinero** al mes.
      - `totalEstimado` = Σ `valorEstimado` no nulos del mes, escala 2. Todo en Java; los meses sin nada salen igual
        (listas vacías, total 0,00).
    - `reorden/controller/ReabastecimientoController`: `GET /api/reabastecimiento/cronograma?meses=3`
      (`@RequestParam(defaultValue = "3") int meses`) con `@RequierePermiso(Permisos.REABASTECIMIENTO_VER)` (la clase
      ya tiene `@RequiereModulo(Modulos.COMPRAS)`).
    - Front: método `cronograma(meses)` en `core/servicios/inventario.service.ts` (el que ya llama a
      `/api/reabastecimiento`); pestaña "Cronograma" en `features/inventario/reabastecimiento.html` con selector de
      1 a 6 meses; por mes: compras (producto, fecha, cantidad, valor o "sin costo", marca bajo pedido), contratos que
      vencen y el total que llega del back. La UI no suma.

13. **Demo de 12 meses (T14, D52 (a) y D53 (a) tomadas 2026-12-04).** Revisión del arquitecto (2026-12-04)
    contra lo construido: `scripts/sembrar_demo.py` **no crea órdenes de compra, recepciones ni evaluaciones** (nunca
    las creó: el plan anterior decía "sigue creando" por error); crea por la API la empresa, usuarios, productos con
    su existencia inicial (`AJUSTE_POSITIVO`) y salidas (`SALIDA_CONSUMO`), y precios de venta.
    - **Construido y aceptado:** con `--historia` las salidas de `PAREJOS` se parten en 52 movimientos y las de `PICOS`
      en 4, **por la API** (no por SQL). Es una aclaración de D52 (a), no un cambio: las filas nuevas son movimientos
      reales de la app (el stock solo cambia por `movimiento_inventario`) y el SQL sigue solo moviendo fechas. Al
      final corre por `docker compose exec -T db` (el servicio se llama `db`, no `mysql`; la clave es la de root que
      ya tiene el contenedor, `$MYSQL_ROOT_PASSWORD`, no se lee del `.env` ni se escribe) unos `UPDATE` con
      `@e = empresa de la demo por NIT` y `empresa_id = @e` en cada tabla: órdenes, recepciones y evaluaciones (si
      las hay), existencias iniciales 370 días atrás y salidas repartidas en las semanas 0..51 de la ventana (X
      parejo, Z con picos en 4 semanas).
    - **Arreglo pendiente (programador, sin decisión):** `cada = max(sale // partes, 1)` cambia el total de salidas
      respecto al modo normal (CEM-50 260 de 280, GUA-01 52 de 100, BRK-20 8 de 10, LAM-09 4 de 6). Repartir el
      residuo: las primeras `sale % partes` partes llevan una unidad más; si `sale < partes`, solo `sale` partes de 1
      (para un parejo con `sale < 52` el CV ya no es 0: elegir parejos con `sale ≥ 52`, como CEM-50 y GUA-01).
      Comprobar a mano que ABC deja al menos un A parejo (AX), un A con picos (AZ) y un C con picos (CZ).
    - **D53 (a), tomada 2026-12-04: compras reales por la API.** Sin órdenes, toda unidad tiene `compras_12m < 3` y
      Kraljic sale RUTINARIO provisional. Con `--historia`, **después del paso 7** (proveedor Electro Sur) y **antes**
      de escribir las credenciales y de `repartir_historia()`, una función nueva `sembrar_compras()` hace todo por la
      API (nada por SQL). Pide de nuevo los tokens con `sesion()` antes de empezar (el JWT dura 15 min). Verificado
      contra el código el 2026-12-04:
      - **Quién hace qué** (segregación y permisos de V43): pide `bodeguero@` (SOLICITANTE); aprueba `jefe.compras@`
        (la política SOLICITUD del paso 6 es de ADMIN_COMPRAS); proveedores, contratos y plazo los crea
        `jefe.compras@` (CONTRATO_GESTIONAR, PRODUCTO_GESTIONAR); emite la orden directa y registra lo del proveedor
        `comprador@` (COMPRADOR tiene ORDEN_GESTIONAR; el solicitante no puede emitir la de su propia solicitud);
        recibe y cierra `bodeguero@` (ALMACENISTA: RECEPCION_REGISTRAR y RECEPCION_CERRAR).
      - **Endpoints, en este orden** (todos existen; cuerpos según los DTO):
        1. Productos (solo con `--historia`): en el `POST /api/productos` del paso 5 sumar `'sinSustituto': True`
           a BRK-20 y CAB-12 (`ProductoRequest.sinSustituto`); después `PATCH /api/productos/{id}/plazo`
           `{plazoEntregaDias: 20, diasSeguridad: null}` a esos dos (`ProductoPlazoRequest`, máximo 120).
        2. Proveedores: `POST /api/proveedores` (`ProveedorNuevoRequest`: `razonSocial`, `nit`, `correo`,
           `telefono`, `categoriaIds`; queda HABILITADO) tres veces, cada uno con Construcción, Herramientas y
           Pintura (nombres inventados, NIT de 9 dígitos con `-d`, correos `@*.local`). Electro Sur sigue con
           Eléctrico y Herramientas. Resultado: Eléctrico 1 proveedor; Construcción 3; Pintura 3; Herramientas 4.
        3. Contratos: `POST /api/contratos` (`ContratoRequest`: `proveedorId`, `numero`, `descripcion`,
           `vigenteDesde`, `vigenteHasta`, `precios[{productoId, precioUnitario, impuestoPct, cantidadMaxima}]`),
           uno por proveedor: `CT-DEMO-ELE` (Electro Sur: CAB-12, BRK-20, LAM-09) y `CT-DEMO-1..3` (los nuevos:
           CEM-50, TOR-01, GUA-01, PIN-20, BRO-03). `vigenteDesde` = hoy − 380 días (el API lo acepta en el
           pasado; así no hace falta moverlo por SQL), `vigenteHasta` = hoy + 40, + 75, + 130 y + 170 días (el
           cronograma muestra vencimientos en meses distintos). `impuestoPct` 19, `cantidadMaxima` null.
           **`precioUnitario` = el costo del producto en la lista `productos` del script, igual en los cuatro
           contratos**: la recepción copia el precio de la orden al `costo_referencia` y la solicitud se estima con
           él; si un contrato fuera más caro que otro, la siguiente orden directa fallaría con
           `ORDEN_SUPERA_APROBADO` (subtotal > monto aprobado).
        4. Por cada orden de la tabla de abajo, **una a la vez** (si hay otra solicitud abierta del mismo centro de
           costo con el mismo producto, `enviar` falla con `SOLICITUD_DUPLICADA`; la orden directa la deja
           ADJUDICADA):
           a. `POST /api/solicitudes` (`SolicitudRequest`: `motivo`, `fechaRequerida` = hoy + 7, `lineas
              [{productoId, unidadMedidaId: UND, cantidad}]`, sin `modoProveedor`) → BORRADOR.
           b. `POST /api/solicitudes/{id}/enviar` sin cuerpo → PENDIENTE_APROBACION.
           c. `POST /api/solicitudes/{id}/decision` `{decision: 'APROBADA'}` (`DecisionRequest`) → APROBADA.
           d. `POST /api/ordenes/directa` (`EmitirDirectaRequest`: `solicitudId`, `contratoId`,
              `bodegaDestinoId`, `lugarEntrega` 'Bodega principal', `fechaEntregaEsperada` = hoy + 5, o + 20 en
              BRK-20 y CAB-12; debe ser futura) → orden EMITIDA (guardar `id` y `lineas[].id`).
           e. `POST /api/ordenes/{id}/proveedor/aceptar`, luego `/preparar`, luego `/despachar`, sin cuerpo
              (`OrdenProveedorComprasController`; la recepción exige DESPACHADA: EMITIDA → ACEPTADA_PROVEEDOR →
              EN_PREPARACION → DESPACHADA, no se puede saltar).
           f. `POST /api/ordenes/{id}/recepciones` (`RegistrarRecepcionRequest`: `bodegaId`, `lineas[{ordenLineaId,
              cantidadRecibida}]`) con la cantidad completa → RECIBIDA_TOTAL; sube el stock con `ENTRADA_COMPRA`
              (regla de oro 2).
           g. `POST /api/ordenes/{id}/recepciones/cerrar` `{}` (`CerrarRecepcionRequest`) → CERRADA. **La evaluación
              no tiene endpoint propio:** el cierre llama a `EvaluacionProveedorService.registrar` (puntualidad y
              cumplimiento calculados por Java). Excepción a propósito: la **primera** orden de CAB-12 se recibe al
              80 % (80 de 100) y se cierra con `{motivo: 'Faltante de la demostración'}` (con faltante el motivo es
              obligatorio), para que haya un cumplimiento menor a 100 en el riesgo de proveedor.
      - **Órdenes** (26; los dos primeros suman el 87 % del gasto, así el impacto alto queda en CEM-50 y BRK-20,
        porque el corte marca a quien tiene acumulado previo < 80 %):

        | Producto | Órdenes × cantidad | Contratos | Gasto |
        |---|---|---|---|
        | CEM-50 | 4 × 100 | CT-DEMO-1, 2, 3, 1 | 12.800.000 |
        | BRK-20 | 4 × 150 | CT-DEMO-ELE | 12.600.000 |
        | PIN-20 | 3 × 2 | CT-DEMO-1, 2, 3 | 1.110.000 |
        | CAB-12 | 3 × 100 | CT-DEMO-ELE | 840.000 |
        | TOR-01 | 3 × 50 | CT-DEMO-1, 2, 3 | 675.000 |
        | GUA-01 | 3 × 20 | CT-DEMO-1, 2, 3 | 450.000 |
        | LAM-09 | 3 × 20 | CT-DEMO-ELE | 408.000 |
        | BRO-03 | 3 × 10 | CT-DEMO-1, 2, 3 | 270.000 |

        Riesgo esperado (umbral 50): BRK-20 y CAB-12 = 40 (un proveedor) + 30 (plazo 20) + 10 (sin sustituto) +
        cumplimiento ≥ 80 → alto; CEM-50 y GUA-01 = 8 (tres o más) + plazo de la empresa + ~0 → bajo. Resultado:
        CEM-50 APALANCADO, BRK-20 ESTRATEGICO, CAB-12 CUELLO_BOTELLA, GUA-01 RUTINARIO (LAM-09 puede salir cuello
        de botella según el plazo por defecto de la empresa; no importa). El ABC-XYZ no cambia (sale de las
        salidas, no de las compras). Consecuencia aceptada: el stock final sube (BRK-20 queda con 600 unidades);
        el reabastecimiento de la demo muestra menos urgentes.
      - **`UPDATE` de fechas** (en `sql_historia()`, en este orden; **todas** con `empresa_id = @e`; las tablas
        hijas sin `empresa_id` se filtran por su padre). Solo mueven fechas, no insertan ni tocan cantidades:
        1. `orden_compra`: `creado_en` y `fecha_entrega_esperada` (ya construido).
        2. Nuevo: `solicitud_compra s JOIN orden_compra o ON o.solicitud_id = s.id`: `s.creado_en = o.creado_en −
           3 días`, `s.enviado_en = o.creado_en − 2 días`, `s.fecha_requerida = DATE(o.creado_en) + 7 días`;
           `WHERE s.empresa_id = @e AND o.empresa_id = @e`.
        3. Nuevo: `aprobacion_solicitud a JOIN solicitud_compra s ON s.id = a.solicitud_compra_id JOIN orden_compra
           o ON o.solicitud_id = s.id`: `a.decidido_en = o.creado_en − 1 día`; `WHERE s.empresa_id = @e AND
           o.empresa_id = @e`.
        4. Nuevo: `orden_compra_estado_historial h JOIN orden_compra o ON o.id = h.orden_compra_id`:
           `h.creado_en = LEAST(NOW(), o.creado_en + INTERVAL n DAY)` con n = 0 EMITIDA, 1 ACEPTADA_PROVEEDOR,
           2 EN_PREPARACION, 3 DESPACHADA, 5 RECIBIDA_PARCIAL/RECIBIDA_TOTAL, 7 CERRADA; `WHERE o.empresa_id = @e`.
        5. `recepcion.recibido_en` (+ 5 días) y `evaluacion_proveedor.creado_en` (+ 7 días) (ya construidos).
        6. Nuevo, **después del 5**: `movimiento_inventario m JOIN recepcion r ON r.id = m.referencia_id AND
           m.referencia_tipo = 'RECEPCION'`: `m.creado_en = r.recibido_en`; `WHERE m.empresa_id = @e AND
           r.empresa_id = @e AND m.tipo = 'ENTRADA_COMPRA'` (si no, el kardex muestra las entradas hoy).
        7. Existencia inicial y salidas (ya construidos).
        `contrato` no se toca (la vigencia ya se creó en el pasado por el API); `auditoria` y notificaciones
        tampoco (son registro de lo que pasó de verdad). Limitación aceptada: `stock_resultante` de cada movimiento
        guarda el saldo del orden en que se creó, así que en el kardex ordenado por fecha la columna de saldo no
        sigue la secuencia; el stock final sí es correcto.
    - Meta tras "Recalcular ahora": AX, AZ y CZ (ya con lo construido más el arreglo) y, con D53 (a), al menos un
      producto en cada cuadrante. Solo para la base de Docker de la demo; el script lo dice en su ayuda.

## Frontend
- **A:** `features/compras/clasificacion/` (carpeta nueva): `clasificacion.ts` con la matriz 2×2 (conteo, gasto,
  objetivo/estrategia/acción), clic en un cuadrante abre la lista paginada con filtros ABC/XYZ y "fuente única";
  detalle en `sc-ventana-vidrio` con factores e historia; corregir y quitar corrección (justificación); umbrales;
  "Recalcular ahora"; exportar. Ruta `/app/compras/clasificacion`, menú Compras "Clasificación de productos" con
  `conPermiso([...], 'KRALJIC_VER')`; botones de gestionar con `KRALJIC_GESTIONAR` (053).
- **A:** componente `core/ui/etiqueta-cuadrante.ts` (pastilla con el cuadrante y aviso de fuente única) que recibe
  los ids y llama una sola vez a `/etiquetas`; se usa en el detalle de la solicitud y en la bandeja de aprobación
  de solicitudes; la adjudicación cuando liste productos (fuera de la entrega A: hoy la bandeja de adjudicación y el
  análisis no muestran productos). Sin `KRALJIC_VER` no se pide ni se muestra (no da error).
- **A:** pestaña o sección "Proveedores en riesgo" en Proveedores (visible con `KRALJIC_VER`); casilla "Sin sustituto
  o importado" en el formulario del producto.
- **B:** el detalle (archivos, condiciones de visibilidad y enlaces) está en "Backend › Entrega B", puntos 10 a 12:
  "Ruta sugerida" en la ventana del detalle de `aprobaciones` (solicitud APROBADA, con `CONTRATO_OFERTAS`), la orden
  directa acepta `?solicitud=`, columnas ABC-XYZ, cuadrante y "bajo pedido" en el plan de reabastecimiento ("Elegir
  todos" salta los "bajo pedido") y pestaña "Cronograma" en Reabastecimiento.
- Textos con el glosario de la 052; `npm run api:tipos` después de cada entrega.

## Casos borde
- Empresa sin órdenes: todo RUTINARIO provisional, participación 0; la matriz lo dice ("faltan compras para
  clasificar").
- Producto eliminado o desactivado entre recálculos: pierde su vigente en el siguiente recálculo; su historia queda.
- Proveedor suspendido o eliminado: no cuenta como activo ni aparece en "Proveedores en riesgo"; su gasto pasado sí
  cuenta en el gasto del producto.
- Orden con nueva versión: solo cuenta la vigente (las `REEMPLAZADA` se excluyen); la fecha es la de la versión 1.
- Recepción parcial: el gasto es el de la orden (lo pedido), no lo recibido; es lo que la guía llama gasto.
- Movimientos sin `costo_unitario` (antes de la V36): toman el costo promedio del producto.
- Variante movida de agrupador: el recálculo la toma con su agrupador actual.
- Recálculo del botón mientras corre la tarea: el `FOR UPDATE` de la empresa los pone en fila; el índice único
  `uq_clasif_vigente` impide dos vigentes aunque algo falle.
- Corrección de un producto recién creado (sin fila): se permite y queda provisional + manual.
- Umbral de impacto 95 con un solo proveedor: válido; X debe ser menor que Z (400 si no).
- (B) Contrato con proveedor suspendido o eliminado: la oferta sale con `puedeEmitirse = false` y
  `proveedorHabilitado = false`; la ruta dice "Crear RFQ" aunque el contrato cubra todo y quepa.
- (B) Quien mira es el solicitante (no ADMIN_SISTEMA): ve la ruta pero no el enlace a la orden directa (D36).
- (B) Empresa con seguridad por defecto 0: AY, BZ y AZ siguen en 0 (multiplicar 0 da 0).
- (B) CZ con stock bajo el mínimo pero con lo que viene en camino ya por encima: cantidad 0 y `OK` (D51 (a)).
- (B) Producto clasificado que pasa a tener días de seguridad propios: mandan los propios; sigue "bajo pedido" si
  es CZ.
- (B) Variante: usa su propia clase ABC-XYZ y el cuadrante de su agrupador (`cuadrantesDe` ya lo resuelve).
- (B) Producto sin costo en el cronograma: valor "sin costo", no cuenta en el total.
- (B) Contrato ACTIVO que vence hoy: entra en el mes actual con `diasRestantes = 0`; uno ya vencido no entra.

## Pruebas
**Unitarias (JUnit, sin Spring):**
- `MotorClasificacionTest`: cada factor de riesgo en sus bordes (1, 2, 3 proveedores; plazo 5, 6, 15, 16;
  cumplimiento 100, 0 y sin datos; sin sustituto); acumulado 80 % con el producto que cruza, empate por id, gasto 0,
  un solo producto; los 4 cuadrantes; provisional con 2 compras; ABC con 80/95; CV con semanas en cero (caso a mano:
  10 en una semana y 0 en 51 ⇒ Z; 5 todas las semanas ⇒ X con CV 0); bordes X/Y/Z en 0,5 y 1; μ = 0 ⇒ NULL.
  Los dos primeros criterios de aceptación con sus números.
- `ClasificacionServiceTest` (Mockito): la corrección manual se arrastra en el recálculo; quitar corrección; VARIANTE
  ⇒ 409; justificación corta ⇒ 400; el aviso solo sale por las que pasan a fuente única; auditoría en cada acción.
- Entrega B (los nombres son los del código: no existe `ReabastecimientoServiceTest` ni `CalculoContratoTest`):
  - `contrato/dto/CalculoContratoTest` (nuevo, JUnit puro): todo en regla con proveedor HABILITADO ⇒
    `puedeEmitirse` verdadero; el mismo con proveedor SUSPENDIDO ⇒ falso; con proveedor eliminado ⇒ falso;
    `OfertaContratoResponse.of` copia `proveedorHabilitado`.
  - `ContratoServiceTest` (extender): `ofertas` con dos contratos, uno de proveedor suspendido ⇒ ese sale con
    `puedeEmitirse = false` y después del emitible. `OrdenDirectaServiceTest` ya cubre `PROVEEDOR_NO_HABILITADO`
    (verificar que siga en verde): oferta y emisión dicen lo mismo.
  - `reorden/service/ReabastecimientoCalculoTest` (extender; es la prueba del `calcular` estático):
    `seguridadPorClase` con defecto 3 ⇒ AY 5, BZ 5, AZ 6, AX 3, CZ 3, `null` 3; defecto 0 ⇒ 0. CZ: mínimo 10, stock
    4, por recibir 2 ⇒ cantidad 4, `PEDIR_YA`, `bajoPedido`; CZ sobre el mínimo con consumo alto ⇒ cantidad 0, `OK`,
    `pedirAntesDe` nulo. `cantidadProximaCompra` de un producto en `OK` con números a mano (consumo × cobertura) y
    con máximo que la recorta; sin consumo ⇒ 0.
  - `reorden/service/ReabastecimientoServiceTest` (nuevo, Mockito, con el constructor de `Clock`): producto con días
    propios no cambia aunque sea AZ; sin clasificación vigente sale igual que hoy; sin `KRALJIC_VER` (o sin sesión)
    las etiquetas van nulas pero la seguridad por clase sí se aplica. Cronograma con reloj fijo: URGENTE en el mes
    actual; OK con `pedirAntesDe` en el mes 2 y su `cantidadProximaCompra`; uno con fecha después de la ventana no
    sale; contrato que vence en el mes 2; producto sin costo ⇒ valor nulo y `comprasSinCosto = 1`; total del mes a
    mano; `meses` 0 y 7 ⇒ `MESES_INVALIDO`.

**Integración (perfil `test`, MySQL real):**
- `ClasificacionIntegracionTest`: con órdenes (una `REEMPLAZADA`, una `CANCELADA`), un proveedor suspendido y uno
  eliminado en la categoría, variantes con su agrupador; verifica gasto, proveedores activos, cuadrante del agrupador
  y ABC por variante; dos recálculos seguidos dejan una sola vigente por producto.
- `AislamientoEmpresasTest` (método nuevo `laClasificacionDeProductosNoSeCruzaEntreEmpresas`): empresa B con
  órdenes, proveedores, evaluaciones y salidas; A recalcula y (1) ninguna fila de A apunta a productos de B; (2) el
  gasto, los proveedores activos y el cumplimiento de A no suman nada de B (mismo nombre de categoría en las dos);
  (3) `GET /productos/{idDeB}` y `PUT/DELETE /productos/{idDeB}/correccion` desde A ⇒ 404; (4) `/etiquetas` con ids
  de B ⇒ lista vacía; (5) `/matriz`, `/productos`, `/proveedores-riesgo` de A no muestran nada de B; (6) los
  umbrales de A no cambian los de B; (7) la tarea programada con las dos empresas deja a cada una con sus filas.
- `AislamientoEmpresasTest`, entrega B (método nuevo `elCronogramaDeComprasNoSeCruzaEntreEmpresas`): B tiene un
  contrato ACTIVO que vence en 20 días y un producto con salidas bajo su mínimo; `GET
  /api/reabastecimiento/cronograma?meses=6` de A no trae ni el producto ni el contrato de B, y el de B sí los trae
  (prueba de que el caso no está vacío). Más: `GET /api/contratos/ofertas?solicitudId={solicitud de B}` desde A ⇒ 404
  (si ya lo cubre la prueba de contratos de la 18-b, citarla y no duplicar).
- Permisos (`@WebMvcTest` o integración): sin `KRALJIC_VER` ⇒ 403 en las lecturas; sin `KRALJIC_GESTIONAR` ⇒ 403
  en recalcular, corregir y umbrales; módulo COMPRAS apagado ⇒ 403 `MODULO_NO_CONTRATADO`. (B) Sin
  `REABASTECIMIENTO_VER` ⇒ 403 en `/api/reabastecimiento/cronograma` (en `reorden/controller`, como las demás rutas
  del reabastecimiento).
- Migración: la V74 corre en la base de prueba (Flyway la recrea) y ADMIN_SISTEMA tiene los dos permisos.

**Frontend (Vitest):** matriz con 4 cuadrantes y clic que filtra; corregir exige justificación; botones ocultos sin
`KRALJIC_GESTIONAR`; la etiqueta no llama a la API sin `KRALJIC_VER`. (B) `aprobaciones.spec.ts`: ruta "Orden por
contrato" con enlace si una oferta tiene `puedeEmitirse`; "Crear RFQ" si ninguna (incluido el caso de proveedor no
habilitado); sin `CONTRATO_OFERTAS` no llama a las ofertas; el solicitante no ve el enlace. `orden-directa`: con
`?solicitud=` elige la solicitud. `reabastecimiento.spec.ts`: "Elegir todos" salta los "bajo pedido"; sin
`claseAbc` no pinta las columnas; la pestaña Cronograma pinta los meses y el total que llega.

**Cierre:** `./mvnw verify` (con doclint), `npm test`, `npm run api:tipos`; revisión en Docker con la demo (B: 12
meses de salidas en `scripts/sembrar_demo.py --historia` con AX, AZ y CZ; los cuatro cuadrantes, según D53).
