# Plan 050

Rama `feature/dueno-aprueba-su-solicitud`, sacada de `develop`. Sin migración.

## Lo que hay hoy (revisado el 2026-12-01)
- `AprobacionSolicitudService.decidir`: `AccesoDenegadoException("No puede aprobar su propia solicitud ...")`.
- `SolicitudService.enviar`: si quien pide es el Dueño, la decide otra persona con el rol de la política
  (`apruebaDueno`).
- D23 ya hizo la misma excepción para la diferencia de turno del Dueño.

## Backend
1. Excepción para `ADMIN_SISTEMA` en la regla de segregación, con observación obligatoria; la aprobación guarda
   `autoaprobacion = true` (columna o marca en la auditoría).
2. `pendientes()` incluye las propias del Dueño.

## Frontend
1. Aviso en la bandeja y observación obligatoria al aprobar lo propio.

## Pruebas
- Dueño aprueba lo suyo con observación (sin ella 400); otro rol sigue con 403; auditoría.
