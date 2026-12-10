-- Spec 062: perfil comercial de la empresa (logo, teléfonos, horarios y pie del tiquete).
ALTER TABLE empresa
    ADD COLUMN logo_clave          VARCHAR(500) NULL,
    ADD COLUMN logo_mime           VARCHAR(40)  NULL,
    ADD COLUMN telefono_principal  VARCHAR(20)  NULL,
    ADD COLUMN telefono_secundario VARCHAR(20)  NULL,
    ADD COLUMN horario_atencion    VARCHAR(250) NULL,
    ADD COLUMN pie_factura         VARCHAR(500) NULL;
