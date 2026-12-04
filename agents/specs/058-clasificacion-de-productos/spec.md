# 058 - Clasificación de productos: Kraljic, ABC-XYZ y ruta de compra

**Estado:** Propuesta (2026-12-03) · **Rama:** `spec/compras-estrategicas` (la construcción, en una rama `feature/` propia) · **Depende de:** 026, 028
(variantes), 046 (borrado lógico), 033 (proveedores por categoría) · **Responsable:** por asignar · **Origen:** guía de
compras estratégicas, partes 1A, 1B, 2 y 4; prioridades 1, 5, 7 y 9 · **Migración:** V71 (a reservar) ·
**Decisiones:** D39 (unidad que se clasifica), D40 (umbrales iniciales)

## Objetivo
Que Ferrexia **recomiende cómo comprar** cada producto, en vez de solo registrar compras. Cada producto queda en un
cuadrante de la Matriz de Kraljic (estratégico, apalancado, cuello de botella, rutinario) y en una clase ABC-XYZ, y
con eso el sistema muestra la estrategia, sugiere la ruta de compra y avisa cuando un producto crítico depende de un
solo proveedor.

## Cómo se calcula (sin pedirle nada nuevo al usuario)
- **Impacto económico:** participación del producto en el gasto de compras de los últimos 12 meses
  (`orden_compra_linea.subtotal`, órdenes no anuladas ni rechazadas). Impacto alto si entra en el 80 % acumulado.
- **Riesgo de suministro (0 a 100):**
  | Factor | Fuente | Peso | Regla |
  |---|---|---|---|
  | Proveedores activos de la categoría | `proveedor_categoria`, solo **HABILITADOS y no borrados** (V68) | 40 | 1 = 40, 2 = 24, 3 o más = 8 |
  | Plazo de entrega | `producto.plazo_entrega_dias` o el de la empresa (V26) | 30 | más de 15 días hábiles = 30, 6 a 15 = 18, hasta 5 = 6 |
  | Cumplimiento histórico | `evaluacion_proveedor` (puntualidad y cantidad) | 20 | 20 × (100 − cumplimiento promedio) / 100 |
  | Sin sustituto o importado | marca nueva `producto.sin_sustituto` | 10 | 10 si está marcado |
  Riesgo alto si el puntaje es 50 o más.
- **ABC:** valor de las salidas de 12 meses (kardex × costo promedio, V36): A = 80 %, B = siguiente 15 %, C = último 5 %.
- **XYZ:** coeficiente de variación de las salidas por semana: X < 0,5; Y de 0,5 a 1; Z > 1.
- Umbrales guardados por empresa (D40).

## Comportamiento
1. **Recálculo** el primer día de cada mes en la madrugada (empresa por empresa) y botón "Recalcular ahora".
   Cada recálculo cierra la clasificación vigente y crea una nueva, para guardar la historia.
2. **Corrección manual** del cuadrante con justificación obligatoria; queda en la auditoría y el recálculo no la pisa
   hasta que alguien la quite.
3. **Producto sin historial** (menos de 3 compras): rutinario provisional, salvo que el comprador lo clasifique a mano.
   Al crear un producto nuevo el comprador puede elegir el cuadrante provisional.
4. **Pantalla Matriz de Kraljic** (Compras): matriz 2×2 con número de productos y gasto por cuadrante; al hacer clic,
   la lista. Cada cuadrante muestra objetivo, estrategia y acción (una sola vez, no producto por producto). Exportar
   a Excel y PDF.
5. **El cuadrante se ve donde se decide:** en la solicitud de compra, en la aprobación (solicitud y adjudicación) y en
   el plan de reabastecimiento, como una etiqueta.
6. **Ruta sugerida:** en la solicitud aprobada, si todos sus productos tienen contrato vigente que los cubra, sugiere
   "Orden por contrato" (OC global); si no, "Crear RFQ" (OC puntual). Es solo sugerencia: la orden directa sigue con
   sus reglas actuales (contrato vigente, todos los productos, sin pasar el monto aprobado).
7. **Fuente única:** aviso en la matriz y en el producto cuando un estratégico o cuello de botella tiene un solo
   proveedor activo en su categoría. Meta mínima de proveedores por cuadrante configurable (estratégicos 2, apalancados 3, cuello de botella 2, rutinarios 1).
8. **Riesgo de proveedor:** vista "Proveedores en riesgo" = probabilidad de falla (1 a 3, por cumplimiento e
   incidencias) × impacto (1 a 3, por el cuadrante más crítico que provee). De 6 a 9 = riesgo alto. Sin tabla propia.
9. **Reabastecimiento con ABC-XYZ:** más días de seguridad para AY, AZ y BZ; CZ se marca "comprar bajo pedido". La
   rotación (`ClaseRotacion`) se sigue mostrando, pero **la política de stock la decide ABC-XYZ** para no tener dos
   reglas.
10. **Cronograma de compras:** vista por mes con lo que el reabastecimiento prevé comprar y los contratos que vencen.

## Soluciones a los choques de la guía
- **Migración:** la guía dice V64; la libre es la **V71** (V69 es de la 055 y la V70 se propone para la 057).
- **Proveedores borrados o suspendidos** no cuentan como fuente (V68, estados del proveedor).
- **Variantes (D39):** el gasto se reparte entre variantes; se clasifica el **agrupador** para Kraljic y cada producto
  vendible para ABC-XYZ (el stock vive en la variante).
- **Tareas programadas sin sesión:** el recálculo fija el contexto de cada empresa, como `ReabastecimientoJob`.
- **Demo:** `sembrar_demo.py` necesita 12 meses de órdenes para que la matriz no salga toda "rutinaria".

## Decisiones
- **D39 ¿Qué se clasifica?** Recomendada: el agrupador de variantes en Kraljic (suma el gasto de sus variantes) y el
  producto vendible en ABC-XYZ.
- **D40 ¿Umbrales iniciales?** Recomendada: impacto 80 %, riesgo 50, X < 0,5, Z > 1 y mínimo de proveedores (estratégicos 2, apalancados 3, cuello de botella 2, rutinarios 1);
  editables por empresa.

## Permisos y módulos
- `KRALJIC_VER` y `KRALJIC_GESTIONAR` (recalcular, corregir, umbrales), en ADMIN_COMPRAS (gestionar), COMPRADOR y
  AUDITOR (ver) y **ADMIN_SISTEMA** (V64). Módulo `COMPRAS`. Botones con `conPermiso` (053).

## Criterios de aceptación
- [ ] Un producto en el 80 % del gasto, con un solo proveedor y más de 15 días de entrega queda estratégico.
- [ ] Uno de gasto bajo con 3 proveedores y entrega en 3 días queda rutinario.
- [ ] Una corrección manual no cambia con el recálculo; la auditoría la registra.
- [ ] Un proveedor borrado o suspendido no cuenta como fuente.
- [ ] ABC-XYZ de un caso armado a mano coincide; el reabastecimiento aplica los días de seguridad de su clase.
- [ ] La ruta sugerida coincide con lo que permite la orden directa.
- [ ] Una empresa no ve la clasificación de otra.
- [ ] Revisado en Docker con la demo de 12 meses.

## Fuera de alcance
- Pesos de RFQ y evaluación por cuadrante (059). Indicadores por cuadrante (filtro de la 057, cuando esta exista).
