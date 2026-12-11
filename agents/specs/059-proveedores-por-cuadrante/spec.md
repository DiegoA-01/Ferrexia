# 059 - Proveedores por cuadrante: calificación ponderada, plan de mejora, observación y preparación de la negociación

**Estado:** Aprobada (2026-12-11; reescrita ese día con alcance recortado) · **Rama:** `feature/proveedores-por-cuadrante`
(desde `develop` a146b3f) · **Responsable:** DiegoA-01 (antes Martin; la persona la reasignó el 2026-12-11) ·
**Depende de:** 058 (cuadrante por producto, ya mezclada), 051 (avisos al proveedor), 054 T6 (la cierra esta spec) ·
**No depende de:** 055 (el aviso sale por el registro de la 051 y por correo si ya está activo) ni 057 ·
**Origen:** guía de compras estratégicas, partes 1C y 4; prioridades 4, 8 y 11 · **Migración:** V78 (reservada el
2026-12-11) · **Decisiones:** D43, D44, D60, D61 y D62 tomadas el 2026-12-11 (todas la opción a, la recomendada); D41 no
aplica en esta entrega; D42 ya es el comportamiento

## Regla del recorte (persona, 2026-12-11)
"Lo que no está y no choca, lo hacemos; lo que choca o ya está, no lo hacemos."

| Parte de la propuesta original | Qué pasa | Por qué |
|---|---|---|
| A. Pesos para **comparar cotizaciones** por cuadrante y cuadrante de la RFQ (D41) | **Sale** (fase siguiente) | Choca: todo el código asume una sola matriz activa por empresa (`PesosService.entidadVigente()` y `cambiar()` desactivan la activa; `AnalisisService` la toma sin cuadrante; el alta de empresa la siembra con `cambiar`). Meter el cuadrante obliga a rehacer esos tres puntos y la pantalla de pesos. |
| Cuadrante de cada producto | **Ya está** (058), se reutiliza | `ClasificacionService.cuadrantesDe` es el único lugar que lo decide. |
| Aviso al proveedor | **Ya está** (051), se reutiliza | `AvisoProveedorService.avisar` (correo si tiene y el evento lo permite; si no, texto para WhatsApp). |
| Indicadores sin datos no cuentan | **Ya está**, es la base del reparto | `IndicadoresEvaluacion` guarda `null` y `score()` los salta. |
| Aviso de proveedor no habilitado en la RFQ | **Ya está** (PR #88) | `rfq-nueva.html`; solo se le suma la razón "en observación". |
| D42: no recalcular el pasado | **Ya está** | La evaluación guarda su puntaje al registrarse y nadie lo recalcula. |
| B. Pesos para **calificar proveedores** por cuadrante, puntaje ponderado y mínimo | **Entra** | No existe: la evaluación es un promedio simple sin tabla de pesos; no choca con `config_pesos_evaluacion`, que es solo de cotizaciones. |
| C. Plan de mejora, periodos, "en observación", invitación sin observados, 054 T6 | **Entra** | No existe. |
| D. Precio objetivo y máximo internos, checklist de negociación, sin segunda ronda | **Entra** | No existe. |
| Calendario de evaluaciones y percepción del proveedor | **Entra** | No existe. Se llama **calendario de evaluaciones** para no confundirlo con el **cronograma de reabastecimiento** de la 058. |

## Objetivo
Que calificar a un proveedor dependa de **qué tan crítico es lo que se le compra** (en estratégicos pesa más la
entrega y la calidad; en apalancados, el precio) y que la calificación tenga consecuencias: puntaje mínimo, plan de
mejora, proveedores en observación que no se invitan solos, y una RFQ que llega preparada a la negociación.

## Por empresa (D54)
Cada sede es una empresa aparte del grupo del cliente. Pesos, puntaje mínimo, plantilla del checklist, periodos,
planes de mejora, marcas "en observación", revisiones y percepción son **de cada empresa**: una sede no ve ni hereda
los de otra, aunque sean del mismo grupo y del mismo proveedor (el proveedor también es por empresa).

## Comportamiento

### Parte B: calificación ponderada y puntaje mínimo
1. **Pesos para calificar proveedores** por cuadrante: puntualidad, cantidad, calidad, precio, respuesta e
   incidencias. Cada cuadrante suma 100 y se versiona (cambiar crea una versión nueva; la anterior queda como
   histórico). Valores iniciales: **D60**.
2. En pantalla se llaman "Pesos para calificar proveedores", separados de los existentes "Pesos para comparar
   cotizaciones" (que no cambian).
3. Al cerrar la recepción, la evaluación toma el **cuadrante más crítico** de los productos de la orden
   (estratégico > cuello de botella > apalancado > rutinario) y calcula el puntaje con los pesos vigentes de ese
   cuadrante. Si un indicador no tiene datos, su peso se reparte en proporción entre los demás. Si ningún producto de
   la orden está clasificado, el puntaje es el promedio simple de hoy.
4. Cada evaluación guarda el cuadrante y la versión de pesos que usó (como el análisis guarda su matriz). Las
   evaluaciones anteriores conservan su puntaje (D42).
5. **Puntaje mínimo** por empresa (D61), editable y auditado.

### Parte C: periodos, plan de mejora y "en observación"
6. **Periodo** (D62): al cerrar cada periodo, el sistema calcula el puntaje del periodo de cada proveedor con las
   evaluaciones nuevas (las de la regla de esta spec). Queda guardado con el mínimo que estaba vigente.
7. Puntaje del periodo bajo el mínimo y sin plan abierto ⇒ el sistema **abre un plan de mejora** (hallazgo con los
   indicadores más bajos) y avisa a compras.
8. Plan de mejora: hallazgo, acción, responsable, fecha de compromiso y estado (abierto, en curso, cumplido,
   incumplido). Un solo plan abierto o en curso por proveedor. Se ve en la ficha del proveedor.
9. **Comunicar el plan:** el jefe de compras lo envía con "Comunicar al proveedor"; sale por el registro de avisos de
   la 051 (correo si tiene y está activo; si no, texto copiable para WhatsApp). El proveedor solo recibe qué mejorar (sus
   indicadores más bajos), la acción y la fecha: **nunca** el cuadrante, los pesos, el mínimo ni datos de otros proveedores.
10. **En observación (D43):** dos periodos evaluados seguidos bajo el mínimo marcan al proveedor "en observación".
    Efectos:
    - La invitación automática por categoría de la RFQ **no lo incluye**.
    - Si el solicitante lo eligió en la solicitud, la RFQ no lo invita sola y muestra el aviso "en observación".
    - Invitarlo a mano exige el permiso `PROVEEDOR_OBSERVACION_AUTORIZAR` y una justificación; queda en la auditoría
      y en la invitación. Una RFQ no se abre con un invitado en observación sin esa autorización.
    - Se quita a mano (con motivo, auditado) o sola cuando su plan está cumplido y un periodo posterior pasa el
      mínimo.
11. **054 T6:** al elegir proveedores en la solicitud, la lista muestra desde ese momento quién no se podría invitar y
    por qué (sin la categoría de los productos o en observación). Elegir uno sin la categoría se rechaza al guardar;
    uno en observación se permite con aviso (la autorización se da en la RFQ).
12. **Calendario de evaluaciones:** el cuadrante del proveedor es el más crítico de sus evaluaciones del último año.
    Estratégicos y cuello de botella se revisan cada mes, apalancados cada trimestre y rutinarios cada semestre. Lista
    de "revisiones pendientes" para el jefe de compras; registrar una revisión deja nota, fecha y quién.
13. **Percepción del proveedor** (núcleo, desarrollo, explotar, molestia): se registra con la revisión, solo en
    proveedores estratégicos o de cuello de botella. Interna.

### Parte D: preparar la negociación (sin segunda ronda)
14. **Precio objetivo y precio máximo** por línea de la RFQ, internos, por unidad del producto, sin impuesto y con
    descuento (la misma base del precio normalizado de las cotizaciones). Se fijan en borrador o abierta; desde que
    cierra no cambian. **Nunca** salen en la página del enlace del proveedor ni en ninguna respuesta pública o del
    portal (sobre cerrado). Cerrada la RFQ, la pantalla marca las ofertas por encima del máximo (lo calcula Java).
15. **Checklist de negociación:** plantilla por empresa (ítems generales y por cuadrante). Al abrir la RFQ se copia el
    checklist con los ítems generales y los del cuadrante más crítico de sus productos (solo para elegir ítems; la
    RFQ no guarda cuadrante ni cambia los pesos del análisis). Cada ítem marcado guarda quién y cuándo.
16. **D44:** no hay segunda ronda de ofertas.

## Decisiones
- **D41** (cuadrante de una RFQ con varios productos): **no aplica en esta entrega**; vuelve con la parte A.
- **D42** (no recalcular el pasado): ya es el comportamiento del código; se confirma al aprobar.
- **D43 ¿"En observación" es estado o marca?** (a) **marca** en el proveedor (sigue HABILITADO; solo cambia la
  invitación) — recomendada: no toca `EstadoProveedor`, ni `puedeOperar()`, ni las órdenes y contratos vigentes;
  (b) estado nuevo `EN_OBSERVACION`: obliga a revisar cada `switch`/consulta por estado (habilitados de categoría,
  órdenes, contratos, portal, exportación) y a decidir si puede recibir órdenes.
- **D44 ¿Segunda ronda de negociación?** (a) **no en esta spec** — recomendada: el enlace es de un solo uso y el sobre
  cerrado ya está probado; una segunda ronda necesita enlaces nuevos solo para finalistas, reglas de vencimiento y
  otra pantalla; sería una spec aparte; (b) sí, con un enlace nuevo por finalista.
- **D60 ¿Pesos iniciales para calificar proveedores y cómo se guardan?** Recomendada: (a) una tabla nueva versionada
  (fila por empresa, cuadrante y versión, seis columnas que suman 100), sembrada para todas las empresas y en el alta,
  con estos valores (editables por empresa):

  | Indicador | Estratégico | Cuello de botella | Apalancado | Rutinario |
  |---|---|---|---|---|
  | Puntualidad | 25 | 30 | 15 | 20 |
  | Cantidad | 15 | 25 | 15 | 20 |
  | Calidad | 25 | 20 | 15 | 10 |
  | Precio | 10 | 5 | 35 | 20 |
  | Respuesta | 15 | 10 | 10 | 15 |
  | Incidencias | 10 | 10 | 10 | 15 |

  Alternativas: (b) mismos valores, fijos en el código (sin pantalla ni versión); (c) reutilizar
  `config_pesos_evaluacion` con un tipo: **choca** (una sola versión activa por empresa) y se descarta.
- **D61 ¿Puntaje mínimo?** Recomendada: (a) **70** por empresa, editable de 0 a 100 con permiso y auditado; el periodo
  guarda el mínimo con que se juzgó. Alternativas: (b) 70 fijo; (c) un mínimo por cuadrante (más fino, cuatro
  números más que explicar).
- **D62 ¿Qué es un periodo?** Recomendada: (a) el **mes calendario**; solo cuentan los meses con al menos una
  evaluación nueva, y "dos seguidos" son los dos últimos meses evaluados (un mes sin compras ni rompe ni suma).
  Alternativas: (b) la frecuencia del calendario de cada cuadrante (mes, trimestre o semestre: un rutinario tardaría
  un año en quedar en observación); (c) mes calendario y un mes sin evaluaciones rompe la racha (un proveedor malo al
  que se le compra cada dos meses nunca quedaría en observación).

## Permisos y módulos
- Nuevos (todos también para **ADMIN_SISTEMA**, D25): `PESOS_PROVEEDOR_GESTIONAR` (pesos de calificación, mínimo y
  plantilla del checklist), `PLAN_MEJORA_GESTIONAR` (planes, revisiones, percepción, quitar la marca, procesar un
  periodo), `PROVEEDOR_OBSERVACION_AUTORIZAR` (invitar a un proveedor en observación). Por defecto también para
  ADMINISTRADOR y ADMIN_COMPRAS.
- Se reutilizan `PROVEEDOR_VER` (ver pesos, planes, periodos y calendario), `RFQ_VER` y `RFQ_GESTIONAR` (precios
  internos y checklist), `SOLICITUD_GESTIONAR` (lista de elegibles).
- Módulos: `PROVEEDORES` (pesos, planes, calendario) y `RFQ_COTIZACIONES` (precios y checklist). Botones con
  `conPermiso` (053).
- Eventos de notificación nuevos: `PLAN_MEJORA_ABIERTO` y `PROVEEDOR_EN_OBSERVACION` (internos, a compras) y
  `PLAN_MEJORA_COMUNICADO` (aviso al proveedor).

## Glosario (052)
Se agregan a `agents/glosario.md` solo los términos de esta spec (pesos para calificar proveedores, puntaje del
periodo, puntaje mínimo, plan de mejora, en observación, calendario de evaluaciones, percepción, precio objetivo,
precio máximo, checklist de negociación). La 057 de Martin también toca el glosario: esta spec no depende de ella; si
las dos llegan, se mezclan las entradas sin cambiar las ajenas.

## Criterios de aceptación
- [ ] Una evaluación nueva usa los pesos del cuadrante más crítico de la orden y guarda cuadrante y versión; un
      indicador sin datos reparte su peso; una orden sin productos clasificados usa el promedio simple; las
      evaluaciones viejas no cambian.
- [ ] Un periodo bajo el mínimo abre un plan de mejora (uno solo abierto por proveedor); dos periodos evaluados
      seguidos bajo el mínimo marcan "en observación"; plan cumplido y periodo sobre el mínimo la quitan.
- [ ] El plan comunicado aparece en el registro de avisos del proveedor sin cuadrante, pesos ni mínimo.
- [ ] Un proveedor en observación no se invita solo; invitarlo exige permiso y justificación y queda auditado; la RFQ
      no se abre con un observado sin autorizar.
- [ ] La solicitud muestra la razón de cada proveedor no invitable y rechaza al que no tiene la categoría (054 T6).
- [ ] El precio objetivo y el máximo no aparecen en `/api/publico/cotizar/...` ni en el portal (prueba explícita); no
      cambian con la RFQ cerrada; las ofertas sobre el máximo se marcan.
- [ ] El checklist se copia al abrir la RFQ y guarda quién marcó cada ítem.
- [ ] El calendario lista las revisiones pendientes por cuadrante; la percepción solo se acepta en estratégicos y
      cuello de botella.
- [ ] Una empresa (incluida otra sede del mismo grupo) no ve pesos, periodos, planes, marcas, revisiones, precios
      internos ni checklist de otra (`AislamientoEmpresasTest`).
- [ ] Revisado en Docker con el Dueño y el jefe de compras.

## Fuera de alcance / fase siguiente
- **Parte A: pesos para comparar cotizaciones por cuadrante y cuadrante de la RFQ (D41).** Choca con el modelo de una
  sola matriz activa por empresa (`PesosService` líneas 69 y 94, `AnalisisService.entidadVigente()` línea 126,
  `EmpresaAltaService` línea 146). Necesita su propia spec: vigente por (empresa, cuadrante) con caída a la general,
  `cambiar` por cuadrante, el análisis pasando el cuadrante y la pantalla de pesos con pestañas.
- Segunda ronda de negociación (D44). Correo y WhatsApp reales (055). Indicadores de compras (057).
- Mínimo por cuadrante (D61 c) y periodos por frecuencia del calendario (D62 b).
