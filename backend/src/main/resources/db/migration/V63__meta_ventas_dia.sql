-- Spec agents/specs/040-tablero-nuevo: meta de ventas diaria de la empresa (opcional). La pone el Dueño en
-- Gestión › Configuración; sin meta el tablero compara con el promedio diario de los últimos 30 días.
ALTER TABLE empresa
    ADD COLUMN meta_ventas_dia DECIMAL(18,2) NULL,
    ADD CONSTRAINT chk_empresa_meta_ventas_dia CHECK (meta_ventas_dia IS NULL OR meta_ventas_dia > 0);
