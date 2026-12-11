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

## Inventario
| Nombre | Qué mide | Dónde |
|---|---|---|
| Valor del inventario | Existencias × costo; debajo, el valor sin rotación en el periodo | Tablero |
| Rotación del inventario | Productos por tipo de rotación (alta, media, baja, sin movimiento) | Tablero |
| Estado del inventario | Resumen de la rotación por producto | Inventario › Rotación |
| Productos con más salidas | Productos con más unidades salidas del inventario (ventas y consumos) | Tablero |
| Productos sin rotación | Productos sin salidas en el periodo; nota: "capital inmovilizado" | Tablero |
| Productos por reabastecer | Productos que hay que pedir ya o pronto según el plan de reabastecimiento | Tablero |

## Proveedores (spec 059)
| Nombre | Qué mide | Dónde |
|---|---|---|
| Pesos para comparar cotizaciones | Qué tanto cuenta cada criterio (precio, plazo, garantía) al comparar las cotizaciones de una RFQ | Configuración |
| Pesos para calificar proveedores | Qué tanto cuenta cada indicador (puntualidad, cantidad, calidad, precio, respuesta, incidencias) en el puntaje de un proveedor, según su cuadrante | Configuración |
| Puntaje mínimo | Puntaje del mes por debajo del cual un proveedor abre un plan de mejora (por defecto 70) | Configuración |
| En observación | Proveedor con dos meses seguidos bajo el mínimo: no se invita solo a las RFQ, solo a mano con justificación | Proveedores, RFQ |
| Plan de mejora | Qué debe mejorar un proveedor, la acción acordada, el responsable y la fecha compromiso | Proveedores |
| Calendario de evaluaciones | Cuándo toca revisar a cada proveedor según el cuadrante (estratégico y cuello de botella 1 mes, apalancado 3, rutinario 6) | Proveedores |
| Percepción | Cómo ve compras al proveedor: núcleo, desarrollo, explotar o molestia (solo estratégicos y cuellos de botella) | Proveedores |
| Precio objetivo / Precio máximo | Precios internos por producto de una RFQ; el proveedor nunca los ve | RFQ › Negociación |
| Sobre el máximo | Oferta cuyo precio por unidad supera el precio máximo; muestra la diferencia en % | RFQ › Análisis |
| Checklist de negociación | Pasos a cumplir antes de adjudicar, según el cuadrante de los productos | RFQ › Negociación |

## Términos que ya no se usan
"Lo que más sale", "Más vendidos" (solo), "Lo que no se mueve", "dinero parado", "Cómo se mueve tu inventario", "Cómo está
tu inventario", "Dinero en inventario", "En qué se va la plata", "A quién le compras más", "Hay que pedir", "Qué hay que
pedir", "Compras de 12 meses", "Compras por mes", "Por pagar a proveedores", "ya pagaste", "Margen del mes", "Lo que
debería haber ahora", "Libro de caja", "Conteo del efectivo", "lo que se le debe hoy", "Retiros, gastos, anulaciones y
descuentos", "Qué se pidió", "Qué se cotizó", "Qué se adjudicó", "Cronograma de evaluaciones" (ahora "Calendario de evaluaciones"), "Pesos de evaluación" (ahora "Pesos para comparar cotizaciones").
