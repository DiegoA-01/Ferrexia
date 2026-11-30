-- Spec 039: un pedido interno lleva varios productos. Cada línea es un producto del catálogo o una descripción libre,
-- con su cantidad. La línea hereda la empresa del pedido (tabla hija); si se borra el pedido se borran sus líneas.
CREATE TABLE pedido_interno_linea (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    pedido_interno_id BIGINT        NOT NULL,
    producto_id       BIGINT        NULL,
    descripcion       VARCHAR(300)  NULL,
    cantidad          DECIMAL(18,4) NULL,
    orden             INT           NOT NULL DEFAULT 0,
    -- un mismo producto del catálogo no se repite en el pedido (con NULL, MySQL permite varias descripciones)
    UNIQUE KEY uq_pedido_interno_linea_producto (pedido_interno_id, producto_id),
    INDEX idx_pedido_interno_linea_producto (producto_id),
    CONSTRAINT chk_pedido_interno_linea_que CHECK (producto_id IS NOT NULL OR descripcion IS NOT NULL),
    CONSTRAINT chk_pedido_interno_linea_cantidad CHECK (cantidad IS NULL OR cantidad > 0),
    CONSTRAINT fk_pedido_interno_linea_pedido FOREIGN KEY (pedido_interno_id) REFERENCES pedido_interno(id) ON DELETE CASCADE,
    CONSTRAINT fk_pedido_interno_linea_producto FOREIGN KEY (producto_id) REFERENCES producto(id)
) ENGINE=InnoDB;

-- Cada pedido existente pasa a ser un pedido de una línea, sin perder nada.
INSERT INTO pedido_interno_linea (pedido_interno_id, producto_id, descripcion, cantidad, orden)
SELECT id, producto_id, descripcion, cantidad, 0 FROM pedido_interno;

-- Las columnas del pedido ya no se usan: se dejan en NULL (no se borran, para poder volver atrás) y se quita el CHECK
-- que obligaba a tener producto o descripción en el pedido (V28).
ALTER TABLE pedido_interno DROP CHECK chk_pedido_interno_que;
UPDATE pedido_interno SET producto_id = NULL, descripcion = NULL, cantidad = NULL;
