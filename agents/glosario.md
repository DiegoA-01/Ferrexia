# Glosario de indicadores, balances y títulos

Spec 052 (D32, 2026-12-01). Cada indicador tiene **un solo nombre** en pantallas, exportaciones y correos. Si se agrega
un indicador nuevo, se anota aquí con su nombre y qué mide.

## Ventas
| Nombre | Qué mide | Dónde |
|---|---|---|
| Ventas del periodo / del mes | Ventas confirmadas del periodo, sin anuladas | Tablero |
| Ventas netas | Ventas menos devoluciones, sin anuladas | Reportes de ventas |
| Ticket promedio | Ventas netas ÷ número de ventas | Tablero, reportes de ventas |
| Margen bruto del mes | Ventas netas menos el costo de lo vendido (solo con permiso de margen) | Tablero |
| Productos más vendidos | Productos con más ventas en dinero (neto) en el periodo | Tablero, Informes |
| Diferencias de caja | Suma de faltantes y sobrantes de los turnos cerrados | Tablero |
| Egresos, anulaciones y descuentos | Retiros y gastos de caja, ventas anuladas y descuentos autorizados | Reportes de ventas |
| Anulaciones | Ventas anuladas por fecha de anulación | Reportes › Anulaciones |

## Caja
| Nombre | Qué mide | Dónde |
|---|---|---|
| Saldo esperado en caja | Lo que el sistema calcula que debe haber por medio de pago (base + entradas − salidas) | Detalle del turno |
| Arqueo de efectivo | Conteo del efectivo por billete y moneda al cerrar | Detalle del turno |
| Movimientos de caja | Registro de entradas y salidas del turno | Detalle del turno |

## Compras
| Nombre | Qué mide | Dónde |
|---|---|---|
| Compras de los últimos 12 meses | Órdenes vigentes de los últimos 12 meses, con impuestos | Tablero |
| Compras mensuales | Las mismas compras, mes a mes | Tablero |
| Cuentas por pagar a proveedores | Lo facturado y aún no pagado (con "Pagado: $ X" debajo) | Tablero |
| Gasto por categoría | Compras agrupadas por categoría de producto | Tablero |
| Principales proveedores | Proveedores con más compras en el periodo | Tablero |
| Saldo a pagar | Lo facturado menos lo pagado a un proveedor; nota: "saldo pendiente a la fecha" | Reportes de compras |
| Productos solicitados / Cotizaciones recibidas / Adjudicación | Secciones del informe de una compra | Informes |
| Entregas a tiempo y completas | Órdenes recibidas a más tardar en la fecha esperada y con todo lo pedido aceptado ÷ órdenes recibidas del mes (en inglés, OTIF) | Reportes › Indicadores de compras |
| Días de la solicitud a la orden | Promedio de días hábiles entre que se crea la solicitud y se emite su orden (en inglés, lead time de compra) | Reportes › Indicadores de compras |
| Ahorro en compras | Lo que se pagó por debajo de la mediana de las ofertas de cada línea, sobre esa mediana; debajo, el mismo cálculo contra el último precio pagado | Reportes › Indicadores de compras |
| Compras con contrato | Gasto de las órdenes por contrato ÷ gasto total del mes | Reportes › Indicadores de compras |
| Días para pagar | Promedio de días entre la fecha de la factura y su pago final | Reportes › Indicadores de compras |
| Meta y semáforo | Meta de la empresa por indicador; verde la cumple, amarillo está a 10 % o menos, rojo no la cumple | Reportes › Indicadores de compras |
| Entregas atrasadas | Órdenes que pasaron su fecha de entrega sin recibirse completas, con los días de atraso | Recepción |
| Calendario de pagos | Facturas con saldo por la semana en que vencen (fecha de la factura + plazo de la cotización; 30 días si no lo dice) | Pagos |

## Inventario
| Nombre | Qué mide | Dónde |
|---|---|---|
| Valor del inventario | Existencias × costo; debajo, el valor sin rotación en el periodo | Tablero |
| Rotación del inventario | Productos por tipo de rotación (alta, media, baja, sin movimiento) | Tablero |
| Estado del inventario | Resumen de la rotación por producto | Inventario › Rotación |
| Productos con más salidas | Productos con más unidades salidas del inventario (ventas y consumos) | Tablero |
| Productos sin rotación | Productos sin salidas en el periodo; nota: "capital inmovilizado" | Tablero |
| Productos por reabastecer | Productos que hay que pedir ya o pronto según el plan de reabastecimiento | Tablero |

## Términos que ya no se usan
"Lo que más sale", "Más vendidos" (solo), "Lo que no se mueve", "dinero parado", "Cómo se mueve tu inventario", "Cómo está
tu inventario", "Dinero en inventario", "En qué se va la plata", "A quién le compras más", "Hay que pedir", "Qué hay que
pedir", "Compras de 12 meses", "Compras por mes", "Por pagar a proveedores", "ya pagaste", "Margen del mes", "Lo que
debería haber ahora", "Libro de caja", "Conteo del efectivo", "lo que se le debe hoy", "Retiros, gastos, anulaciones y
descuentos", "Qué se pidió", "Qué se cotizó", "Qué se adjudicó".
