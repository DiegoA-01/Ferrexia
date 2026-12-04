# Plan 058

Rama de construcción por decidir, desde `develop` actualizado. En paralelo con la 057 (no comparten tablas). La 059 depende de esta.

## Lo que hay hoy (develop d875089)
- `orden_compra_linea (producto_id, subtotal)` (V1); `proveedor_categoria` (V1); estados y borrado lógico del
  proveedor (V68); `producto.plazo_entrega_dias` y plazo de la empresa (V26); variantes `producto.agrupador_id` (V50);
  costo promedio (V36); `evaluacion_proveedor` (V1/V17).
- `reorden/service/ReabastecimientoJob` y `ReabastecimientoService` (días de seguridad), `reporte/dto/ClaseRotacion`.
- `OrdenDirectaService` (reglas de la orden por contrato), `contrato_proveedor` (V21).
- `PesosService` como precedente de versionado (cerrar vigente y crear nueva).

## Base de datos (V71)
```sql
CREATE TABLE clasificacion_producto (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id          BIGINT        NOT NULL,
    producto_id         BIGINT        NOT NULL,
    cuadrante           ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    clase_abc           CHAR(1)       NULL,
    clase_xyz           CHAR(1)       NULL,
    participacion_gasto DECIMAL(7,4)  NULL,
    puntaje_riesgo      DECIMAL(5,2)  NULL,
    origen              ENUM('CALCULADO','MANUAL','PROVISIONAL') NOT NULL,
    justificacion       VARCHAR(500)  NULL,
    usuario_id          BIGINT        NULL,
    vigente             TINYINT(1)    NOT NULL DEFAULT 1,
    calculado_en        DATETIME      NOT NULL,
    KEY ix_clasif_vigente (empresa_id, producto_id, vigente),
    FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    FOREIGN KEY (producto_id) REFERENCES producto(id)
) ENGINE=InnoDB;
ALTER TABLE empresa
    ADD COLUMN kraljic_umbral_impacto DECIMAL(5,2) NOT NULL DEFAULT 80.00,
    ADD COLUMN kraljic_umbral_riesgo  DECIMAL(5,2) NOT NULL DEFAULT 50.00,
    ADD COLUMN xyz_umbral_x DECIMAL(4,2) NOT NULL DEFAULT 0.50,
    ADD COLUMN xyz_umbral_z DECIMAL(4,2) NOT NULL DEFAULT 1.00,
    ADD COLUMN min_proveedores_cuadrante VARCHAR(30) NOT NULL DEFAULT 'E2,A3,C2,R1';
ALTER TABLE producto ADD COLUMN sin_sustituto TINYINT(1) NOT NULL DEFAULT 0;
-- permisos KRALJIC_VER, KRALJIC_GESTIONAR + rol_permiso (con ADMIN_SISTEMA); evento FUENTE_UNICA
```
Una sola tabla para Kraljic y ABC-XYZ: mismo recálculo, misma historia (en vez de `clasificacion_kraljic` de la guía).

## Backend
1. `compra/clasificacion/MotorClasificacion` (Java puro, como `MotorComparacion`): impacto, riesgo, cuadrante, ABC,
   XYZ. Probado con ejemplos a mano.
2. `ClasificacionService`: arma los datos por empresa, llama al motor, cierra la vigente y guarda; respeta MANUAL;
   corrección con justificación y auditoría; umbrales.
3. `ClasificacionJob` (`@Scheduled`, `app.compras.clasificacion-cron`), empresa por empresa y en lotes.
4. Controlador `/api/compras/clasificacion` (matriz, lista, recalcular, corregir, umbrales, proveedores en riesgo).
5. Cuadrante en las respuestas de solicitud, aprobación, adjudicación y reabastecimiento (campo de lectura).
6. Ruta sugerida: método que reutiliza las validaciones de `OrdenDirectaService` sin emitir.
7. `ReabastecimientoService`: días de seguridad según ABC-XYZ.

## Frontend
- `features/compras/kraljic` (matriz 2×2, listas, corrección, umbrales, exportar).
- Etiqueta de cuadrante en solicitud, aprobaciones, análisis y reabastecimiento; aviso de fuente única.
- "Proveedores en riesgo" en Proveedores; cronograma de compras en Reabastecimiento.
- Menú y botones con `conPermiso`; textos del glosario 052.

## Pruebas
- JUnit del motor con los casos de los criterios; manual no se pisa; proveedor borrado no cuenta; variantes (D39).
- Aislamiento entre empresas. Vitest de la matriz. Demo con 12 meses de órdenes.
