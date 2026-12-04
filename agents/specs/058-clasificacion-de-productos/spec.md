# 058 - Clasificación de productos: Kraljic, ABC-XYZ y ruta de compra

**Estado:** Aprobada (2026-12-04; entrega A construida, B aprobada y lista para construir) · **Rama:** `feature/clasificacion-productos` (A), `feature/clasificacion-productos-b` (B)
· **Depende de:** 026, 028 (variantes), 033 (proveedores por categoría), 046 (borrado lógico), 057 (reglas de orden
válida) · **Responsable:** por asignar · **Origen:** guía de compras estratégicas, partes 1A, 1B, 2 y 4; prioridades 1,
5, 7 y 9 · **Migración:** V74 (reservada, D50) · **Decisiones:** D39, D40, D48 a D53 (tomadas) · **Entregas:** 058-A
(clasificación y riesgo) y 058-B (ruta, reabastecimiento y cronograma)

## Objetivo
Que Ferrexia **recomiende cómo comprar** cada producto, en vez de solo registrar compras. Cada producto queda en un
cuadrante de la Matriz de Kraljic (estratégico, apalancado, cuello de botella, rutinario) y en una clase ABC-XYZ, y
con eso el sistema muestra la estrategia, sugiere la ruta de compra y avisa cuando un producto crítico depende de un
solo proveedor.

## Cómo se calcula (sin pedirle nada nuevo al usuario)
Todo lo calcula Java; la IA no participa. Las reglas exactas (bordes, desempates, datos faltantes) están en
`plan.md` › "Definiciones exactas".
- **Impacto económico:** participación del producto en el gasto de compras de los últimos 12 meses
  (`orden_compra_linea.subtotal` de órdenes válidas: sin `CANCELADA`, `REEMPLAZADA` ni `RECHAZADA_PROVEEDOR`, igual
  que los indicadores de la 057; así una orden con nuevas versiones no se cuenta dos veces). Impacto alto si entra
  en el 80 % acumulado.
- **Riesgo de suministro (0 a 100):**
  | Factor | Fuente | Peso | Regla |
  |---|---|---|---|
  | Proveedores activos de la categoría | `proveedor_categoria`, solo **HABILITADOS y no borrados** (V68) | 40 | 0 o 1 = 40, 2 = 24, 3 o más = 8 |
  | Plazo de entrega | `producto.plazo_entrega_dias` o el de la empresa (V26) | 30 | más de 15 días hábiles = 30, 6 a 15 = 18, hasta 5 = 6 |
  | Cumplimiento histórico | `evaluacion_proveedor` (puntualidad y cantidad) de las órdenes del producto | 20 | 20 × (100 − cumplimiento promedio) / 100; sin evaluaciones, D49 |
  | Sin sustituto o importado | marca nueva `producto.sin_sustituto` | 10 | 10 si está marcado |
  Riesgo alto si el puntaje es 50 o más.
- **ABC:** valor de las salidas de 12 meses (kardex × costo del movimiento o costo promedio, V36): A = 80 %,
  B = siguiente 15 %, C = último 5 %.
- **XYZ:** coeficiente de variación de las salidas por semana (52 semanas, contando las semanas sin salidas):
  X < 0,5; Y de 0,5 a 1; Z > 1. Sin salidas: sin clase XYZ.
- Umbrales guardados por empresa (D40).

## Comportamiento
1. **Recálculo** el primer día de cada mes en la madrugada (empresa por empresa) y botón "Recalcular ahora".
   Cada recálculo cierra la clasificación vigente y crea una nueva, para guardar la historia.
2. **Corrección manual** del cuadrante con justificación obligatoria; queda en la auditoría y el recálculo no la pisa
   hasta que alguien la quite.
3. **Producto sin historial** (menos de 3 compras en 12 meses): rutinario provisional, salvo que el comprador lo
   clasifique a mano. Un producto nuevo se clasifica a mano con la misma corrección (desde la pantalla de
   clasificación); **no se toca el formulario de crear producto** (cambio de la revisión: evita mezclar esta spec con
   la 043).
4. **Pantalla Matriz de Kraljic** (Compras): matriz 2×2 con número de productos y gasto por cuadrante; al hacer clic,
   la lista. Cada cuadrante muestra objetivo, estrategia y acción (una sola vez, no producto por producto). Exportar
   a Excel y PDF.
5. **El cuadrante se ve donde se decide:** en la solicitud de compra, en la aprobación de la solicitud y en el plan de
   reabastecimiento, como una etiqueta; la adjudicación cuando liste productos (fuera de la entrega A: hoy la
   bandeja de adjudicación y el análisis no muestran productos). Quien no tiene el permiso de ver la clasificación no ve la
   etiqueta (sin error).
6. **Ruta sugerida:** en la solicitud aprobada, si algún contrato vigente permite la orden directa (cubre todos sus
   productos, cabe en el tope, no pasa el monto aprobado, proveedor permitido por la 033 y habilitado), sugiere
   "Orden por contrato" (OC global); si no, "Crear RFQ" (OC puntual). Usa las ofertas de contrato que ya existen;
   es solo sugerencia y la orden directa sigue con sus reglas. La revisión encontró que hoy la oferta no mira si el
   proveedor del contrato está habilitado (y la emisión sí): se corrige aquí para que las dos coincidan.
7. **Fuente única:** aviso en la matriz y en el producto cuando un estratégico o cuello de botella tiene uno o ningún
   proveedor activo en su categoría; aviso a Compras cuando un producto **pasa a** esa situación en un recálculo.
   Meta mínima de proveedores por cuadrante configurable (estratégicos 2, apalancados 3, cuello de botella 2,
   rutinarios 1): bajo la meta se marca en la lista, sin aviso.
8. **Riesgo de proveedor:** vista "Proveedores en riesgo" = probabilidad de falla (1 a 3, por cumplimiento e
   incidencias) × impacto (1 a 3, por el cuadrante más crítico que provee). De 6 a 9 = riesgo alto. Sin tabla propia.
9. **Reabastecimiento con ABC-XYZ:** más días de seguridad para AY, AZ y BZ; CZ se marca "comprar bajo pedido" (D48).
   El producto con días de seguridad propios los conserva. La rotación (`ClaseRotacion`) se sigue mostrando en su
   reporte; hoy no entra en el cálculo del reabastecimiento, así que **la política de stock la decide solo ABC-XYZ**.
10. **Cronograma de compras:** vista por mes (1 a 6 meses) con la próxima compra que el reabastecimiento prevé de
    cada producto y los contratos que vencen, con valor estimado calculado por Java.

## Soluciones a los choques de la guía
- **Migración:** la guía dice V64; se usa la **V74** (D50): la V73 ya la usa la 045 y está aplicada en una
  base local, así que una V71 o V72 que llegue después falla en Flyway.
- **Proveedores borrados o suspendidos** no cuentan como fuente (V68, estados del proveedor).
- **Variantes (D39):** el gasto se compra por variante; se clasifica el **agrupador** para Kraljic (suma sus
  variantes) y cada producto con stock (simple o variante) para ABC-XYZ (el stock vive en la variante). La variante
  muestra el cuadrante de su agrupador.
- **Tareas programadas sin sesión:** el recálculo fija el contexto de cada empresa, como `ReabastecimientoJob`.
- **Demo:** `sembrar_demo.py` necesita 12 meses de órdenes para que la matriz no salga toda "rutinaria".

## Decisiones (tomadas el 2026-12-04: en todas, la recomendada)
Resumen de lo que rige: **D39** (a) agrupador en Kraljic y producto con stock en ABC-XYZ · **D40** impacto 80 %,
riesgo 50, X < 0,5, Z > 1, mínimos 2/3/2/1, editables por empresa con auditoría, ABC 80/95 fijo · **D48** AY y BZ
× 1,5, AZ × 2, CZ bajo pedido, los días propios mandan · **D49** producto sin evaluaciones 10 de 20, proveedor sin
evaluaciones probabilidad 2 · **D50** la 058 usa la V74, V71/V72 tachadas, V69 inservible, la 045 (V73) se mezcla
antes, sin `outOfOrder`. Abajo, las opciones que se consideraron.

- **D39 ¿Qué se clasifica?** Opciones: (a) agrupador en Kraljic y producto con stock en ABC-XYZ; (b) todo por
  producto con stock (cada variante en Kraljic); (c) todo por agrupador. **Recomendada: (a).** Con (b) un tubo en
  cinco medidas reparte su gasto y ninguna medida llega al 80 %, así que lo que es estratégico sale rutinario; con
  (c) se pierde la clase ABC-XYZ de cada medida, que es la que usa el reabastecimiento (el stock vive en la variante).
  Los productos sin variantes son su propia unidad en los dos.
- **D40 ¿Umbrales iniciales?** **Recomendada:** impacto 80 % del gasto, riesgo 50, X < 0,5, Z > 1; mínimo de
  proveedores: estratégicos 2, apalancados 3, cuello de botella 2, rutinarios 1; editables por empresa (con
  "Gestionar clasificación"), auditados y aplicados en el siguiente recálculo. ABC 80/95 queda fijo. Alternativa:
  umbrales fijos en el código (menos pantalla, pero una ferretería pequeña con pocas compras no los puede ajustar).
- **D48 ¿Cuánta seguridad da cada clase ABC-XYZ?** Opciones: (a) multiplicar los días de seguridad de la empresa:
  AY y BZ × 1,5, AZ × 2, las demás × 1 (redondeando hacia arriba); CZ "bajo pedido": solo repone hasta el mínimo y
  "Elegir todos" lo salta; (b) días extra fijos (+2 para AY y BZ, +4 para AZ); (c) tabla 3×3 configurable por
  empresa. **Recomendada: (a)**, constantes en el código; un producto con días de seguridad propios no cambia y uno
  sin clasificación sigue como hoy. (c) sería una spec aparte si se pide.
- **D49 ¿Qué vale un dato que falta?** Producto sin evaluaciones de cumplimiento: (a) 10 de 20 puntos (neutral);
  (b) 0 (no suma riesgo); (c) 20 (lo desconocido es riesgoso). Proveedor sin evaluaciones en "Proveedores en
  riesgo": probabilidad 2 (media). **Recomendada: (a)** y probabilidad 2: no premia ni castiga la falta de historia;
  con (b) un producto nuevo con un solo proveedor y plazo corto sale con riesgo 46 y no se ve como crítico.
- **D51 ¿Cómo queda el estado de un CZ "bajo pedido" en el plan?** (Tomada (2026-12-04): la recomendada (a); revisión de la entrega B: D48 fijó la
  cantidad, no el estado, y el estado lo leen el aviso diario, el tablero y las oportunidades del catálogo).
  Opciones: (a) no se proyecta por consumo: `PEDIR_YA` solo si está bajo el mínimo (y pide hasta el mínimo); si no,
  `OK` con "comprar bajo pedido"; (b) conservar el estado por consumo (URGENTE, PRONTO...) y solo cambiar la
  cantidad; (c) estado nuevo `BAJO_PEDIDO`. **Recomendada: (a).** Con (b) el aviso diario y el tablero marcan
  urgente algo con cantidad 0; (c) es más claro en pantalla pero toca el resumen por estado, el tablero, el catálogo
  y el front.
- **D52 ¿Cómo se siembran 12 meses de historia en la demo?** (Tomada (2026-12-04): la recomendada (a): `sembrar_demo.py` usa solo la API y todo lo
  que crea queda con fecha de hoy, así que el XYZ saldría todo Z). Opciones: (a) crear por la API y, con una opción
  `--historia`, mover solo las fechas hacia atrás con `UPDATE` en la base de Docker de la demo
  (`docker compose exec mysql`); (b) insertar órdenes y movimientos directo por SQL (rápido, pero el stock y el
  kardex pueden no cuadrar: rompe la regla de oro 2 en la demo); (c) no sembrar historia y revisar ABC-XYZ solo con
  las pruebas de integración (se cambia el último criterio). **Recomendada: (a).**
- **D53 ¿Cómo tiene la demo al menos 3 órdenes por producto en 12 meses?** (Tomada (2026-12-04): la recomendada (a). Origen, revisión de T14:
  `sembrar_demo.py` no crea órdenes, recepciones ni evaluaciones, así que con D52 (a) el ABC-XYZ sale con datos pero
  Kraljic queda todo RUTINARIO provisional y el último criterio de la entrega B no se cumple.) Opciones: (a) con
  `--historia`, crear por la API proveedores por categoría (uno solo en Eléctrico, tres en las demás), un contrato por
  proveedor y 3 a 5 órdenes directas por producto desde solicitudes aprobadas, con recepción total y evaluación;
  luego los `UPDATE` de fechas de D52 (a) las reparten en las 52 semanas; (b) el ciclo completo por RFQ, cotización
  del proveedor, análisis y adjudicación (más fiel, mucho más largo y frágil); (c) dejar Kraljic provisional en la
  demo y ver los cuatro cuadrantes solo en `ClasificacionIntegracionTest` (se cambia el último criterio).
  **Recomendada: (a):** usa el flujo de la 18-b que ya existe, el stock sube solo por la recepción (regla de oro 2)
  y de paso deja contratos para la ruta sugerida y el cronograma.
- **D50 ¿Cómo se numeran las migraciones de las ramas en paralelo?** Ver `agents/specs/README.md` › Reserva de
  migraciones. **Recomendada:** renumerar al construir (058 → V74; 059 y 055 toman la siguiente libre cuando
  empiecen) y mezclar la 045 (V73) antes que la 058; no activar `outOfOrder`.

## Permisos y módulos
- `KRALJIC_VER` (ver matriz, lista, etiquetas y proveedores en riesgo) y `KRALJIC_GESTIONAR` (recalcular, corregir,
  umbrales). Ver: ADMIN_SISTEMA, ADMINISTRADOR, ADMIN_COMPRAS, COMPRADOR, APROBADOR (ve la etiqueta al aprobar) y
  AUDITOR. Gestionar: ADMIN_SISTEMA (D25), ADMINISTRADOR y ADMIN_COMPRAS. Módulo `COMPRAS`. Botones con
  `conPermiso` (053). La ruta sugerida usa el permiso que ya existe de las ofertas de contrato (`CONTRATO_OFERTAS`) y
  el cronograma el del reabastecimiento (`REABASTECIMIENTO_VER`).

## Criterios de aceptación
Entrega A:
- [x] Un producto en el 80 % del gasto, con un solo proveedor y más de 15 días de entrega queda estratégico.
- [x] Uno de gasto bajo con 3 proveedores y entrega en 3 días queda rutinario.
- [x] Una orden con nueva versión cuenta una sola vez en el gasto; una cancelada o rechazada no cuenta.
- [x] Un agrupador suma el gasto de sus variantes y cada variante tiene su propia clase ABC-XYZ (D39).
- [x] Una corrección manual no cambia con el recálculo; la auditoría la registra.
- [x] Un proveedor borrado o suspendido no cuenta como fuente.
- [x] ABC-XYZ de un caso armado a mano coincide.
- [x] Dos recálculos seguidos dejan una sola clasificación vigente por producto.
- [x] Una empresa no ve ni cambia la clasificación de otra (prueba de fuga).

Entrega B:
- [ ] Con 3 días de seguridad de la empresa, AY y BZ usan 5, AZ 6 y AX 3; un producto con días propios los conserva
  y uno sin clasificación sigue como hoy (D48).
- [ ] Un CZ sale "bajo pedido": sobre su mínimo pide 0 y no entra en el aviso diario; bajo el mínimo pide solo hasta
  el mínimo; "Elegir todos" lo salta (D51).
- [ ] Quien no tiene `KRALJIC_VER` ve el plan sin ABC-XYZ ni cuadrante (la seguridad por clase sí se aplica).
- [ ] La ruta sugerida coincide con lo que permite la orden directa: un contrato con proveedor suspendido da
  `puedeEmitirse = false` y la ruta dice "Crear RFQ"; con el proveedor habilitado dice "Orden por contrato" y la
  orden directa se emite.
- [ ] El cronograma muestra en su mes la próxima compra de cada producto (las urgentes en el actual, también las que
  hoy están en OK) con valor y total por mes calculados por Java, y los contratos activos que vencen; una empresa
  no ve los de otra (prueba de fuga).
- [ ] Revisado en Docker con la demo de 12 meses: hay productos en los cuatro cuadrantes y en AX, AZ y CZ (D52 y D53).

## Fuera de alcance
- Pesos de RFQ y evaluación por cuadrante (059). Indicadores por cuadrante (filtro de la 057).
- Clasificación por sede (es de toda la empresa). Elegir el cuadrante en el formulario de crear producto.
- Proyectar compras repetidas en el cronograma (solo la próxima de cada producto).
