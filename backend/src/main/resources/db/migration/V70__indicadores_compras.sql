-- Spec 057: indicadores de compras, metas y alertas de entrega (guía de compras estratégicas, reunión 4).
-- 1) Metas por indicador y empresa, con vigencia: cambiar una meta cierra la anterior (como los pesos).
--    Sin fila vigente vale la meta inicial del código (IndicadorCompras).
CREATE TABLE meta_compras (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id    BIGINT        NOT NULL,
    indicador     VARCHAR(40)   NOT NULL,
    valor_meta    DECIMAL(9,2)  NOT NULL,
    vigente_desde DATETIME      NOT NULL,
    vigente_hasta DATETIME      NULL,
    usuario_id    BIGINT        NOT NULL,
    KEY ix_meta_compras_vigente (empresa_id, indicador, vigente_hasta),
    CONSTRAINT fk_meta_compras_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id),
    CONSTRAINT fk_meta_compras_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT chk_meta_compras_valor CHECK (valor_meta >= 0)
) ENGINE=InnoDB;

-- 2) Entregas atrasadas: la fecha esperada que ya se avisó, para avisar una sola vez por orden y fecha.
ALTER TABLE orden_compra ADD COLUMN atraso_avisado_para DATE NULL;

-- 3) Permisos: ver los indicadores y cambiar sus metas. Toda migración que crea un permiso se lo da al Dueño (V64).
INSERT INTO permiso (codigo, nombre, modulo) VALUES
    ('INDICADOR_COMPRAS_VER', 'Ver los indicadores de compras', 'REPORTES'),
    ('META_COMPRAS_GESTIONAR', 'Cambiar las metas de los indicadores de compras', 'REPORTES');

INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r JOIN permiso p ON (r.codigo, p.codigo) IN (
    ('ADMIN_SISTEMA', 'INDICADOR_COMPRAS_VER'),
    ('ADMIN_SISTEMA', 'META_COMPRAS_GESTIONAR'),
    ('ADMINISTRADOR', 'INDICADOR_COMPRAS_VER'),
    ('ADMINISTRADOR', 'META_COMPRAS_GESTIONAR'),
    ('ADMIN_COMPRAS', 'INDICADOR_COMPRAS_VER'),
    ('ADMIN_COMPRAS', 'META_COMPRAS_GESTIONAR'),
    ('AUDITOR', 'INDICADOR_COMPRAS_VER')
)
WHERE r.empresa_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM rol_permiso x WHERE x.rol_id = r.id AND x.permiso_id = p.id);

-- 4) Eventos nuevos y sus canales para las empresas que ya existen (un evento sin fila cuenta como activo).
INSERT INTO config_notificacion (empresa_id, evento, canal, activo)
SELECT e.id, v.evento, v.canal, 1
FROM empresa e
JOIN (SELECT 'ENTREGA_ATRASADA' AS evento, 'INTERNA' AS canal
      UNION ALL SELECT 'ENTREGA_ATRASADA', 'EMAIL'
      UNION ALL SELECT 'INDICADOR_EN_ROJO', 'INTERNA'
      UNION ALL SELECT 'INDICADOR_EN_ROJO', 'EMAIL') v;
