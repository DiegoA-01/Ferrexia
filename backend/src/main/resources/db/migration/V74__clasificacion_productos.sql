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
