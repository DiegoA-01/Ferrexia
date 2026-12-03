# 052 - Léxico de indicadores, balances y títulos

**Estado:** Hecha (2026-12-02; falta revisión en Docker) · **Rama:** `fix/lexico-indicadores` · **Depende de:** 009, 019, 034, 040
· **Responsable:** por asignar · **Puntos de la reunión 3:** 12 · **Migración:** no · **Decisión:** D32 (tomada)

## Objetivo
Que los títulos de los indicadores, balances y reportes usen términos claros y profesionales, no frases coloquiales, y
que el mismo dato se llame igual en todas las pantallas.

## Decisión (D32, 2026-12-01)
El léxico a corregir es el de **indicadores, balances y títulos** (tablero, reportes, caja y ventas). No se cambian los
textos de ayuda ni los botones de las pantallas operativas, salvo que repitan uno de estos títulos.

## Títulos que se cambiaron (aprobados al empezar, 2026-12-02)

| Pantalla | Antes | Ahora |
|---|---|---|
| Tablero | Compras de 12 meses | Compras de los últimos 12 meses |
| Tablero | Por pagar a proveedores · "ya pagaste $ X" | Cuentas por pagar a proveedores · "Pagado: $ X" |
| Tablero | Dinero en inventario · "$ X parado sin salidas…" | Valor del inventario · "$ X sin rotación…" |
| Tablero | Hay que pedir (indicador) · Qué hay que pedir (sección) | Productos por reabastecer |
| Tablero | Margen del mes | Margen bruto del mes |
| Tablero | Más vendidos (ventas en dinero) | Productos más vendidos |
| Tablero | Lo que más sale (salidas de inventario) | Productos con más salidas |
| Tablero | Lo que no se mueve · "dinero parado" | Productos sin rotación · "capital inmovilizado" |
| Tablero | Compras por mes | Compras mensuales |
| Tablero | En qué se va la plata | Gasto por categoría |
| Tablero | A quién le compras más | Principales proveedores |
| Tablero | Cómo se mueve tu inventario | Rotación del inventario |
| Inventario › Rotación | Cómo está tu inventario · "No rotan (dinero parado)" | Estado del inventario · "Productos sin rotación (capital inmovilizado)" |
| Caja (detalle del turno) | Lo que debería haber ahora | Saldo esperado en caja |
| Caja (detalle del turno) | Conteo del efectivo | Arqueo de efectivo |
| Caja (detalle del turno) | Libro de caja | Movimientos de caja |
| Cierre de turno | "Lo que debería haber aparece…" | "El saldo esperado aparece…" |
| Reportes de compras | "lo que se le debe hoy" | "saldo pendiente a la fecha" |
| Reportes de ventas | Retiros, gastos, anulaciones y descuentos | Egresos, anulaciones y descuentos |
| Informes | Más vendidos · Qué se pidió · Qué se cotizó · Qué se adjudicó | Productos más vendidos · Productos solicitados · Cotizaciones recibidas · Adjudicación |

Ajuste respecto a la propuesta: el tablero tenía dos listas con nombres parecidos ("Más vendidos" por dinero y "Lo que
más sale" por unidades salidas del inventario); quedaron como "Productos más vendidos" y "Productos con más salidas" para
no confundirlas. Las exportaciones a Excel y PDF y los correos no usaban estos títulos: no cambian.

## Comportamiento
1. **Glosario** `agents/glosario.md` con cada indicador, su nombre único y qué mide (por ejemplo "Ventas netas = ventas
   menos devoluciones, sin anuladas").
2. Los títulos de la tabla se aplican en tablero, reportes, reportes de ventas, caja, exportaciones a Excel y PDF y
   correos de reportes, para que coincidan.
3. Los nombres de los indicadores en el servidor (exportaciones, PDF, correos) usan los mismos términos.

## Criterios de aceptación
- [x] El glosario está escrito (`agents/glosario.md`); falta la aprobación del equipo en el PR.
- [x] Ninguno de los títulos de la columna "Antes" queda en la app (búsqueda final sin resultados fuera de comentarios).
- [x] El mismo indicador se llama igual en todas las pantallas.
