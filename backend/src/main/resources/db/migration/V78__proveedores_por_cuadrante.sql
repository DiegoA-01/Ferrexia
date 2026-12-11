-- Spec 059: proveedores por cuadrante. Pesos para calificar proveedores, puntaje minimo, periodos, plan de mejora,
-- proveedores en observacion, revisiones, precios internos de la RFQ y checklist de negociacion.
-- Toda tabla nueva lleva empresa_id (aislamiento por empresa).

-- 1. Pesos para calificar proveedores (D60 = a). Una version activa por (empresa, cuadrante).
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
    usuario_id    BIGINT NULL,
    UNIQUE KEY uq_pesos_calif_activa (empresa_id, cuadrante, activo_unico),
    CONSTRAINT chk_pesos_calif_rango CHECK (puntualidad BETWEEN 0 AND 100 AND cantidad BETWEEN 0 AND 100
        AND calidad BETWEEN 0 AND 100 AND precio BETWEEN 0 AND 100 AND respuesta BETWEEN 0 AND 100
        AND incidencias BETWEEN 0 AND 100),
    CONSTRAINT chk_pesos_calif_suma CHECK (puntualidad + cantidad + calidad + precio + respuesta + incidencias = 100),
    CONSTRAINT fk_pesos_calif_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_pesos_calif_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id)
) ENGINE=InnoDB;

INSERT INTO pesos_calificacion_proveedor (empresa_id, cuadrante, puntualidad, cantidad, calidad, precio, respuesta, incidencias)
SELECT e.id, v.c, v.pu, v.ca, v.cl, v.pr, v.re, v.inc FROM empresa e CROSS JOIN (
    SELECT 'ESTRATEGICO' c, 25 pu, 15 ca, 25 cl, 10 pr, 15 re, 10 inc
    UNION ALL SELECT 'CUELLO_BOTELLA', 30, 25, 20, 5, 10, 10
    UNION ALL SELECT 'APALANCADO', 15, 15, 15, 35, 10, 10
    UNION ALL SELECT 'RUTINARIO', 20, 20, 10, 20, 15, 15) v;

-- 2. Puntaje minimo (D61 = a).
ALTER TABLE empresa ADD COLUMN puntaje_minimo_proveedor DECIMAL(5,2) NOT NULL DEFAULT 70.00,
    ADD CONSTRAINT chk_empresa_puntaje_minimo CHECK (puntaje_minimo_proveedor BETWEEN 0 AND 100);

-- 3. Evaluacion: cuadrante, version de pesos y regla con que se calculo (1 = promedio simple anterior a la 059).
ALTER TABLE evaluacion_proveedor
    ADD COLUMN cuadrante ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    ADD COLUMN pesos_calificacion_id BIGINT NULL,
    ADD COLUMN version_calculo TINYINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_evaluacion_pesos_calif FOREIGN KEY (pesos_calificacion_id) REFERENCES pesos_calificacion_proveedor(id),
    ADD KEY ix_evaluacion_periodo (empresa_id, proveedor_id, version_calculo, creado_en);

-- 4. Proveedor: marca "en observacion" (D43 = a) y percepcion.
ALTER TABLE proveedor
    ADD COLUMN en_observacion_desde  DATETIME NULL,
    ADD COLUMN en_observacion_motivo VARCHAR(300) NULL,
    ADD COLUMN percepcion ENUM('NUCLEO','DESARROLLO','EXPLOTAR','MOLESTIA') NULL;

-- 5. Puntaje de cada proveedor por periodo (D62 = a: mes calendario). Idempotencia del job.
CREATE TABLE periodo_proveedor (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id   BIGINT NOT NULL,
    proveedor_id BIGINT NOT NULL,
    periodo      DATE NOT NULL,
    puntaje      DECIMAL(5,2) NOT NULL,
    evaluaciones INT NOT NULL,
    minimo       DECIMAL(5,2) NOT NULL,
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
    periodo_proveedor_id   BIGINT NULL,
    hallazgo               VARCHAR(1000) NOT NULL,
    a_mejorar              VARCHAR(300) NULL,
    accion                 VARCHAR(1000) NULL,
    responsable_usuario_id BIGINT NULL,
    fecha_compromiso       DATE NULL,
    estado                 ENUM('ABIERTO','EN_CURSO','CUMPLIDO','INCUMPLIDO') NOT NULL DEFAULT 'ABIERTO',
    abierto_unico          TINYINT GENERATED ALWAYS AS (IF(estado IN ('ABIERTO','EN_CURSO'), 1, NULL)) STORED,
    aviso_proveedor_id     BIGINT NULL,
    comunicado_en          DATETIME NULL,
    observacion_cierre     VARCHAR(500) NULL,
    creado_en              DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    creado_por_usuario_id  BIGINT NULL,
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

-- 7. Revisiones del calendario de evaluaciones (con la percepcion si aplica).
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

-- 8. Precios internos por linea de RFQ (nunca publicos).
ALTER TABLE rfq_linea ADD COLUMN precio_objetivo DECIMAL(18,4) NULL, ADD COLUMN precio_maximo DECIMAL(18,4) NULL,
    ADD CONSTRAINT chk_rfq_linea_precios CHECK ((precio_objetivo IS NULL OR precio_objetivo > 0)
        AND (precio_maximo IS NULL OR precio_maximo > 0)
        AND (precio_objetivo IS NULL OR precio_maximo IS NULL OR precio_objetivo <= precio_maximo));

-- 9. Autorizacion para invitar a un proveedor en observacion (rfq_proveedor hereda la empresa de su RFQ).
ALTER TABLE rfq_proveedor ADD COLUMN justificacion_observacion VARCHAR(500) NULL,
    ADD COLUMN autorizado_por_usuario_id BIGINT NULL,
    ADD CONSTRAINT fk_rfq_prov_autorizo FOREIGN KEY (autorizado_por_usuario_id) REFERENCES usuario(id);

-- 10. Plantilla del checklist de negociacion (cuadrante NULL = item general) y su siembra.
CREATE TABLE checklist_negociacion (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id BIGINT NOT NULL,
    cuadrante  ENUM('ESTRATEGICO','APALANCADO','CUELLO_BOTELLA','RUTINARIO') NULL,
    item       VARCHAR(200) NOT NULL,
    orden      INT NOT NULL,
    KEY ix_checklist_neg (empresa_id, cuadrante, orden),
    CONSTRAINT fk_checklist_neg_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id)
) ENGINE=InnoDB;

INSERT INTO checklist_negociacion (empresa_id, cuadrante, item, orden)
SELECT e.id, v.c, v.i, v.o FROM empresa e CROSS JOIN (
    SELECT NULL c, 'Revisar el último precio pagado y el precio pactado vigente' i, 1 o
    UNION ALL SELECT NULL, 'Fijar el precio objetivo y el máximo antes de abrir', 2
    UNION ALL SELECT 'ESTRATEGICO', 'Revisar el contrato vigente y su vencimiento', 3
    UNION ALL SELECT 'ESTRATEGICO', 'Proponer un acuerdo de largo plazo', 4
    UNION ALL SELECT 'CUELLO_BOTELLA', 'Confirmar por escrito el plazo de entrega', 5
    UNION ALL SELECT 'CUELLO_BOTELLA', 'Tener identificado un proveedor alterno', 6
    UNION ALL SELECT 'APALANCADO', 'Invitar al menos tres proveedores', 7
    UNION ALL SELECT 'APALANCADO', 'Pedir descuento por volumen', 8
    UNION ALL SELECT 'RUTINARIO', 'Agrupar con otras compras', 9
    UNION ALL SELECT 'RUTINARIO', 'Considerar la reorden automática', 10) v;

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

-- 12. Permisos (D25: tambien ADMIN_SISTEMA), igual que la V74.
INSERT INTO permiso (codigo, nombre, modulo) VALUES
    ('PESOS_PROVEEDOR_GESTIONAR', 'Cambiar los pesos para calificar proveedores, el puntaje mínimo y el checklist de negociación', 'PROVEEDORES'),
    ('PLAN_MEJORA_GESTIONAR', 'Gestionar planes de mejora, revisiones y la marca en observación de proveedores', 'PROVEEDORES'),
    ('PROVEEDOR_OBSERVACION_AUTORIZAR', 'Invitar a una RFQ a un proveedor en observación', 'PROVEEDORES');
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r JOIN permiso p ON (r.codigo, p.codigo) IN (
    ('ADMIN_SISTEMA', 'PESOS_PROVEEDOR_GESTIONAR'), ('ADMIN_SISTEMA', 'PLAN_MEJORA_GESTIONAR'),
    ('ADMIN_SISTEMA', 'PROVEEDOR_OBSERVACION_AUTORIZAR'),
    ('ADMINISTRADOR', 'PESOS_PROVEEDOR_GESTIONAR'), ('ADMINISTRADOR', 'PLAN_MEJORA_GESTIONAR'),
    ('ADMINISTRADOR', 'PROVEEDOR_OBSERVACION_AUTORIZAR'),
    ('ADMIN_COMPRAS', 'PESOS_PROVEEDOR_GESTIONAR'), ('ADMIN_COMPRAS', 'PLAN_MEJORA_GESTIONAR'),
    ('ADMIN_COMPRAS', 'PROVEEDOR_OBSERVACION_AUTORIZAR')
)
WHERE r.empresa_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM rol_permiso x WHERE x.rol_id = r.id AND x.permiso_id = p.id);

-- 13. Eventos para las empresas existentes (sin fila cuenta como activo; se siembran como la V74).
INSERT INTO config_notificacion (empresa_id, evento, canal, activo)
SELECT e.id, v.evento, v.canal, 1 FROM empresa e
JOIN (SELECT 'PLAN_MEJORA_ABIERTO' AS evento, 'INTERNA' AS canal UNION ALL SELECT 'PLAN_MEJORA_ABIERTO', 'EMAIL'
      UNION ALL SELECT 'PROVEEDOR_EN_OBSERVACION', 'INTERNA' UNION ALL SELECT 'PROVEEDOR_EN_OBSERVACION', 'EMAIL'
      UNION ALL SELECT 'PLAN_MEJORA_COMUNICADO', 'EMAIL') v;
