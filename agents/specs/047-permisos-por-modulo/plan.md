# Plan 047

Rama `feature/permisos-por-modulo`, sacada de `develop`. Sin migración ni cambios en el backend.

## Lo que hay hoy (revisado el 2026-12-01)
- `features/usuarios/roles.ts` agrupa los permisos por `modulo` (`grupos()`); la ventana de permisos por persona está en
  `usuarios.ts` (PR #50: interruptores en ventana flotante).
- El backend recibe la lista completa (`PUT /api/roles/{id}`, `PUT /api/usuarios/{id}/permisos`).

## Frontend
1. Interruptor "Todos" por grupo con estado intermedio (`aria-checked="mixed"`).
2. En permisos por persona, "Todos" pone el ajuste de cada permiso del grupo en conceder o quitar respecto al rol.

## Pruebas
- Marcar y desmarcar un grupo; estado intermedio; el envío lleva la lista correcta en roles y por persona.
