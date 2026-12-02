# 050 - El Dueño aprueba su propia solicitud de compra

**Estado:** Propuesta (reunión 3, 2026-12-01) · **Rama:** `feature/dueno-aprueba-su-solicitud` · **Depende de:** 033
· **Responsable:** por asignar · **Puntos de la reunión 3:** 18 · **Migración:** no · **Decisión:** D30 (tomada)

## Objetivo
Que una solicitud de compra creada por el Dueño no quede trabada esperando a otra persona.

## Problema de hoy
`AprobacionSolicitudService` rechaza siempre "No puede aprobar su propia solicitud (segregación de funciones)" y D25 dice
que nadie aprueba su propia solicitud. Si la creó el Dueño y nadie más tiene el rol aprobador, no avanza.

## Comportamiento (D30, tomada el 2026-12-01: si el Dueño hace la solicitud, la aprueba él mismo)
1. El Dueño (`ADMIN_SISTEMA`) puede aprobar su propia solicitud con observación obligatoria; queda en la auditoría como
   **autoaprobación** (igual que el turno del Dueño en D23).
2. Los demás siguen sin poder aprobar lo suyo.
3. En la bandeja del Dueño, su propia solicitud pendiente aparece con el aviso "Es tuya: al aprobarla queda como
   autoaprobación".

## Criterios de aceptación
- [ ] El Dueño aprueba su propia solicitud con observación y queda marcada como autoaprobación.
- [ ] Otro rol sigue recibiendo el 403 al aprobar lo suyo.
