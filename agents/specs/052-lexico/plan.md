# Plan 052

Rama `fix/lexico-indicadores`, sacada de `develop`. Sin migración.

## Lo que hay hoy (revisado el 2026-12-01)
- Títulos coloquiales en `features/tablero/tablero.html` (los de la tabla de la spec), `features/caja/caja.html`,
  `features/reportes/reportes.html` y `features/ventas/reportes-ventas.html`.
- Exportaciones a Excel y PDF y correos de reportes en `backend/.../exportacion` e `informe` (revisar sus encabezados).

## Pasos
1. Aprobar la tabla de títulos y escribir `agents/glosario.md`.
2. Buscar cada término de la columna "Hoy" en frontend y backend (plantillas, componentes, exportaciones, PDF, correos)
   y cambiarlo.
3. Ajustar las pruebas que comparan esos textos (por ejemplo `tablero.spec.ts`).

## Pruebas
- Las pruebas de pantalla y de exportación se actualizan con los títulos nuevos; búsqueda final de los términos viejos
  sin resultados.
