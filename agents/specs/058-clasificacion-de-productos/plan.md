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

### Entrega B
10. **Ruta sugerida (sin endpoint nuevo):** arreglar `CalculoContrato.puedeEmitirse()` para que exija también
    `contrato().getProveedor().puedeOperar()` (así la oferta coincide con lo que `OrdenDirectaService.emitir`
    acepta). La ruta es `ORDEN_POR_CONTRATO` si alguna oferta de `GET /api/contratos/ofertas` tiene
    `puedeEmitirse`; si no, `CREAR_RFQ`. La calcula el front con ese booleano (no suma ni compara montos).
11. **Reabastecimiento con ABC-XYZ (D48):** en `planBase`, leer `ClasificacionService.clasesDe(ids)` (una consulta)
    y, solo si el producto **no** tiene `dias_seguridad` propio, `seguridad = ceil(defecto × factor)` con el factor de
    D48. CZ: `bajoPedido = true`, motivo "Comprar bajo pedido (CZ)…", y `cantidadSugerida` solo repone hasta el
    mínimo (0 si no está bajo el mínimo). Sin clasificación vigente: como hoy. Agregar a `ReabastecimientoItem`
    `claseAbc`, `claseXyz`, `cuadrante`, `bajoPedido` y conservar `conTraslado`. `calcular(...)` sigue estático: el
    factor entra por `Parametros` (nuevo campo `bajoPedido`).
12. **Cronograma:** `GET /api/reabastecimiento/cronograma?meses=3` (1 a 6) con `REABASTECIMIENTO_VER`, en
    `ReabastecimientoService.cronograma(meses)`: por mes, (a) productos del plan con `pedirAntesDe` en ese mes y
    `cantidadComprar > 0` (URGENTE y PEDIR_YA caen en el mes actual), con `valorEstimado = cantidad ×
    COALESCE(costo_promedio, costo_referencia)` escala 2 (sin costo: NULL y "sin costo"); (b) contratos ACTIVOS cuyo
    `vigente_hasta` cae en ese mes. Totales por mes en Java. Solo la próxima compra de cada producto (no proyecta
    compras repetidas).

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
- **B:** "Ruta sugerida" en el detalle de la solicitud APROBADA (con `CONTRATO_OFERTAS`): "Orden por contrato" con
  enlace a la orden directa, o "Crear RFQ". Columnas ABC-XYZ, cuadrante y la marca "bajo pedido" en el plan de
  reabastecimiento ("Elegir todos" salta los "bajo pedido"); pestaña "Cronograma" en Reabastecimiento.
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

## Pruebas
**Unitarias (JUnit, sin Spring):**
- `MotorClasificacionTest`: cada factor de riesgo en sus bordes (1, 2, 3 proveedores; plazo 5, 6, 15, 16;
  cumplimiento 100, 0 y sin datos; sin sustituto); acumulado 80 % con el producto que cruza, empate por id, gasto 0,
  un solo producto; los 4 cuadrantes; provisional con 2 compras; ABC con 80/95; CV con semanas en cero (caso a mano:
  10 en una semana y 0 en 51 ⇒ Z; 5 todas las semanas ⇒ X con CV 0); bordes X/Y/Z en 0,5 y 1; μ = 0 ⇒ NULL.
  Los dos primeros criterios de aceptación con sus números.
- `ClasificacionServiceTest` (Mockito): la corrección manual se arrastra en el recálculo; quitar corrección; VARIANTE
  ⇒ 409; justificación corta ⇒ 400; el aviso solo sale por las que pasan a fuente única; auditoría en cada acción.
- Entrega B: `ReabastecimientoServiceTest` (extender): seguridad por clase con y sin `dias_seguridad` propio; CZ
  bajo pedido; sin clasificación igual que hoy. `CalculoContratoTest`: proveedor suspendido ⇒ `puedeEmitirse` falso.
  Cronograma: URGENTE en el mes actual, contrato que vence en el mes 2, valor sin costo NULL.

**Integración (perfil `test`, MySQL real):**
- `ClasificacionIntegracionTest`: con órdenes (una `REEMPLAZADA`, una `CANCELADA`), un proveedor suspendido y uno
  eliminado en la categoría, variantes con su agrupador; verifica gasto, proveedores activos, cuadrante del agrupador
  y ABC por variante; dos recálculos seguidos dejan una sola vigente por producto.
- `AislamientoEmpresasTest` (método nuevo `laClasificacionDeProductosNoSeCruzaEntreEmpresas`): empresa B con
  órdenes, proveedores, evaluaciones y salidas; A recalcula y (1) ninguna fila de A apunta a productos de B; (2) el
  gasto, los proveedores activos y el cumplimiento de A no suman nada de B (mismo nombre de categoría en las dos);
  (3) `GET /productos/{idDeB}` y `PUT/DELETE /productos/{idDeB}/correccion` desde A ⇒ 404; (4) `/etiquetas` con ids
  de B ⇒ lista vacía; (5) `/matriz`, `/productos`, `/proveedores-riesgo` de A no muestran nada de B; (6) los
  umbrales de A no cambian los de B; (7) la tarea programada con las dos empresas deja a cada una con sus filas. En la
  entrega B, `/api/reabastecimiento/cronograma` de A sin productos ni contratos de B.
- Permisos (`@WebMvcTest` o integración): sin `KRALJIC_VER` ⇒ 403 en las lecturas; sin `KRALJIC_GESTIONAR` ⇒ 403
  en recalcular, corregir y umbrales; módulo COMPRAS apagado ⇒ 403 `MODULO_NO_CONTRATADO`.
- Migración: la V74 corre en la base de prueba (Flyway la recrea) y ADMIN_SISTEMA tiene los dos permisos.

**Frontend (Vitest):** matriz con 4 cuadrantes y clic que filtra; corregir exige justificación; botones ocultos sin
`KRALJIC_GESTIONAR`; la etiqueta no llama a la API sin `KRALJIC_VER`; (B) ruta sugerida según `puedeEmitirse`;
"Elegir todos" salta los "bajo pedido".

**Cierre:** `./mvnw verify` (con doclint), `npm test`, `npm run api:tipos`; revisión en Docker con la demo (B: 12
meses de órdenes en `scripts/sembrar_demo.py`, con productos que caigan en los cuatro cuadrantes y en AX, AZ y CZ).
