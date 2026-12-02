# Plan 048

Rama `feature/cerrar-cualquier-turno`, sacada de `develop`. Migración: la siguiente libre (permiso nuevo).

## Lo que hay hoy (revisado el 2026-12-01)
- `TurnoService.cerrar(id)` usa `abiertoDeLaSesion(turnoId)`: solo se cierra el turno propio. `TURNO_SUPERVISAR` ve y
  aprueba, pero no opera turnos ajenos.
- V47 da `TURNO_OPERAR` al Administrador (abre, mueve efectivo y cierra su turno). V64 da al Dueño todos los permisos.

## Diseño (D29)
1. Permiso `TURNO_OPERAR_AJENO` ("Cerrar y operar turnos de otros", módulo CAJA) para ADMIN_SISTEMA en la migración.
2. `TurnoService`: `cerrar` y los movimientos aceptan un turno ajeno si la sesión tiene el permiso; guardan quién lo
   hizo (`turno.cerrado_por_usuario_id`, columna nueva) y la auditoría.
3. `GET /api/turnos/abiertos` (con el permiso): turnos abiertos de la empresa con su esperado.
4. Ajustar `PermisosDeMigraciones`, el conteo de permisos y la foto de acceso de la 022.

## Pruebas
- Cerrar y mover sobre turno ajeno con y sin permiso; "cerrado por"; el permiso dado como suelto funciona; fuga entre
  empresas.
