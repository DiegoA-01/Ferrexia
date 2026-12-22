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
