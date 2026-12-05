# 057 - Indicadores de compras, metas y alertas de entrega

**Estado:** En construcción (2026-12-04: solo falta la revisión en Docker con el Dueño y el jefe de compras) · **Rama:** `spec/compras-estrategicas` (la construcción, en una rama `feature/` propia) · **Depende de:** 040
(tablero), 051 (avisos); 055 para que las alertas salgan por correo · **Responsable:** por asignar · **Origen:** guía
"Ferrexia: modelo de compras estratégicas" (reunión 4), partes 1A, 1C, 3 y prioridades 3, 6 y 10 · **Migración:** V70
(reservada) · **Decisiones:** D37 y D38 tomadas (2026-12-03)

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
2. **Filtros:** mes, sede (la de la bodega destino de la orden) y proveedor. La categoría queda para cuando exista la
   058, junto con el cuadrante (una orden mezcla productos de varias categorías).
3. **Metas por empresa:** se editan en la misma pantalla de indicadores (botón "Cambiar meta", con
   `META_COMPRAS_GESTIONAR`); la auditoría guarda el valor anterior y el nuevo. Sin meta propia vale la meta inicial de la
   tabla. Cambiar una meta guarda la anterior (vigencia), como los pesos.
4. **Alerta de indicador en rojo:** el primer día de cada mes, si un indicador del mes cerrado quedó en rojo, se
   notifica a los roles ADMIN_SISTEMA y ADMIN_COMPRAS en un solo mensaje (campana; correo cuando exista la 055).
   Cron `app.compras.indicadores-cron` (por defecto el día 1 a las 8:00).
5. **Entregas atrasadas:** una tarea diaria marca las órdenes con fecha esperada vencida y recepción incompleta.
   - Lista "Entregas atrasadas" en Recepción, con días de atraso y lo pendiente.
   - Aviso al comprador que emitió la orden (campana) y texto copiable para el proveedor en los avisos (como la 051).
   - Se avisa una sola vez por orden y fecha esperada; si la orden cambia de fecha, se vuelve a evaluar.
   - También se avisa al rol ADMIN_COMPRAS. Cron `app.compras.atrasos-cron` (por defecto todos los días a las 7:30).
6. **Calendario de pagos:** en Pagos, vista por semana de las facturas por vencer y vencidas (fecha de factura + plazo
   de pago de la orden), con el total por semana. El plazo se lee de las condiciones de la cotización adjudicada
   ("Contado" = 0, "A N días" = N; 30 si no dice nada). Los pagos registrados de la orden cubren primero la factura
   más vieja.
7. Exportar los indicadores y sus detalles a Excel y PDF con el módulo de exportación que ya existe.

## Soluciones a los choques de la guía
- **Ahorro (choque 3):** Ferrexia no tiene rondas de negociación (enlace de un solo uso y sobre cerrado), así que la
  "primera oferta" siempre es la adjudicada y el ahorro daría 0. D37 cambia la referencia (ver Decisiones).
- **Fecha esperada con versiones de la orden (D38):** se usa la de la última versión **aceptada** de la orden.
- **Portal retirado (D14):** los avisos al proveedor van por el registro de avisos (051) y, cuando exista, por la 055.
- **Léxico (052):** en pantalla se usan los textos de la tabla; "OTIF" y "lead time" solo en el glosario y la ayuda.

## Decisiones
- **D37 ¿Contra qué se mide el ahorro?** **Tomada (2026-12-03): contra la **mediana de las ofertas válidas** de cada línea de la
  RFQ (ahorro por competencia) y, como segundo dato, contra el **último precio pagado** por ese producto (ahorro frente
  a la compra anterior).** Ofertas válidas: cotizaciones ENVIADA, EN_ANALISIS, SELECCIONADA o NO_SELECCIONADA, con
  el precio normalizado por unidad del producto. Por ahora solo cuentan las líneas que salieron de una RFQ; las
  órdenes por contrato no entran al ahorro (no tienen ofertas que comparar).
- **D38 ¿Qué fecha esperada cuenta?** **Tomada (2026-12-03): la de la versión de la orden que se recibió** (las
  versiones nuevas solo se crean antes del despacho, así que es la última aceptada); se excluyen las órdenes
  rechazadas por el proveedor y las canceladas.

## Permisos y módulos
- Permisos nuevos `INDICADOR_COMPRAS_VER` y `META_COMPRAS_GESTIONAR`: los dos para ADMIN_SISTEMA (regla de la V64),
  ADMINISTRADOR y ADMIN_COMPRAS; AUDITOR solo ve.
- Módulo `REPORTES` para la pantalla y `RECEPCION` para la lista de atrasos. Botones por permiso (D33, 053).

## Criterios de aceptación
- [x] Con datos de prueba conocidos, cada indicador da el valor calculado a mano (pruebas JUnit escritas antes).
- [x] Las órdenes rechazadas o anuladas no cuentan; la fecha esperada es la de la última versión aceptada.
- [x] El semáforo cambia con la meta de la empresa; una empresa no ve los indicadores ni las metas de otra.
- [x] La tarea diaria avisa una sola vez por orden atrasada y no avisa las ya recibidas completas.
- [x] El calendario de pagos suma lo mismo que el estado de cuenta de cada proveedor (saldos positivos de las órdenes
      facturadas; prueba en `AislamientoEmpresasTest`).
- [ ] Revisado en Docker con el Dueño y el jefe de compras; la demo trae órdenes a tiempo, tarde e incompletas.

## Pendiente para quien siga (traspaso, 2026-12-03)
Lo construido está en la rama `spec/compras-estrategicas`. Pasan las pruebas del backend (`./mvnw verify`, salvo
`contextLoads` en una base local con la V59 vieja; con base limpia pasa) y las del frontend (`ng test`, `ng build`).

**Dónde quedó cada pieza**
- Cálculo: `reporte/service/CalculadoraIndicadoresCompras` (Java puro, probado a mano) y `IndicadoresComprasService`
  (SQL con `empresa_id`). Metas: `MetaComprasService`. Endpoints: `IndicadoresComprasController`
  (`/api/reportes/indicadores-compras`, `/{indicador}/detalle`, `/metas`, `PUT /metas/{indicador}`).
- Atrasos: `recepcion/service/EntregasAtrasadasService` y `EntregasAtrasadasJob`; `GET /api/recepciones/atrasadas`.
- Aviso mensual: `reporte/service/IndicadoresEnRojoService` y `IndicadoresEnRojoJob`.
- Calendario: `pago/service/CalculadoraCalendarioPagos` y `CalendarioPagosService`; `GET /api/pagos/calendario`.
- Front: `features/reportes/indicadores-compras`, `features/pagos/calendario-pagos`, tarjeta en `recepcion-lista`.

**Hecho el 2026-12-04** (rama `feature/indicadores-compras-cierre`)
- Exportar a Excel y PDF: `GET /api/exportaciones/reportes/indicadores-compras?formato=&mes=&sedeId=&proveedorId=`
  (resumen; en PDF también el detalle de cada indicador) y `&indicador=OTIF` (solo ese detalle). Botones en la pantalla
  y en la ventana del detalle; queda en la auditoría como cualquier exportación.
- Glosario (`agents/glosario.md`): los cinco indicadores, meta y semáforo, entregas atrasadas y calendario de pagos.
- Calendario contra estado de cuenta: el total del calendario es la suma de los saldos positivos de las órdenes con
  factura del estado de cuenta (las órdenes sin factura no están en el calendario). Probado contra MySQL.
- Demo: `sembrar_demo.py --historia` registra la factura de cada orden, paga cuatro de cada cinco (entre 20 y 45 días
  después de la factura), deja una de cada cuatro recepciones tarde y una orden aceptada sin llegar, atrasada 4 días.
  El ahorro sale "sin datos" en la demo: sus órdenes son por contrato y el ahorro solo mide órdenes de RFQ.

**Falta**
1. Correr `py scripts/sembrar_demo.py --historia` en una base de Docker limpia (el script crea la empresa de la demo;
   sobre una base que ya la tiene falla) y revisar en pantalla con el Dueño y el jefe de compras: indicadores de los
   meses pasados, exportar, cambiar una meta, entregas atrasadas en Recepción y el calendario en Pagos. Marcar el
   último criterio de aceptación.

**Quedó fuera a propósito (no es deuda de la 057)**
- Filtro por categoría: va con la 058 (una orden mezcla categorías).
- Ahorro de las órdenes por contrato (no tienen ofertas): si se quiere, medir contra el último precio sin contrato.
- Plazo de pago estructurado: hoy se lee del texto de las condiciones; un campo propio sería una spec aparte (ver
  la idea de digitar plazo, garantía y vigencia en la cotización manual).

## Fuera de alcance
- Kraljic y el filtro por cuadrante (058). Segunda ronda de negociación (D44, 059). Correo real (055).
