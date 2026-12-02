# 052 - Léxico de indicadores, balances y títulos

**Estado:** Propuesta (reunión 3, 2026-12-01) · **Rama:** `fix/lexico-indicadores` · **Depende de:** 009, 019, 034, 040
· **Responsable:** por asignar · **Puntos de la reunión 3:** 12 · **Migración:** no · **Decisión:** D32 (tomada)

## Objetivo
Que los títulos de los indicadores, balances y reportes usen términos claros y profesionales, no frases coloquiales, y
que el mismo dato se llame igual en todas las pantallas.

## Decisión (D32, 2026-12-01)
El léxico a corregir es el de **indicadores, balances y títulos** (tablero, reportes, caja y ventas). No se cambian los
textos de ayuda ni los botones de las pantallas operativas, salvo que repitan uno de estos títulos.

## Títulos que se cambian (propuesta para aprobar)

| Pantalla | Hoy | Propuesta |
|---|---|---|
| Tablero | Lo que más sale | Productos más vendidos |
| Tablero | Más vendidos | Productos más vendidos (uno solo de los dos) |
| Tablero | Lo que no se mueve | Productos sin rotación |
| Tablero | Cómo se mueve tu inventario | Rotación del inventario |
| Tablero | Dinero en inventario | Valor del inventario |
| Tablero | En qué se va la plata | Gasto por categoría |
| Tablero | A quién le compras más | Principales proveedores |
| Tablero | Hay que pedir / Qué hay que pedir | Productos por reabastecer |
| Tablero | Compras de 12 meses / Compras por mes | Compras de los últimos 12 meses / Compras mensuales |
| Tablero | Por pagar a proveedores | Cuentas por pagar a proveedores |
| Tablero | Ventas del mes / Ventas del periodo | Ventas del mes / Ventas del periodo (sin cambio) |
| Tablero | Margen del mes | Margen bruto del mes |
| Tablero | ya pagaste $ X | Pagado: $ X |
| Caja | Lo que debería haber ahora | Saldo esperado en caja |
| Caja | Libro de caja | Movimientos de caja |
| Caja | Conteo del efectivo | Arqueo de efectivo |
| Reportes | lo que se le debe hoy | saldo pendiente a la fecha |
| Reportes de ventas | Retiros, gastos, anulaciones y descuentos | Egresos, anulaciones y descuentos |
| Reportes de ventas | Ticket promedio | Ticket promedio (sin cambio) |

## Comportamiento
1. **Glosario** `agents/glosario.md` con cada indicador, su nombre único y qué mide (por ejemplo "Ventas netas = ventas
   menos devoluciones, sin anuladas").
2. Los títulos de la tabla se aplican en tablero, reportes, reportes de ventas, caja, exportaciones a Excel y PDF y
   correos de reportes, para que coincidan.
3. Los nombres de los indicadores en el servidor (exportaciones, PDF, correos) usan los mismos términos.

## Criterios de aceptación
- [ ] El glosario está aprobado por el equipo.
- [ ] Ninguno de los títulos de la columna "Hoy" queda en la app, en las exportaciones ni en los correos.
- [ ] El mismo indicador se llama igual en todas las pantallas.
