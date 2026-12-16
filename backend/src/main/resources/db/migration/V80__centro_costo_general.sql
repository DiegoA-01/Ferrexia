-- Spec 063: centro de costo "General" (GEN) en cada empresa, protegido (D63 = a), y asignado a quien puede
-- hacer solicitudes de compra y no tiene centro (D65 = a).
ALTER TABLE centro_costo
    ADD COLUMN sistema TINYINT(1) NOT NULL DEFAULT 0
        COMMENT 'Centro General de la empresa: no se desactiva ni cambia su código (spec 063)';

-- D64 = a: si la empresa ya tenía un centro GEN, ese es su General (se reactiva y conserva su nombre).
UPDATE centro_costo SET sistema = 1, activo = 1 WHERE codigo = 'GEN';

-- Las demás empresas reciben uno nuevo.
INSERT INTO centro_costo (empresa_id, codigo, nombre, activo, sistema)
SELECT e.id, 'GEN', 'General', 1, 1
FROM empresa e
WHERE NOT EXISTS (SELECT 1 FROM centro_costo c WHERE c.empresa_id = e.id AND c.codigo = 'GEN');

-- Usuarios internos sin centro que pueden solicitar: permiso sumado a mano, o por un rol y no quitado a mano.
UPDATE usuario u
JOIN centro_costo g ON g.empresa_id = u.empresa_id AND g.sistema = 1
SET u.centro_costo_id = g.id
WHERE u.centro_costo_id IS NULL
  AND u.proveedor_id IS NULL
  AND (
        EXISTS (SELECT 1 FROM usuario_permiso up JOIN permiso p ON p.id = up.permiso_id
                WHERE up.usuario_id = u.id AND up.empresa_id = u.empresa_id
                  AND p.codigo = 'SOLICITUD_GESTIONAR' AND up.concedido = 1)
     OR (    EXISTS (SELECT 1 FROM usuario_rol ur
                     JOIN rol_permiso rp ON rp.rol_id = ur.rol_id
                     JOIN permiso p ON p.id = rp.permiso_id
                     WHERE ur.usuario_id = u.id AND p.codigo = 'SOLICITUD_GESTIONAR')
         AND NOT EXISTS (SELECT 1 FROM usuario_permiso up JOIN permiso p ON p.id = up.permiso_id
                         WHERE up.usuario_id = u.id AND up.empresa_id = u.empresa_id
                           AND p.codigo = 'SOLICITUD_GESTIONAR' AND up.concedido = 0))
  );
