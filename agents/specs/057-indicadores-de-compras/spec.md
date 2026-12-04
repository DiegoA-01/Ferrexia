# 057 - Indicadores de compras, metas y alertas de entrega

**Estado:** Propuesta (2026-12-03) · **Rama:** `spec/compras-estrategicas` (la construcción, en una rama `feature/` propia) · **Depende de:** 040
(tablero), 051 (avisos); 055 para que las alertas salgan por correo · **Responsable:** por asignar · **Origen:** guía
"Ferrexia: modelo de compras estratégicas" (reunión 4), partes 1A, 1C, 3 y prioridades 3, 6 y 10 · **Migración:** V70
(a reservar) · **Decisiones:** D37 (ahorro), D38 (fecha esperada)

## Objetivo
Que el Dueño y el jefe de compras sepan **si compras funciona bien**: cuántas órdenes llegan a tiempo y completas,
cuánto se demora el proceso interno, cuánto se ahorra, cuánto se compra con contrato y en cuántos días se paga. Cada
indicador se compara contra una meta de la empresa y contra el mes anterior, y las entregas atrasadas se avisan solas.

Todo sale de datos que Ferrexia ya guarda; al usuario no se le pide nada nuevo, salvo las metas.

## Indicadores
| Indicador (texto en pantalla) | Cómo se calcula | Fuente | Meta inicial |
|---|---|---|---|
| **Entregas a tiempo y completas** (OTIF) | Órdenes cuya última recepción llegó a más tardar en la fecha esperada (D38) y cuya cantidad aceptada cubre lo pedido ÷ órdenes recibidas del período | `orden_compra`, `recepcion`, `recepcion_linea` | 90 % |
| **Días de la solicitud a la orden** (lead time) | Promedio en días hábiles entre `solicitud_compra.creado_en` y la emisión de su orden | `solicitud_compra`, `orden_compra` | 5 días |
| **Ahorro en compras** | D37: (precio de referencia − precio adjudicado) ÷ precio de referencia, por línea, ponderado por el valor | `cotizacion_linea`, `adjudicacion`, `orden_compra_linea` | 3 % |
| **Compras con contrato** | Gasto de órdenes por contrato ÷ gasto total | `orden_compra`, `contrato_proveedor` | 60 % |
| **Días para pagar** | Promedio de días entre `factura_proveedor.fecha_factura` y `pago.fecha_pago` | `factura_proveedor`, `pago` | Plazo pactado (30) |

Gasto por categoría y proveedor y la rotación ya existen en el tablero; no se rehacen.

## Comportamiento
1. **Pantalla "Indicadores de compras"** (sección Reportes): los 5 indicadores del mes elegido, cada uno con su meta,
   el valor del mes anterior y un semáforo: verde si cumple, amarillo si está a 10 % o menos de la meta, rojo si no.
   Al hacer clic se ve el detalle (por proveedor, por categoría o la lista de órdenes que lo explican).
2. **Filtros:** mes, sede, proveedor y categoría. Cuando exista la 058, también por cuadrante.
3. **Metas por empresa:** se editan en Configuración → Metas de compras. Sin meta propia vale la meta inicial de la
   tabla. Cambiar una meta guarda la anterior (vigencia), como los pesos.
4. **Alerta de indicador en rojo:** el primer día de cada mes, si un indicador del mes cerrado quedó en rojo, se
   notifica a quien tenga el permiso de ver los indicadores (campana; correo cuando exista la 055).
5. **Entregas atrasadas:** una tarea diaria marca las órdenes con fecha esperada vencida y recepción incompleta.
   - Lista "Entregas atrasadas" en Recepción, con días de atraso y lo pendiente.
   - Aviso al comprador que emitió la orden (campana) y texto copiable para el proveedor en los avisos (como la 051).
   - Se avisa una sola vez por orden y fecha esperada; si la orden cambia de fecha, se vuelve a evaluar.
6. **Calendario de pagos:** en Pagos, vista por semana de las facturas por vencer y vencidas (fecha de factura + plazo
   de pago de la orden), con el total por semana.
7. Exportar los indicadores y sus detalles a Excel y PDF con el módulo de exportación que ya existe.

## Soluciones a los choques de la guía
- **Ahorro (choque 3):** Ferrexia no tiene rondas de negociación (enlace de un solo uso y sobre cerrado), así que la
  "primera oferta" siempre es la adjudicada y el ahorro daría 0. D37 cambia la referencia (ver Decisiones).
- **Fecha esperada con versiones de la orden (D38):** se usa la de la última versión **aceptada** de la orden.
- **Portal retirado (D14):** los avisos al proveedor van por el registro de avisos (051) y, cuando exista, por la 055.
- **Léxico (052):** en pantalla se usan los textos de la tabla; "OTIF" y "lead time" solo en el glosario y la ayuda.

## Decisiones
- **D37 ¿Contra qué se mide el ahorro?** Recomendada: contra la **mediana de las ofertas válidas** de cada línea de la
  RFQ (ahorro por competencia) y, como segundo dato, contra el **último precio pagado** por ese producto (ahorro frente
  a la compra anterior). Las órdenes por contrato miden contra el último precio sin contrato. Alternativa: contra un
  precio objetivo escrito por el comprador (depende de la 059).
- **D38 ¿Qué fecha esperada cuenta?** Recomendada: la de la última versión aceptada; se excluyen las órdenes
  rechazadas por el proveedor y las anuladas.

## Permisos y módulos
- Permisos nuevos `INDICADOR_COMPRAS_VER` y `META_COMPRAS_GESTIONAR`, en la plantilla de ADMIN_COMPRAS y AUDITOR (ver)
  y **siempre también en ADMIN_SISTEMA** (regla de la V64).
- Módulo `REPORTES` para la pantalla y `RECEPCION` para la lista de atrasos. Botones por permiso (D33, 053).

## Criterios de aceptación
- [ ] Con datos de prueba conocidos, cada indicador da el valor calculado a mano (pruebas JUnit escritas antes).
- [ ] Las órdenes rechazadas o anuladas no cuentan; la fecha esperada es la de la última versión aceptada.
- [ ] El semáforo cambia con la meta de la empresa; una empresa no ve los indicadores ni las metas de otra.
- [ ] La tarea diaria avisa una sola vez por orden atrasada y no avisa las ya recibidas completas.
- [ ] El calendario de pagos suma lo mismo que el estado de cuenta de cada proveedor.
- [ ] Revisado en Docker con el Dueño y el jefe de compras; la demo trae órdenes a tiempo, tarde e incompletas.

## Fuera de alcance
- Kraljic y el filtro por cuadrante (058). Segunda ronda de negociación (D44, 059). Correo real (055).
