# Plan 041

Rama `feature/riel-y-barra`, sacada de `develop` después de mezclar la 040 (o en paralelo si no tocan los mismos
archivos: la 040 toca `features/tablero/` y la configuración; la 041 solo `layout/shell/` y `styles.scss`). Sin migración.

## Lo que hay hoy (revisado el 2026-12-01)
- `frontend/src/app/layout/shell/shell.html` (187 líneas), `shell.scss` (169), `shell.ts` (289), `shell.spec.ts`:
  `aside.lateral` con categorías plegables y sus pantallas (spec 011), barra superior con buscador, notificaciones
  (`mat-menu`) y menú de usuario, `nav.pestanas` con las pantallas de la categoría (spec 014), contadores por categoría,
  cajón en celular (`menuAbierto`), candado para módulos no contratados.
- e2e: `interfaz-sin-scroll.spec.ts` recorre pantallas midiendo scroll horizontal; `venta-completa.spec.ts`.

## Frontend
1. `shell.html`/`.scss`: el `aside.lateral` pasa a riel de 76 px (íconos de las categorías que ya calcula `shell.ts`,
   tooltip accesible, insignias, candado, Cerrar sesión al pie) con un modo expandido que muestra el menú de hoy
   (preferencia en `localStorage`, con try/catch). La barra superior toma el estilo píldora. La fila de pestañas no
   cambia de lógica.
2. `< 1024 px`: el riel se oculta; el botón de menú abre el cajón con nombres (el de hoy).
3. Sin cambios en `shell.ts` salvo lo de presentación (modo expandido); rutas, permisos y contadores igual.
4. Ajustar `shell.spec.ts` a la estructura nueva sin perder lo que comprueba (categorías por rol, candado, contadores,
   pestañas) y los e2e si buscan el menú por clase.

## Pruebas
- `shell.spec.ts`: mismas categorías por rol en el riel; tooltip/`aria-label`; candado; contadores; expandir y
  recordar; cajón en celular.
- e2e `interfaz-sin-scroll` en verde (sin scroll horizontal en las pantallas que recorre).

Verificación final: `npm test`, `ng build`, e2e del CI y revisión en Docker en escritorio, tableta y celular.
