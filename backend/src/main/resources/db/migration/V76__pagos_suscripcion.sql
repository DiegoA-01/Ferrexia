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
