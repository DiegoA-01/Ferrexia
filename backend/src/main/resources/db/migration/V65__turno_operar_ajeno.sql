-- Spec 048 (D29): quien tenga "Cerrar y operar turnos de otros" cierra el turno que sea y registra retiros, gastos e
-- ingresos en las cajas abiertas. Por defecto solo el Dueño (ADMIN_SISTEMA, D25); el Administrador no lo recibe y se
-- le puede dar por rol propio o como permiso suelto (spec 022). Además, el turno guarda quién lo cerró.
INSERT INTO permiso (codigo, nombre, modulo) VALUES
    ('TURNO_OPERAR_AJENO', 'Cerrar y operar turnos de otros', 'CAJA');

INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r JOIN permiso p ON (r.codigo, p.codigo) IN (
    ('ADMIN_SISTEMA', 'TURNO_OPERAR_AJENO')
)
WHERE r.empresa_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM rol_permiso x WHERE x.rol_id = r.id AND x.permiso_id = p.id);

-- Quién cerró el turno: el mismo cajero en un cierre propio, o quien lo cerró en uno ajeno. Los turnos anteriores
-- quedan en NULL (se leen como cerrados por su cajero).
ALTER TABLE turno_caja
    ADD COLUMN cerrado_por_usuario_id BIGINT NULL AFTER cerrado_en,
    ADD CONSTRAINT fk_turno_cerrado_por FOREIGN KEY (cerrado_por_usuario_id) REFERENCES usuario(id);
