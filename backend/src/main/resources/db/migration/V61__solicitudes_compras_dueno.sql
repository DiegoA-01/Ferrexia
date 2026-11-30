-- Spec 038: compras y el Dueño crean, editan, envían y cancelan solicitudes de compra (por ejemplo desde un pedido
-- interno). Antes solo el SOLICITANTE tenía SOLICITUD_GESTIONAR. No crea permisos nuevos; el Administrador hereda del
-- Dueño. La autoaprobación sigue prohibida en AprobacionSolicitudService.
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r JOIN permiso p ON (r.codigo, p.codigo) IN (
    ('ADMIN_SISTEMA', 'SOLICITUD_GESTIONAR'),
    ('ADMINISTRADOR', 'SOLICITUD_GESTIONAR'),
    ('ADMIN_COMPRAS', 'SOLICITUD_GESTIONAR'),
    ('COMPRADOR', 'SOLICITUD_GESTIONAR'),
    ('ADMIN_SISTEMA', 'SOLICITUD_CANCELAR'),
    ('ADMINISTRADOR', 'SOLICITUD_CANCELAR'),
    ('COMPRADOR', 'SOLICITUD_CANCELAR')
)
WHERE r.empresa_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM rol_permiso x WHERE x.rol_id = r.id AND x.permiso_id = p.id);
