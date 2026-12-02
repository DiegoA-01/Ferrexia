# 048 - Cerrar cualquier turno con permiso y operar cajas abiertas

**Estado:** Propuesta (reunión 3, 2026-12-01) · **Rama:** `feature/cerrar-cualquier-turno` · **Depende de:** 003, 021,
023, 025 · **Responsable:** por asignar · **Puntos de la reunión 3:** 10 · **Migración:** sí (permiso nuevo)
· **Decisión:** D29 (tomada)

## Objetivo
Que quien tenga el permiso pueda cerrar el turno que sea (no solo el suyo) y atender las cajas que están abiertas.

## Decisión (D29, 2026-12-01)
Se puede cerrar **cualquier turno** si se tiene el permiso nuevo **"Cerrar y operar turnos de otros"**. Por defecto lo
tiene el Dueño (que tiene todos, D25); el Administrador **no** lo tiene por defecto, y el Dueño se lo puede dar a quien
quiera (por rol propio o permiso suelto, spec 022). Cerrar el propio turno sigue igual que hoy.

## Comportamiento
1. **Cajas abiertas:** en Caja, quien tiene el permiso ve todas las cajas con turno abierto (caja, cajero, desde cuándo,
   efectivo esperado) y puede registrar retiros, gastos e ingresos en ellas; el movimiento queda a su nombre sobre ese
   turno.
2. **Cerrar el turno de otro:** cierra contando el efectivo por denominación, igual que el cierre normal. El turno queda
   "cerrado por <persona>" y, si hay diferencia, se aprueba con las reglas de hoy (D23 sigue siendo solo para el turno
   propio del Dueño).
3. **Sin el permiso:** no aparece la opción y el servidor responde 403 si se intenta.
4. **Aviso al cajero:** en su historial ve que su turno lo cerró otra persona.
5. Todo queda en la auditoría.

## Criterios de aceptación
- [ ] Con el permiso se cierra el turno abierto de otra persona contando el efectivo, y queda "cerrado por".
- [ ] Con el permiso se registra un retiro en el turno de otra persona.
- [ ] Sin el permiso (por ejemplo el Administrador por defecto) no se puede cerrar un turno ajeno.
- [ ] El permiso se puede dar a otra persona desde Usuarios.
