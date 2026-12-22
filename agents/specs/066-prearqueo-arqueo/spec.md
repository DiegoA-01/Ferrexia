# 066 - Prearqueo a ciegas con semáforo y arqueo final

**Estado:** Aprobada (2026-12-22; D75 a D83 tomadas en (a)) · **Rama de la spec:** `spec/prearqueo-arqueo` (sacada de `develop`) ·
**Construcción:** `feature/prearqueo-arqueo`, sacada de `develop` cuando la spec esté aprobada · **Depende de:** 003,
018, 021, 022, 023, 025, 029, 048 · **Responsable:** DiegoA-01 · **Migración:** V82 (reservada) · **Decisiones:** D75 a
D83 (tomadas en (a)) · **Cambia lo dicho en:** 003 (el cierre pasa a ser prearqueo + arqueo final), 021 (D20, ver D78) y
048 (el turno en arqueo, ver D80)

## Objetivo
Palabras de la persona (2026-12-22): "Hacer un prearqueo y un arqueo. El prearqueo es al final de la jornada, donde se
recalcula cuánto dinero ha ingresado en ventas, con la cantidad que ingresó por efectivo, por tarjeta de crédito o
débito, por transferencia o por cualquier otro medio de pago, con soporte opcional. Cuando todo cuadre se puede hacer el
arqueo directamente. Hoy el cierre de caja no le avisa si falta dinero o no. Hacerlo mejor, sin perder el flujo, muy
profesional e íntegro, sin exponer datos."

Hoy (spec 003, 023) el cajero cuenta una sola vez y el turno se cierra en esa misma petición: si se equivocó al contar
un billete o al sumar los vouchers, la diferencia queda grabada y va a aprobación. Esta spec mete un paso antes del
cierre: el cajero cuenta **a ciegas** todos los medios, el servidor le dice por cada medio solo "Cuadra" o "No cuadra,
vuelve a contar" (sin montos ni signo), y puede recontar lo que no cuadró un número limitado de veces. Después confirma
el **arqueo final**, que cierra el turno; solo entonces ve lo esperado y la diferencia.

## Historias de usuario
- Como cajero, al final de mi jornada quiero contar el efectivo por billete y moneda y escribir el total del cierre del
  datáfono (débito y crédito), de transferencias y de billetera digital, sin ver cuánto debería tener.
- Como cajero, quiero que el sistema me diga en qué medio no cuadro, para volver a contar ese medio antes de cerrar y no
  cargar con una diferencia que era un error de conteo.
- Como cajero, quiero adjuntar, si la tengo, la foto o el PDF del cierre del datáfono o del reporte de transferencias.
- Como cajero, cuando todo cuadra quiero cerrar mi turno con un clic, sin pedir aprobación.
- Como cajero, después de cerrar quiero ver lo esperado, lo contado y la diferencia de cada medio.
- Como supervisor o dueño, quiero ver cada intento de conteo (quién, cuándo, cuánto por medio), lo esperado, la
  diferencia y los soportes, y saber qué medio llegó "sin soporte".
- Como supervisor o dueño, antes de aprobar una diferencia quiero poder hacer mi propio recuento y dejarlo registrado.
- Como dueño, quiero que nadie pueda usar el semáforo para adivinar cuánto debería haber en la caja.

## Flujo paso a paso
1. **Turno abierto (sin cambios).** El cajero vende, registra ingresos y egresos. En "Mi turno" no ve lo esperado
   (D20, sigue igual).
2. **Iniciar el prearqueo.** En "Mi turno", el botón "Cerrar turno" abre ahora la pantalla **Prearqueo**: efectivo por
   billete y moneda (como la 023), y un campo por cada otro medio (tarjeta débito, tarjeta crédito, transferencia,
   billetera digital). Cada medio tiene un botón opcional "Adjuntar soporte" (foto o PDF). Se piden **siempre todos los
   medios**, también los que no tuvieron movimiento (escribir 0), para que la pantalla no revele qué medios se usaron.
3. **Primer intento.** Al enviar, Java calcula lo esperado de cada medio con el libro del turno
   (`CalculoCaja.esperado`), la diferencia contado − esperado y si cada una está dentro de la tolerancia de la empresa
   (D6, D82). Guarda el intento completo (montos incluidos) y responde **solo el semáforo**: por cada medio "Cuadra" o
   "No cuadra"; ningún monto, ningún signo, ningún esperado. Desde este momento el turno queda **En arqueo** (D79): ya no
   se vende ni se mueve efectivo en él.
4. **Todo cuadra.** Aparece "Cerrar turno". Al pulsarlo se hace el **arqueo final**: el turno queda cerrado y cuadrado
   (`requiere_aprobacion = false`), sin aprobación, y el cajero ve la tabla completa (paso 7).
5. **Algo no cuadra.** Los medios en verde quedan fijos; solo los rojos se pueden **recontar**, con un máximo de
   2 recuentos (D75; 3 intentos del cajero en total). Cada recuento se guarda como un intento nuevo y vuelve a responder
   el semáforo. En cualquier momento el cajero puede pulsar "Cerrar con diferencia" en vez de recontar.
6. **Arqueo final con diferencia.** Tras el último intento (o antes, si el cajero lo decide) confirma el arqueo: el
   turno queda cerrado con `requiere_aprobacion = true` ("Por aprobar"), con el conteo del último intento de cada medio,
   y se avisa a supervisores y dueño como hoy (`EventoNotificacion.TURNO_DIFERENCIA`).
7. **Después del arqueo final** (turno cerrado, ya no editable) el cajero ve en "Mi turno" y en el detalle de su turno la
   tabla por medio: esperado, contado, diferencia y total (lo que ya muestra hoy el cierre). Antes, nunca (D78).
8. **Supervisión.** En Cajas y turnos, quien supervisa ve siempre todo: esperado, cada intento con sus montos, la
   diferencia, los soportes y la marca "sin soporte". Antes de aprobar puede hacer un **recuento propio** (D77,
   opcional), que se guarda aparte sin cambiar la diferencia registrada (D81). Aprueba con explicación, como hoy; nadie
   aprueba lo suyo (salvo el dueño, D23/D72).

## Qué ve cada rol en cada momento

| Momento | Cajero (dueño del turno) | Supervisor / dueño (`TURNO_SUPERVISAR`) | Auditor (`TURNO_BUSCAR` sin supervisar) | Otro cajero |
|---|---|---|---|---|
| Turno abierto | Base, retiros, gastos, ingresos (como hoy); **no** esperado ni ventas | Esperado en todo momento (`GET /api/turnos/{id}/esperado`) y libro completo | Libro del turno (como hoy) | Nada (404) |
| En arqueo, tras cada intento | Semáforo por medio (Cuadra / No cuadra), recuentos que le quedan, qué medios tienen soporte. **Sin montos** | Esperado, cada intento con contado, diferencia y semáforo, soportes | Lo mismo que el supervisor, solo lectura | Nada (404) |
| Cerrado y cuadrado | Tabla completa: esperado, contado, diferencia y total por medio; sus intentos | Todo | Todo, solo lectura | Nada (404) |
| Cerrado "Por aprobar" | Tabla completa y sus intentos; el recuento del supervisor no | Todo, más "Recontar" y "Aprobar" (no en su propio turno) | Todo, solo lectura | Nada (404) |
| Aprobado | Tabla completa, sus intentos y la explicación | Todo, incluido el recuento | Todo, solo lectura | Nada (404) |

"Supervisa" es lo que ya usa `TurnoService.supervisa()` (`TURNO_BUSCAR`); ver lo esperado de un turno abierto sigue
atado a `TURNO_SUPERVISAR` ("Aprobar diferencias y ver lo esperado de caja", V43). No se crea un permiso "ver esperado"
aparte: es ese.

## Reglas
1. **Java calcula todo el dinero.** Esperado, total del efectivo por denominación, diferencias, tolerancia y semáforo los
   calcula `CalculoCaja` con `BigDecimal` (2 decimales, `HALF_UP`). La pantalla no calcula ni compara nada contra lo
   esperado; el subtotal por billete que ya muestra la 023 es solo ayuda de digitación y el servidor vuelve a sumar.
2. **Ciego de verdad.** La respuesta del prearqueo (y su consulta) **nunca** lleva montos: ni esperado, ni contado, ni
   diferencia, ni signo, ni "cerca / lejos". Es el mismo contrato para todos los roles (también el dueño: él ve los
   montos por las consultas de supervisión, no por el semáforo). Los mensajes de error tampoco llevan montos.
3. **El semáforo no sirve para adivinar.** Los intentos se cuentan **en la base, por turno** (no por sesión ni por
   pestaña); el límite no se reinicia al salir, recargar o pasar el turno a otra persona; un medio en verde no se vuelve
   a mandar (`MEDIO_YA_CUADRA`); se piden todos los medios en el primer intento; el turno no vuelve a "Abierto" (D79), así
   que no se puede vender para mover el esperado y volver a probar.
4. **Todo intento queda guardado**: conteo por medio, conteo por denominación del efectivo, esperado y diferencia del
   momento, semáforo, quién, cuándo y observación. No se edita ni se borra. Cada intento, cada soporte, el arqueo final y
   el recuento del supervisor van a la `auditoria`.
5. **La diferencia oficial es la del arqueo final** (último conteo de cada medio) y no cambia después (003); el recuento
   del supervisor se guarda a su lado (D81).
6. **Nadie aprueba lo suyo**, ni recuenta lo suyo: el recuento del supervisor no se permite en su propio turno (dueño
   incluido; él ya contó). La autoaprobación del dueño (D23/D72, `DuenoVinculos.sesionEsDueno()`) no cambia.
7. **Aislamiento.** Las tres tablas nuevas llevan `empresa_id` con `@TenantId`; la empresa sale del JWT. El cajero solo
   ve su turno: el de otro cajero o de otra empresa responde 404. Toda consulta nativa (reportes, cuadre diario) lleva
   `empresa_id` a mano. Prueba de fuga en `AislamientoEmpresasTest` por cada tabla y endpoint nuevo.
8. **Doble permiso.** Todo endpoint nuevo lleva `@RequiereModulo(Modulos.CAJA)` (de la clase `TurnoController`) y
   `@RequierePermiso`; "nadie autoriza lo suyo" y "turno ajeno solo con `TURNO_OPERAR_AJENO`" van en el Service
   (`TurnoService.abiertoOperable`).
9. **Soportes**: opcionales por medio (D76), solo PDF, PNG, JPEG o WEBP, validados por firma de archivo (`TipoArchivo`)
   y guardados por `DocumentoService` en el almacenamiento de la empresa. El supervisor ve "sin soporte" en los medios
   distintos del efectivo con monto contado mayor que 0 y sin archivo.

## Modelo de datos propuesto (V82)
- **`turno_caja`**:
  - `estado` suma `EN_ARQUEO` (`ENUM('ABIERTO','EN_ARQUEO','CERRADO','APROBADO')`).
  - Las columnas generadas `abierto_caja` y `abierto_cajero` pasan a valer el id también en `EN_ARQUEO`
    (`IF(estado IN ('ABIERTO','EN_ARQUEO'), …)`), para que la caja y el cajero sigan ocupados mientras dura el arqueo
    (los índices únicos `uq_turno_abierto_caja` y `uq_turno_abierto_cajero` se rehacen sobre ellas).
  - `arqueo_iniciado_en DATETIME NULL`.
  - Las columnas de cierre que ya existen (`contado_*`, `esperado_*`, `diferencia`, `diferencias`,
    `conteo_denominaciones`) se siguen llenando en el arqueo final con el último conteo de cada medio: los reportes
    (009, 023, 034, 040) no cambian.
- **`turno_arqueo_intento`** (nueva): `id`, `empresa_id`, `turno_id`, `origen ENUM('CAJERO','SUPERVISOR')`, `numero`
  (1, 2, 3… por turno y origen), `contado_por_usuario_id`, `conteo_denominaciones JSON NULL`, `observacion
  VARCHAR(500) NULL`, `todo_cuadra TINYINT(1)`, `creado_en`. Único `(empresa_id, turno_id, origen, numero)`; claves
  foráneas a `empresa`, `turno_caja` y `usuario`; índice `(empresa_id, turno_id)`.
- **`turno_arqueo_medio`** (nueva): `id`, `empresa_id`, `intento_id`, `medio` (mismo ENUM que
  `movimiento_caja.medio_pago`), `contado DECIMAL(18,2)`, `esperado DECIMAL(18,2)`, `diferencia DECIMAL(18,2)`, `cuadra
  TINYINT(1)`, `recontado TINYINT(1)` (1 si se escribió en este intento, 0 si se arrastró de uno anterior en verde).
  Una fila por medio y por intento; único `(intento_id, medio)`; `CHECK (contado >= 0)`.
- **`turno_arqueo_soporte`** (nueva): `id`, `empresa_id`, `turno_id`, `medio`, `documento_id`, `subido_por_usuario_id`,
  `creado_en`. El archivo vive en `documento` (ya tiene `empresa_id`, V17) con `entidad_tipo = 'TURNO_CAJA'` y
  `entidad_id` = el turno. Varios soportes por medio, ninguno obligatorio.
- Sin permisos nuevos (se usan `TURNO_OPERAR`, `TURNO_OPERAR_AJENO`, `TURNO_SUPERVISAR`, `TURNO_VER`, `TURNO_BUSCAR`).
  `auditoria.accion` y `documento.entidad_tipo` son `VARCHAR`: las acciones y la entidad nuevas no necesitan migración.

## Endpoints propuestos (todos en `TurnoController`, `/api/turnos`, módulo `CAJA`)

| Método y ruta | Permiso | Qué hace |
|---|---|---|
| `POST /{id}/prearqueo` | `TURNO_OPERAR` (+ `TURNO_OPERAR_AJENO` en el Service si el turno es de otro) | Registra un intento. Primer intento: todos los medios (efectivo por denominación o total, como `CerrarTurnoRequest`); pasa el turno a `EN_ARQUEO`. Recuento: solo los medios en rojo. Responde el semáforo. Errores: `TURNO_NO_ABIERTO`, `INTENTOS_AGOTADOS`, `MEDIO_YA_CUADRA`, `FALTAN_MEDIOS`, `CONTADO_NEGATIVO` |
| `GET /{id}/prearqueo` | `TURNO_OPERAR` (mismo control) | El semáforo del último intento, para retomar tras recargar o volver otro día |
| `POST /{id}/arqueo` | `TURNO_OPERAR` (mismo control) | Arqueo final: cierra con el último conteo de cada medio, guarda esperado y diferencias en `turno_caja`, marca si requiere aprobación, avisa si hay diferencia. Solo desde `EN_ARQUEO`. Responde el turno cerrado completo (`TurnoResponse`) |
| `POST /{id}/soportes` (multipart: `medio`, `archivo`) | `TURNO_OPERAR` (mismo control; también el supervisor antes de aprobar) | Adjunta un soporte; turno `ABIERTO`, `EN_ARQUEO` o "Por aprobar" |
| `GET /{id}/arqueo` | `TURNO_VER` | Detalle del arqueo: intentos con montos, recuento del supervisor y soportes. El cajero solo el suyo y solo con el turno cerrado; quien supervisa, siempre. Si no, 404 |
| `POST /{id}/recuento` | `TURNO_SUPERVISAR` | Recuento propio del supervisor sobre un turno "Por aprobar" que no es suyo; se guarda como intento `SUPERVISOR` con su diferencia, sin cambiar la oficial |
| `POST /{id}/cerrar` (existe) | sin cambio de permiso | Se conserva como "arqueo directo" (D83): solo desde `ABIERTO`, guarda un intento 1 y cierra en la misma petición. La pantalla deja de usarlo |

El semáforo (`SemaforoArqueoResponse`) lleva solo: `turnoId`, `estadoTurno`, `intento`, `recuentosRestantes`,
`todoCuadra` y una lista `{medio, resultado: CUADRA | NO_CUADRA, tieneSoporte}` con los cinco medios. Ningún
`BigDecimal`.

## Qué se reutiliza del código actual
- `backend/src/main/java/com/proyecto/supply_core/caja/service/CalculoCaja.java`: `esperado`, `contado`, `diferencias`,
  `total` y `requiereAprobacion` (el semáforo de un medio es `|diferencia| <= tolerancia`, la misma regla).
- `backend/src/main/java/com/proyecto/supply_core/caja/service/TurnoService.java`: `cerrar` se parte en "registrar
  intento" y "arqueo final"; `abiertoOperable` (turno propio o ajeno con permiso, bloqueo pesimista), `efectivoContado` y
  `conteoLimpio` (suma y validación por denominación, `Denominaciones.java`), `aprobar` (D23/D72), `respuesta`/`armar`
  (lo que ve cada quien), `esperado`.
- `backend/src/main/java/com/proyecto/supply_core/caja/dto/CerrarTurnoRequest.java` y `ConteoDenominacion.java`: forma
  del conteo del intento.
- `backend/src/main/java/com/proyecto/supply_core/documento/service/DocumentoService.java`, `acceso/ReglaAccesoDocumentos.java`
  y `enums/EntidadDocumento.java` (suma `TURNO_CAJA` con su regla en el paquete `caja`, como `PagoReglaDocumentos`).
- `backend/src/main/java/com/proyecto/supply_core/grupo/service/DuenoVinculos.java` (`sesionEsDueno()`).
- `AuditoriaService` con acciones nuevas `TURNO_PREARQUEO`, `TURNO_ARQUEO_SOPORTE`, `TURNO_RECUENTO` (y `TURNO_CERRAR`
  para el arqueo final).
- Frontend: `frontend/src/app/features/caja/turno/cierre-turno.ts` (conteo por denominación), `mi-turno.ts`,
  `caja.ts`/`caja.html` (detalle, aprobación), `cajas-abiertas.ts`, `core/servicios/caja.service.ts`.

**Puntos del código que hoy leen "`!= ABIERTO`" como "cerrado" y deben tratar `EN_ARQUEO` (revisar uno por uno en el
plan):** `TurnoCajaRepository.abiertoDe`/`abiertoDeBloqueado` (el cajero en arqueo no debe poder abrir otro turno ni
vender; `actual()` debe devolver su turno en arqueo), `findFirstByCajeroUsuarioIdAndEstadoNot…` (048, "último cerrado"
no debe devolver un turno en arqueo), `CajaService` líneas 78 y 119 (caja ocupada, no desactivar con turno en arqueo),
`TurnoService.armar` y `respuesta` (`cerrado = estado != ABIERTO` mostraría columnas vacías), `CuadreDiarioService`
línea 110 (turno abierto más de un día), `CajaReporteService` línea 260, `AnulacionVentaService` líneas 121 y 164,
`CambioPagoVentaService` línea 128, `VentaService` línea 1021 y `AutorizacionService` línea 100.

## Cambios de pantalla
- **Mi turno › Cerrar turno → Prearqueo** (`cierre-turno.ts`): mismo conteo por denominación, un campo por medio y
  "Adjuntar soporte" por medio. Tras enviar: cada medio con su sello verde "Cuadra" o rojo "No cuadra, vuelve a contar";
  los rojos quedan editables y vacíos; texto "Te quedan N recuentos". Botones: "Recontar" (si hay rojos y quedan
  recuentos), "Cerrar turno" (todo verde) y "Cerrar con diferencia" (algún rojo; pide confirmar: "El turno quedará por
  aprobar"). Sin ningún monto del servidor en pantalla.
- **Mi turno** con el turno en arqueo: tarjeta "Arqueo en curso" con "Continuar"; sin vender ni registrar movimientos.
  Tras el arqueo final: la tabla esperado / contado / diferencia que ya existe.
- **Cajas y turnos** (`caja.html`): estado "En arqueo"; en el detalle, sección "Arqueo" con cada intento (quién, hora,
  contado y diferencia por medio, semáforo), soportes para abrir y la marca "sin soporte"; botón "Recontar" (formulario
  igual al prearqueo, para quien supervisa y no es el cajero) y la aprobación de siempre.
- **Cajas abiertas** (048, `cajas-abiertas.ts`): las cajas en arqueo salen como "En arqueo"; sin registrar movimientos;
  acción "Continuar arqueo" (D80).

## Riesgos
| Riesgo | Mitigación |
|---|---|
| El semáforo se usa como oráculo para hallar el esperado | Máximo 2 recuentos por turno guardados en la base, solo medios en rojo, sin signo ni montos, todos los medios en el primer intento, sin volver a "Abierto" (reglas 2 y 3); prueba que lo verifica |
| Un turno queda "En arqueo" para siempre (cajero que se va) | Sigue ocupando caja y cajero; sale en Cajas abiertas y en el aviso del cuadre diario de turnos abiertos; quien tiene `TURNO_OPERAR_AJENO` lo termina (D80) |
| Algún servicio sigue tratando `EN_ARQUEO` como cerrado y mete dinero en ese turno | Lista de puntos a revisar arriba; prueba de integración: con el turno en arqueo no se puede vender, abonar, cobrar domicilio, registrar movimientos ni autorizar, y lo esperado no cambia entre el primer intento y el arqueo final |
| Rehacer las columnas generadas y sus índices únicos en `turno_caja` | Migración probada en `supply_core_test` y sobre una copia de la base de Docker con turnos abiertos; MySQL reescribe la tabla (es pequeña) |
| Un soporte con datos de tarjeta completos | Solo se guarda el archivo que sube el cajero (cierre del datáfono, no el voucher del cliente); se indica en la pantalla; acceso solo a quien ve el turno |
| La respuesta del semáforo filtra montos por descuido (un DTO reutilizado) | DTO propio sin campos numéricos de dinero y prueba que recorre el JSON buscando montos |

## Fuera de alcance
- Integrarse con el datáfono o el banco para leer los totales (solo se escriben y, si se quiere, se adjunta el soporte).
- Cambiar la fórmula de lo esperado, la tolerancia por empresa (D6) o el conteo por denominación (023).
- Arqueos parciales en medio del turno (arqueo sorpresa) y cambio de cajero sin cerrar el turno.
- Leer el soporte con IA o OCR.
- Tolerancia distinta por medio (ver D82, alternativa b).

## Decisiones (tomadas el 2026-12-22: todas en (a); se anotan en `agents/specs/README.md`)
- **D75 ¿Cuántos recuentos?** **Tomada: (a)** 2 recuentos (3 intentos del cajero en total), solo de los medios en
  rojo. Alternativas: (b) 1 recuento; (c) sin límite (el semáforo pasa a ser un oráculo).
- **D76 ¿Soporte obligatorio para tarjetas y transferencias?** **Tomada: (a)** opcional; el supervisor ve "sin
  soporte". Alternativa: (b) obligatorio para tarjeta con monto mayor que 0 (frena al cajero si el datáfono no imprimió).
- **D77 ¿El recuento del supervisor es obligatorio cuando hay diferencia?** **Tomada: (a)** opcional. Alternativa:
  (b) obligatorio antes de aprobar.
- **D78 ¿Qué pasa con D20?** **Tomada: (a)** el cajero ve esperado y diferencia solo después del arqueo final, nunca
  tras un intento; quien tiene `TURNO_SUPERVISAR` lo sigue viendo siempre. Alternativa: (b) tras el primer intento (como
  dice hoy D20: "cuenta primero y después ve"), lo que anula el recuento ciego.
- **D79 ¿Qué pasa con el turno durante el prearqueo?** **Tomada: (a)** estado nuevo `EN_ARQUEO` desde el primer
  intento: no se vende ni se mueve efectivo, la caja y el cajero siguen ocupados y no se vuelve a "Abierto". Alternativas:
  (b) marca `arqueo_iniciado_en` sin estado nuevo (cada servicio que vende o mueve dinero debe revisarla: fácil de
  olvidar); (c) se puede volver a "Abierto" (cada venta movería el esperado y habría que reiniciar intentos: oráculo).
- **D80 ¿Qué pasa si el cajero abandona el prearqueo o lo cierra otra persona?** **Tomada: (a)** el turno sigue "En
  arqueo"; el cajero lo retoma con los recuentos que le queden (cualquier día); quien tiene `TURNO_OPERAR_AJENO` (048)
  puede usar los recuentos restantes a su nombre o confirmar el arqueo con el último conteo. Alternativa: (b) un proceso
  nocturno confirma solo el arqueo con el último conteo.
- **D81 ¿El recuento del supervisor cambia la diferencia?** **Tomada: (a)** no: la diferencia oficial es la del
  cajero (003, "no cambia después"); el recuento se guarda y se muestra al lado, y el supervisor lo cita en la
  explicación. Alternativa: (b) reemplaza la diferencia oficial guardando la del cajero (los reportes por cajero
  cambiarían).
- **D82 ¿Tolerancia por medio o global?** **Tomada: (a)** la de la empresa (D6), aplicada a cada medio por separado,
  como hoy (`CalculoCaja.requiereAprobacion`). Alternativa: (b) una tolerancia por medio (por ejemplo, efectivo $2.000 y
  tarjeta $0), con columnas nuevas en `empresa` y su pantalla.
- **D83 ¿Qué pasa con `POST /api/turnos/{id}/cerrar`?** **Tomada: (a)** se conserva como "arqueo directo" solo desde
  `ABIERTO` (un intento y cierre en la misma petición), para el e2e, la demo y clientes viejos; la pantalla deja de
  usarlo. Alternativa: (b) se retira y se ajustan e2e y `scripts/sembrar_demo.py`.

## Huecos encontrados al planear (2026-12-22; P1 a P6 confirmados por la persona con el plan)
- **Supervisor en su propio turno (P3):** hoy quien supervisa ve el esperado y las ventas de su propio turno abierto, así
  que podría cuadrar sin contar. El plan propone que, mientras el turno esté abierto o en arqueo, en su propio turno
  nadie vea esperado, ventas ni intentos con montos, salvo el dueño (D72).
- **Ventas de un turno en arqueo (P5):** anular (en el turno o desde otro, 029) y cambiar el medio de pago (028) una
  venta de un turno en arqueo responde `TURNO_EN_ARQUEO` hasta el arqueo final; las devoluciones no cambian.
- **Reglas finas (P1, P2, P4, P6):** permiso `TURNO_OPERAR` en los endpoints del cajero; soportes solo por el endpoint
  del turno, máximo 5 por medio; el recuento exige todos los rojos; "Cerrar con diferencia" lleva
  `aceptoDiferencia = true`; quien contó como cajero (D80) no recuenta como supervisor; el arqueo final usa el esperado
  recalculado.

## Criterios de aceptación
- [ ] El prearqueo pide todos los medios en el primer intento y el turno pasa a "En arqueo"; con el turno en arqueo no
  se puede vender, abonar, cobrar un domicilio, registrar retiros, gastos o ingresos, ni abrir otro turno en esa caja o
  con ese cajero.
- [ ] La respuesta del semáforo (`POST` y `GET /prearqueo`) **nunca** trae montos ni signo: una prueba recorre el JSON
  y falla si encuentra un número que no sea el id, el número de intento o los recuentos restantes; lo mismo para el
  dueño y el supervisor.
- [ ] Un medio está en verde solo si `|contado − esperado| <= tolerancia` (calculado en Java); los verdes no se pueden
  volver a mandar (`MEDIO_YA_CUADRA`).
- [ ] Después de 2 recuentos el servidor responde `INTENTOS_AGOTADOS`, aunque se cierre sesión, se recargue o lo intente
  otra persona.
- [ ] Todo verde + "Cerrar turno" ⇒ turno cerrado sin aprobación. Algún rojo + "Cerrar con diferencia" ⇒ turno "Por
  aprobar" con el último conteo de cada medio y aviso a supervisores y dueño.
- [ ] Lo esperado no cambia entre el primer intento y el arqueo final.
- [ ] Cada intento queda guardado (conteo por medio y por denominación, esperado, diferencia, semáforo, quién y
  cuándo) y en la auditoría, igual que los soportes, el arqueo final y el recuento.
- [ ] El cajero no ve esperado ni diferencia hasta el arqueo final; después ve la tabla completa por medio. Otro cajero
  recibe 404 en el turno, el prearqueo, el arqueo y los soportes.
- [ ] Quien supervisa ve todos los intentos, los soportes y "sin soporte"; puede recontar un turno "Por aprobar" que no
  es suyo, el recuento no cambia la diferencia oficial, y nadie aprueba ni recuenta lo suyo (salvo la autoaprobación del
  dueño, D23/D72).
- [ ] El soporte solo acepta PDF, PNG, JPEG o WEBP con firma válida.
- [ ] `AislamientoEmpresasTest`: la empresa A no ve ni escribe intentos, medios ni soportes de la empresa B (404 en los
  seis endpoints nuevos y en `GET /api/documentos/{id}/contenido` de un soporte ajeno).
- [ ] Un turno en arqueo sale en Cajas abiertas y en el cuadre diario como abierto; quien tiene `TURNO_OPERAR_AJENO` lo
  termina (D80).
- [ ] Todo método con Javadoc sin advertencias de doclint; pruebas del frontend de la pantalla de prearqueo (no muestra
  montos del servidor antes del arqueo final); revisado en Docker con evidencia.
