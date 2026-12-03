-- Spec 046 (D28): borrado lógico de productos y proveedores. Lo eliminado conserva su fila (y su historial) pero
-- deja libres su código, código de barras y NIT: los únicos pasan a columnas generadas que valen NULL al eliminar
-- (en MySQL los NULL no chocan en un UNIQUE).

ALTER TABLE producto
    ADD COLUMN eliminado_en  DATETIME NULL,
    ADD COLUMN eliminado_por BIGINT   NULL,
    ADD CONSTRAINT fk_producto_eliminado_por FOREIGN KEY (eliminado_por) REFERENCES usuario(id),
    ADD COLUMN codigo_vigente VARCHAR(50) GENERATED ALWAYS AS (IF(eliminado_en IS NULL, codigo, NULL)) STORED,
    ADD COLUMN codigo_barras_vigente VARCHAR(50)
        GENERATED ALWAYS AS (IF(eliminado_en IS NULL, codigo_barras, NULL)) STORED;

ALTER TABLE producto
    DROP INDEX uq_producto_empresa_codigo,
    DROP INDEX uq_producto_codigo_barras,
    ADD UNIQUE KEY uq_producto_empresa_codigo_vigente (empresa_id, codigo_vigente),
    ADD UNIQUE KEY uq_producto_codigo_barras_vigente (empresa_id, codigo_barras_vigente);

ALTER TABLE proveedor
    ADD COLUMN eliminado_en  DATETIME NULL,
    ADD COLUMN eliminado_por BIGINT   NULL,
    ADD CONSTRAINT fk_proveedor_eliminado_por FOREIGN KEY (eliminado_por) REFERENCES usuario(id),
    ADD COLUMN nit_vigente VARCHAR(30) GENERATED ALWAYS AS (IF(eliminado_en IS NULL, nit, NULL)) STORED;

ALTER TABLE proveedor
    DROP INDEX uq_proveedor_empresa_nit,
    ADD UNIQUE KEY uq_proveedor_empresa_nit_vigente (empresa_id, nit_vigente);
