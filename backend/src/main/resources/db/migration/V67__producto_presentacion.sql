-- Spec 045 (D27): presentaciones por producto. Cada producto dice cuántas unidades suyas trae su caja, bolsa, paquete
-- o rollo (Tornillo 1" → Caja de 50), con código de barras propio y precio propio opcional. El stock sigue en la unidad
-- del producto; vender una presentación descuenta su cantidad. Las unidades comunes (UND, KG, M…) no cambian.
-- (La V66 la tomó la spec 051 en su rama.)
CREATE TABLE producto_presentacion (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id     BIGINT        NOT NULL,
    producto_id    BIGINT        NOT NULL,
    nombre         VARCHAR(60)   NOT NULL,
    cantidad       DECIMAL(18,4) NOT NULL,
    codigo_barras  VARCHAR(60)   NULL,
    precio_venta   DECIMAL(18,2) NULL,
    activo         TINYINT(1)    NOT NULL DEFAULT 1,
    creado_en      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_presentacion_nombre (empresa_id, producto_id, nombre),
    UNIQUE KEY uq_presentacion_codigo_barras (empresa_id, codigo_barras),
    KEY ix_presentacion_producto (empresa_id, producto_id),
    CONSTRAINT chk_presentacion_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_presentacion_precio CHECK (precio_venta IS NULL OR precio_venta > 0),
    CONSTRAINT fk_presentacion_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_presentacion_producto FOREIGN KEY (producto_id) REFERENCES producto(id)
) ENGINE=InnoDB;

-- La línea de venta y la del pedido de venta recuerdan la presentación en que se vendió
ALTER TABLE venta_linea ADD COLUMN presentacion_id BIGINT NULL,
    ADD CONSTRAINT fk_venta_linea_presentacion FOREIGN KEY (presentacion_id) REFERENCES producto_presentacion(id);
ALTER TABLE pedido_venta_linea ADD COLUMN presentacion_id BIGINT NULL,
    ADD CONSTRAINT fk_pedido_venta_linea_presentacion FOREIGN KEY (presentacion_id) REFERENCES producto_presentacion(id);
