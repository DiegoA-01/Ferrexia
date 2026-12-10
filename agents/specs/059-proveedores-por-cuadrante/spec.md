# 059 - Proveedores por cuadrante: pesos, evaluación ponderada, plan de mejora y negociación

**Estado:** Propuesta (2026-12-03) · **Rama:** `spec/compras-estrategicas` (la construcción, en una rama `feature/` propia) · **Depende de:** 058
(cuadrantes), 051 (avisos), 054 T6; 055 para que el plan de mejora salga por correo · **Responsable:** por asignar ·
**Origen:** guía de compras estratégicas, partes 1B, 1C y 4; prioridades 2, 4, 8 y 11 · **Migración:** V78 o la siguiente
libre al empezar (D50) · **Decisiones:** D41 a D44

## Objetivo
Que la forma de elegir y calificar proveedores dependa de **qué tan crítico es lo que se compra**: en estratégicos
pesa más la entrega y la calidad; en apalancados, el precio. Y que calificar tenga consecuencias: puntaje mínimo, plan
de mejora y proveedores en observación.

## Dos sistemas de pesos que siguen separados
La guía los mezcla; en Ferrexia son dos cosas distintas y así se quedan, con nombres claros en pantalla:
| En pantalla | Para qué | Criterios | Dónde vive |
|---|---|---|---|
| **Pesos para comparar cotizaciones** | Ranking del análisis de una RFQ | Precio, entrega, garantía, historial, calidad, riesgo | `config_pesos_evaluacion` (existe) + columna cuadrante |
| **Pesos para calificar proveedores** | Puntaje de cada evaluación de una orden recibida | Puntualidad, cantidad, calidad, precio, respuesta, incidencias | Tabla nueva por cuadrante |

## Comportamiento

### Parte A: pesos de RFQ por cuadrante
1. La matriz de pesos para comparar cotizaciones puede tener una versión general y una por cuadrante. Cada una suma
   100 y se versiona como hoy. Sin versión del cuadrante vale la general.
2. **Cuadrante de la RFQ (D41):** al crear la RFQ se propone el cuadrante de la línea de mayor valor estimado; si hay
   empate, el más crítico (estratégico > cuello de botella > apalancado > rutinario). El comprador lo puede cambiar
   mientras la RFQ esté en borrador. Queda guardado en la RFQ.
3. El análisis usa los pesos del cuadrante de la RFQ y guarda la versión que usó (como hoy). Los análisis anteriores no
   cambian.

### Parte B: evaluación ponderada y puntaje mínimo
4. Pesos para calificar proveedores por cuadrante (tabla inicial de la guía, cada columna suma 100). Si un indicador
   no tiene datos, su peso se reparte entre los demás.
5. Una evaluación usa el cuadrante más crítico de los productos de la orden.
6. **Solo hacia adelante (D42):** las evaluaciones ya guardadas conservan su puntaje; las nuevas usan la fórmula
   ponderada. El "historial" del análisis de RFQ toma lo que haya guardado.
7. Puntaje mínimo por empresa (70). Debajo del mínimo en el período, el sistema abre un **plan de mejora**.

### Parte C: plan de mejora y proveedores en observación
8. Plan de mejora: hallazgo, acción, responsable, fecha y estado (abierto, en curso, cumplido, incumplido). Se ve en la
   ficha del proveedor.
9. **Sin portal (D14, spec 031):** el plan se comunica por el registro de avisos de la 051 (texto copiable y WhatsApp)
   y por correo cuando exista la 055. El proveedor nunca ve el cuadrante ni datos internos.
10. **En observación (D43):** dos períodos seguidos bajo el mínimo marcan al proveedor "en observación" (marca, no
    estado nuevo). Efecto:
    - La invitación automática por categoría **no lo incluye**.
    - Si el solicitante lo eligió, la RFQ lo muestra con aviso; incluirlo exige justificación y el permiso
      `PROVEEDOR_OBSERVACION_AUTORIZAR`, y queda en la auditoría.
    - Se quita a mano (con motivo) o sola cuando el plan de mejora se cumple y el siguiente período pasa el mínimo.
11. **Mismo arreglo para la 054 T6:** al elegir proveedores en la solicitud, los que la RFQ no podría invitar (no
    habilitados, sin la categoría o en observación) se muestran desde ese momento con la razón.
12. **Cronograma de evaluaciones** por cuadrante: estratégicos y cuello de botella cada mes, apalancados cada
    trimestre, rutinarios cada semestre; lista de "evaluaciones pendientes" para el jefe de compras.
13. **Percepción del proveedor:** campo cualitativo en la ficha (núcleo, desarrollo, explotar, molestia), solo para
    estratégicos y cuello de botella.

### Parte D: preparar la negociación (sin segunda ronda)
14. **Precio objetivo y precio máximo** por línea de la RFQ, internos. **Nunca** salen en la página del enlace ni en
    la API pública (sobre cerrado). El análisis marca las ofertas por encima del máximo.
15. **Checklist de negociación** por cuadrante (plantilla editable por empresa) en la RFQ; queda marcado quién lo
    completó.
16. **D44:** no hay segunda ronda de ofertas en esta spec. Si se pide, será una spec aparte (enlace nuevo solo para
    finalistas, con sus reglas de un solo uso).

## Decisiones
- **D41 ¿Cuadrante de una RFQ con varios productos?** Recomendada: la línea de mayor valor estimado, desempate por la
  más crítica, editable en borrador.
- **D42 ¿El puntaje ponderado recalcula el pasado?** Recomendada: no, solo hacia adelante.
- **D43 ¿"En observación" es estado o marca?** Recomendada: marca, con las reglas de invitación de arriba.
- **D44 ¿Segunda ronda de negociación?** Recomendada: no por ahora.
- Además, aprobar o ajustar las tablas de pesos de la guía y el mínimo de 70.

## Permisos y módulos
- Se reutiliza `PESOS_EVALUACION_GESTIONAR` para los pesos de cotizaciones. Nuevos: `PESOS_PROVEEDOR_GESTIONAR`,
  `PLAN_MEJORA_GESTIONAR`, `PROVEEDOR_OBSERVACION_AUTORIZAR`, todos también en **ADMIN_SISTEMA** (V64). Módulos
  `PROVEEDORES` y `RFQ_COTIZACIONES`. Botones con `conPermiso` (053).

## Criterios de aceptación
- [ ] Una RFQ de cuadrante apalancado usa los pesos de apalancados; sin ellos, los generales; el análisis guarda la versión.
- [ ] La evaluación nueva usa pesos del cuadrante; las viejas no cambian.
- [ ] Bajo el mínimo se abre un plan de mejora; dos períodos bajo el mínimo marcan "en observación".
- [ ] Un proveedor en observación no se invita solo; incluirlo exige permiso y justificación, y queda auditado.
- [ ] El precio objetivo y el máximo no aparecen en `/api/publico/cotizar/...` (prueba explícita).
- [ ] Una empresa no ve pesos, planes ni marcas de otra.
- [ ] Revisado en Docker con el Dueño y el jefe de compras.

## Fuera de alcance
- Segunda ronda de negociación (D44). Correo real (055). Indicadores (057).
