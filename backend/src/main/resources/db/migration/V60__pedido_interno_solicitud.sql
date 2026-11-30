-- Spec 038: un pedido interno puede quedar ligado a la solicitud de compra que compras creó desde él.
-- La solicitud es de la misma empresa (lo valida el servicio). NULL = sin solicitud ligada.
ALTER TABLE pedido_interno
    ADD COLUMN solicitud_compra_id BIGINT NULL AFTER atendido_en,
    ADD INDEX idx_pedido_interno_solicitud (empresa_id, solicitud_compra_id),
    ADD CONSTRAINT fk_pedido_interno_solicitud FOREIGN KEY (solicitud_compra_id) REFERENCES solicitud_compra(id);
