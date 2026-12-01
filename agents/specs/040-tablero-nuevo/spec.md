# 040 - Tablero nuevo (Reportes › Tablero)

**Estado:** Hecha (2026-12-01; falta revisión en Docker) · **Rama:** `feature/tablero-nuevo` ·
**Depende de:** 009, 034, 036 · **Responsable:** Persona 1 · **Migración:** V63

## Objetivo
Rehacer Reportes › Tablero (`/app/tablero`) con el estilo del mockup "Inicio Ferrexia" (artifact del 2026-12-01): saludo,
pestañas Hoy / Semana / Mes, medidor de la meta de ventas, ventas por hora o por día con filtro por medio de pago, los
bloques de compras e inventario que ya tiene, y un panel oscuro "Requiere tu atención". El Inicio no cambia (sigue solo
con categorías y pendientes, spec 036).

## Decisiones (2026-12-01)
- **Lugar:** Reportes › Tablero, no el Inicio.
- **Meta de ventas diaria configurable:** el Dueño la pone en Gestión › Configuración (V63, `empresa.meta_ventas_dia`,
  opcional). Sin meta, el medidor compara con el **promedio diario de los últimos 30 días**.
- **Java calcula todo** (totales, ticket medio, % de la meta, promedio); la pantalla solo dibuja.

## Comportamiento
- **Encabezado:** "Buen día, <nombre>", fecha, sede elegida (selector de sede de hoy) y pestañas **Hoy / Semana / Mes**.
- **Medidor:** ventas netas del periodo contra la meta (meta diaria × días del periodo) o contra el promedio de 30 días
  (× días); texto "$ X de $ Y" y si es meta o promedio. Debajo: número de ventas, ticket medio y anuladas del periodo.
- **Ventas en el tiempo:** Hoy = por hora (7 a. m. a 9 p. m.); Semana y Mes = por día. Filtro por medio de pago (Todas,
  Efectivo, Tarjeta, Transferencia y los demás medios que existan), con el total de cada medio y la hora o día pico.
- **Compras e inventario:** los bloques que ya tiene el tablero (gasto de 12 meses, por pagar, valor de inventario,
  rotación, más y menos movidos, gasto por categoría/proveedor/sede, reabastecimiento), reacomodados en tarjetas con el
  mismo estilo, sin quitar ninguno.
- **Requiere tu atención** (panel oscuro): turnos con diferencia por aprobar, productos bajo el mínimo, pedidos internos
  pendientes, solicitudes por aprobar y facturas en revisión; cada fila con su número y enlace a la pantalla; solo lo que
  la persona puede ver según sus permisos y módulos.
- **Permisos:** los de hoy. El tablero lo ven quienes tienen `TABLERO_VER`; el bloque de ventas, quienes tienen
  `REPORTE_VENTAS_DUENO` y el módulo VENTAS. Sin módulo VENTAS se ve solo compras e inventario.
- Responsive: a menos de 900 px las tarjetas van en una columna; sin scroll horizontal.

## Criterios de aceptación
- [x] El Dueño pone la meta diaria en Configuración y el medidor la usa; sin meta usa el promedio de 30 días y lo dice.
- [x] Hoy muestra ventas por hora; Semana y Mes por día; el filtro por medio de pago cambia la gráfica y los totales.
- [x] Ventas, ticket medio y anuladas del periodo salen del backend.
- [x] Siguen todos los bloques de compras e inventario del tablero actual.
- [x] "Requiere tu atención" muestra solo lo que la persona puede ver, con enlaces.
- [x] Prueba de fuga: el tablero de la empresa A nunca suma datos de B; la meta es por empresa.

## Fuera de alcance
- Cambiar el Inicio (spec 036) o los reportes detallados de Reportes de ventas.
- Metas por sede, por vendedor o mensuales.
