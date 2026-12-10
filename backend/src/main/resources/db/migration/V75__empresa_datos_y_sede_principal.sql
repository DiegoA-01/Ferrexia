-- Spec 060: datos de contacto de la empresa, subdominio, NIT compartido entre sedes del grupo, sede principal y
-- fechas de la suscripción.
ALTER TABLE empresa
    ADD COLUMN nombre_comercial  VARCHAR(150) NULL AFTER razon_social,
    ADD COLUMN correo_empresa    VARCHAR(150) NULL,
    ADD COLUMN telefono_admin    VARCHAR(20)  NULL,
    ADD COLUMN correo_emergencia VARCHAR(150) NULL,
    ADD COLUMN subdominio        VARCHAR(63)  NULL,
    ADD UNIQUE KEY uq_empresa_subdominio (subdominio);

UPDATE empresa SET nombre_comercial = LEFT(razon_social, 150);
ALTER TABLE empresa MODIFY nombre_comercial VARCHAR(150) NOT NULL;

-- D54 = c: cada sede es una empresa del grupo y las sedes de un mismo negocio comparten NIT. La base deja de exigir
-- NIT único (el índice implícito de V1 se llama nit); Java lo exige salvo entre empresas del mismo grupo (spec 060).
ALTER TABLE empresa DROP INDEX nit, ADD INDEX idx_empresa_nit (nit);

-- Toda empresa tiene al menos una sede física (antes el alta no creaba ninguna y el admin la creaba a mano).
INSERT INTO sede (empresa_id, nombre, direccion, activo)
SELECT e.id, 'Sede principal', e.direccion_principal, 1 FROM empresa e
WHERE NOT EXISTS (SELECT 1 FROM sede s WHERE s.empresa_id = e.id);

-- Fechas de la suscripción (la 061 las usa para el vencimiento). NULL en las que ya existían: no entran al ciclo de
-- vencimiento hasta que la consola les registre un pago o les fije un vencimiento (061).
ALTER TABLE suscripcion
    ADD COLUMN inicio_periodo DATE     NULL,
    ADD COLUMN dias_prueba    SMALLINT NULL,
    ADD COLUMN vence_en       DATE     NULL,
    ADD CONSTRAINT chk_suscripcion_dias_prueba CHECK (dias_prueba IS NULL OR dias_prueba BETWEEN 1 AND 90),
    ADD INDEX idx_suscripcion_vence (vence_en);

-- D54: el administrador ya no crea ni activa sedes; el permiso queda para editar la suya.
UPDATE permiso SET nombre = 'Editar sede (nombre, dirección y mapa)' WHERE codigo = 'SEDE_GESTIONAR';
