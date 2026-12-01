# 041 - Menú en riel de íconos y barra superior en píldora (toda la app)

**Estado:** Hecha (2026-12-01; falta revisión en Docker) · **Rama:** `feature/riel-y-barra` ·
**Depende de:** 011, 014, 017, 040 · **Responsable:** Persona 1 · **Migración:** ninguna

## Objetivo
Llevar a toda la zona `/app` el marco del mockup "Inicio Ferrexia": un **riel de íconos oscuro y flotante** a la
izquierda en vez del menú lateral con textos, y una **barra superior en píldora** (empresa, buscador, avisos, usuario),
sin cambiar qué pantallas ve cada persona ni cómo se llega a ellas.

## Decisión (2026-12-01)
- Se aplica a **toda la app** (pedido del dueño), sin tocar rutas, permisos ni módulos.

## Comportamiento
- **Riel (escritorio, ≥ 1024 px):** un ícono por categoría que la persona ve hoy (Inicio, Ventas, Compras, Inventario,
  Reportes, Gestión humana, Gestión), en el mismo orden y con las mismas reglas de permisos y módulos (spec 011/022). La
  categoría actual resaltada en rojo. Contadores como hoy (insignia en el ícono). Al pasar el mouse o con el foco del
  teclado sale el nombre (tooltip); cada ícono es un enlace con `aria-label`. Abajo, Cerrar sesión. Las categorías sin
  contratar se muestran con candado como hoy.
- **Pantallas de la categoría:** se siguen eligiendo con la fila de pestañas que ya existe arriba del contenido (spec
  014); el clic en un ícono lleva a la primera pantalla de esa categoría, como hoy el Inicio.
- **Riel con nombres:** un botón al pie del riel lo expande para ver los nombres y las pantallas de cada categoría (el
  menú de hoy), y se recuerda la preferencia en el navegador.
- **Barra superior en píldora:** nombre de la empresa y estado de la suscripción, buscador, campana de avisos y menú de
  usuario, como hoy pero con el estilo nuevo (vidrio, esquinas redondas).
- **Tableta y celular (< 1024 px):** el riel se oculta y el botón de menú abre el cajón con nombres (como hoy en
  celular); sin scroll horizontal.
- Sin cambios en rutas, permisos, módulos, contadores ni en el contenido de las pantallas.

## Criterios de aceptación
- [x] Cada persona ve en el riel exactamente las mismas categorías que hoy en el menú, con candado y contadores.
- [x] El nombre de cada categoría se ve al pasar el mouse o con el teclado; el riel se puede expandir con nombres.
- [x] Las pestañas de la categoría siguen funcionando igual.
- [x] En celular el cajón con nombres funciona y no hay scroll horizontal en ninguna pantalla (e2e de interfaz).
- [x] Accesible: enlaces con nombre, foco visible, navegación con teclado.

## Fuera de alcance
- Cambiar rutas, permisos, el contenido de las pantallas o la zona `/plataforma` y la del grupo.
