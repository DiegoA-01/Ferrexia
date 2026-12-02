# Tasks 048

- [x] T1: D29 tomada (2026-12-01): cualquier turno con el permiso; por defecto solo el Dueño
- [x] T2: Reservar la migración (V65): `TURNO_OPERAR_AJENO` y `turno.cerrado_por_usuario_id`
- [x] T3: Turnos abiertos de la empresa para quien tiene el permiso; pruebas
- [x] T4: Movimientos sobre turnos ajenos con el permiso; pruebas
- [x] T5: Cerrar turno ajeno con conteo y "cerrado por"; pruebas
- [x] T6: Pantalla de Caja con las cajas abiertas y sus acciones; aviso en el historial del cajero; pruebas
- [x] T7: Pruebas de fuga y ajuste de la foto de acceso
- [x] T8: `./mvnw verify`, `npm test`, revisión en Docker y actualizar el índice (revisada en Docker el 2026-12-02)

Revisión en Docker (2026-12-02): el Dueño registró un retiro y cerró el turno abierto de yehiron desde "Cajas abiertas";
"cerrado por Dueño Ferretería" en Turnos y auditoría con `turnoAjeno=true`. Sin probar en pantalla: el aviso en Mi turno
del cajero (no había clave de la cuenta del cajero) y la vista angosta, donde "· cerrado por" queda separado del nombre.
