-- D25: el Dueño (ADMIN_SISTEMA) tiene todos los permisos del catálogo. El Administrador solo suma PRODUCTO_GESTIONAR
-- (crear y editar productos, también por Excel). Se excluye PORTAL_PROVEEDOR: es del portal del proveedor (retirado
-- en la spec 031) y no corresponde a un usuario interno. No crea permisos nuevos. Toda migración que cree un permiso
-- debe dárselo también a ADMIN_SISTEMA.
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r JOIN permiso p ON (r.codigo, p.codigo) IN (
    ('ADMINISTRADOR', 'PRODUCTO_GESTIONAR')
)
WHERE r.empresa_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM rol_permiso x WHERE x.rol_id = r.id AND x.permiso_id = p.id);

INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r CROSS JOIN permiso p
WHERE r.codigo = 'ADMIN_SISTEMA' AND r.empresa_id IS NULL
  AND p.codigo <> 'PORTAL_PROVEEDOR'
  AND NOT EXISTS (SELECT 1 FROM rol_permiso x WHERE x.rol_id = r.id AND x.permiso_id = p.id);
