-- Spec 051 (D31): registro de los avisos que se le envían a cada proveedor (invitación, RFQ cancelada, cotización
-- seleccionada o no, orden emitida, actualizada, cancelada o enviada en PDF). Los proveedores no tienen cuenta desde la
-- spec 031: el aviso sale a su correo de contacto y, si no tiene, queda aquí con el texto para copiarlo a WhatsApp.
-- Nunca se guarda el enlace para cotizar (es una credencial de un solo uso).
CREATE TABLE aviso_proveedor (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id   BIGINT        NOT NULL,
    proveedor_id BIGINT        NOT NULL,
    rfq_id       BIGINT        NULL,
    orden_id     BIGINT        NULL,
    evento       VARCHAR(80)   NOT NULL,
    medio        ENUM('EMAIL', 'SIN_CORREO', 'CORREO_DESACTIVADO') NOT NULL,
    destino      VARCHAR(150)  NULL,
    asunto       VARCHAR(200)  NOT NULL,
    mensaje      VARCHAR(1000) NOT NULL,
    creado_en    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_aviso_proveedor_rfq (empresa_id, rfq_id),
    KEY ix_aviso_proveedor_orden (empresa_id, orden_id),
    CONSTRAINT fk_aviso_proveedor_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_aviso_proveedor_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedor(id),
    CONSTRAINT fk_aviso_proveedor_rfq FOREIGN KEY (rfq_id) REFERENCES rfq(id),
    CONSTRAINT fk_aviso_proveedor_orden FOREIGN KEY (orden_id) REFERENCES orden_compra(id)
) ENGINE=InnoDB;
