-- Spec 045, segunda parte (D45): comprar y recibir por presentación. La cantidad sigue en la unidad del producto;
-- la línea guarda una foto de la presentación (nombre y unidades que traía) para mostrar "2 Caja de 100" y convertir
-- lo que se cuenta en cajas al recibir. Cambiar la presentación después no cambia los documentos (D47).
ALTER TABLE solicitud_compra_linea
    ADD COLUMN presentacion_id       BIGINT        NULL,
    ADD COLUMN presentacion_nombre   VARCHAR(60)   NULL,
    ADD COLUMN presentacion_unidades DECIMAL(18,4) NULL,
    ADD CONSTRAINT fk_scl_presentacion FOREIGN KEY (presentacion_id) REFERENCES producto_presentacion(id),
    ADD CONSTRAINT chk_scl_presentacion CHECK ((presentacion_nombre IS NULL) = (presentacion_unidades IS NULL)
        AND (presentacion_unidades IS NULL OR presentacion_unidades > 0));

ALTER TABLE rfq_linea
    ADD COLUMN presentacion_id       BIGINT        NULL,
    ADD COLUMN presentacion_nombre   VARCHAR(60)   NULL,
    ADD COLUMN presentacion_unidades DECIMAL(18,4) NULL,
    ADD CONSTRAINT fk_rfql_presentacion FOREIGN KEY (presentacion_id) REFERENCES producto_presentacion(id),
    ADD CONSTRAINT chk_rfql_presentacion CHECK ((presentacion_nombre IS NULL) = (presentacion_unidades IS NULL)
        AND (presentacion_unidades IS NULL OR presentacion_unidades > 0));

ALTER TABLE orden_compra_linea
    ADD COLUMN presentacion_id       BIGINT        NULL,
    ADD COLUMN presentacion_nombre   VARCHAR(60)   NULL,
    ADD COLUMN presentacion_unidades DECIMAL(18,4) NULL,
    ADD CONSTRAINT fk_ocl_presentacion FOREIGN KEY (presentacion_id) REFERENCES producto_presentacion(id),
    ADD CONSTRAINT chk_ocl_presentacion CHECK ((presentacion_nombre IS NULL) = (presentacion_unidades IS NULL)
        AND (presentacion_unidades IS NULL OR presentacion_unidades > 0));
