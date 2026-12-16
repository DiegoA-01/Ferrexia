# 061 - Suscripción: pagos, vencimiento y módulos que desaparecen

**Estado:** **Aprobada (2026-12-10)** · **Rama:** `spec/plataforma-empresas-pagos-bodegas` (la construcción, en
`feature/suscripcion-pagos`) · **Depende de:** 060 (fechas de la suscripción, V75), SaaS 2 (V23), 024 ·
**Responsable:** por asignar · **Origen:** reunión 5 (2026-12-10), PDF puntos 8, 9 y 10, y lo dicho de viva voz ·
**Migración:** V76 (reservada) · **Decisiones:** D56 y D57 tomadas (2026-12-10); falta que la persona apruebe la spec

## Objetivo
Que el dueño del software **registre los pagos** de cada empresa y vea su historial, que cada pago recibido **extienda
la fecha de vencimiento** (lo calcula Java), y que el sistema **avise y suspenda solo**: 3 días antes avisa al
administrador, al vencer da 4 días de gracia con aviso diario y al terminar la gracia suspende. Además, un módulo
apagado **desaparece del menú** de la empresa.

La pasarela de pago sigue fuera (fase 4, regla 7 de `CLAUDE.md`): aquí el pago **solo se registra**.

## Problema de hoy
- No hay pagos de suscripción: la consola no sabe quién pagó, cuánto ni hasta cuándo.
- La suscripción no tiene fecha de vencimiento (la 060 agrega `vence_en`, `inicio_periodo` y `dias_prueba`). Ningún
  proceso cambia estados ni avisa: una prueba nunca termina sola.
- Un módulo apagado sale en el menú con un candado ("módulo no contratado"). La reunión pide que no aparezca.
- Si la consola apaga un módulo mientras alguien trabaja, su menú no se entera hasta que vuelve a entrar.

## Fechas: cómo se cuentan
`vence_en` = **primer día sin servicio pagado** (la 060 lo fija al crear la empresa en prueba). Ejemplo con vencimiento
el **10-ene-2027**:

| Día | Qué pasa |
|---|---|
| 7-ene (vence − 3) | Aviso al administrador: "tu suscripción vence el 10-ene" |
| 10, 11, 12 y 13-ene | Gracia (D56): la empresa sigue trabajando; aviso cada día "venció; tienes hasta el 13-ene para pagar" |
| 14-ene, en la madrugada | Si no hay pago recibido: se suspende el servicio |

- La prueba que termina sigue el mismo ciclo (aviso, gracia y suspensión).
- **Nunca se suspende sin aviso:** si el proceso no corrió algún día (servidor apagado, recién desplegado), la gracia
  cuenta desde el primer aviso de gracia enviado.
- Una empresa sin vencimiento (`vence_en` vacío, como todas las que ya existían) no entra al ciclo hasta que se le
  registre un pago o se le fije un vencimiento.

## Comportamiento

### Pagos (consola, sección "Pagos")
1. **Registrar un pago:** empresa, **valor** (pesos, COP), **método** (transferencia, efectivo, tarjeta débito,
   tarjeta crédito u otro), **referencia** (obligatoria salvo en efectivo), **estado** (pendiente / no recibido, en
   proceso o recibido), **meses que cubre** (1 a 120: hasta 10 años por adelantado; ajustado el 2026-12-16), **fecha del pago** (no futura) y una nota.
2. Antes de guardar, la pantalla muestra **qué periodo cubriría** ("del 10-ene-2027 al 10-abr-2027"): lo calcula el
   servidor (vista previa); la pantalla no calcula fechas ni dinero.
3. **Solo un pago recibido extiende el vencimiento.** Uno pendiente o en proceso se marca recibido después (y en ese
   momento extiende).
4. **Un pago no se edita.** Si tiene un error se **anula** con motivo y se registra otro. Un pago recibido solo se
   anula si es el último que extendió el vencimiento; al anularlo, el vencimiento vuelve al que había antes de él.
5. Todo queda en la auditoría global (registrar, cambiar estado, anular).
6. **Historial:** lista de todos los pagos (las más recientes primero, de 20 en 20) con filtros por empresa, estado y
   fechas, y totales por estado calculados por Java. En el detalle de cada empresa, su historial completo.

### Extensión del vencimiento (D57)
7. Un pago recibido de N meses mueve `vence_en` N meses hacia adelante desde una **base**:
   - si la empresa está al día, en prueba, por vencer o en gracia: desde el **vencimiento actual** (no regala ni cobra
     días);
   - si no tiene vencimiento: desde el **inicio del periodo** (o el día del pago si tampoco lo tiene);
   - si está **suspendida por falta de pago**: desde el **día en que se recibe el pago** (no se cobran los días
     suspendidos).
8. Al recibir un pago: una empresa en prueba o morosa pasa a **activa**; una suspendida **por falta de pago** se
   **reactiva** sola si el nuevo vencimiento queda en el futuro. Una suspendida a mano por el dueño (otro motivo) no se
   reactiva sola. A una cancelada no se le registran pagos.

### Vencimiento manual
9. El dueño puede **fijar el vencimiento** a mano (acuerdos, cortesías, empresas antiguas) con motivo obligatorio.
10. Reactivar a mano una empresa vencida sin pago responde que primero registre un pago o fije un vencimiento (si no,
    el proceso la suspendería de nuevo al día siguiente).

### Avisos (solo al administrador)
11. Los avisos van **solo a los usuarios con rol Dueño** (`ADMIN_SISTEMA`) de la empresa: a su bandeja y a su correo
    (hoy simulado; real con la 055). Nadie más los recibe y la empresa no los puede apagar.
12. Mientras está por vencer o en gracia, el Dueño ve además una franja arriba en la app con la fecha y los días que
    le quedan. Los demás usuarios no la ven.
13. Al suspender, se manda un correo a los Dueños (la bandeja ya no se puede abrir) y se cortan las sesiones.

### Módulos que desaparecen
14. Un módulo apagado por la plataforma **no aparece** en el menú lateral, en las pestañas ni en Inicio: ni con candado
    ni deshabilitado. Una categoría que queda vacía tampoco aparece. Entrar por la dirección lleva a Inicio (ya pasa).
15. Si la plataforma apaga o prende un módulo mientras la persona trabaja, el menú se actualiza al renovar la sesión
    (máximo 15 minutos) o al primer 403 `MODULO_NO_CONTRATADO`.

## Decisiones

### D56 - ¿Qué estado tiene la empresa durante los 4 días de gracia? **Tomada (2026-12-10): (a)**
- **(a) Sigue ACTIVA (o en PRUEBA): trabaja normal, con aviso diario y franja para el Dueño (elegida).** Es lo que
  dijo la persona: "4 días después del vencimiento puede pagar; si no, se suspende". El estado MOROSA (solo lectura)
  queda como acción manual del dueño del software.
- (b) Pasa a MOROSA (solo lectura) el día del vencimiento y a SUSPENDIDA al terminar la gracia. Presiona más, pero una
  ferretería no podría vender esos 4 días.

**Decisión: (a).**

### D57 - ¿Desde qué día cuenta un pago recibido? **Tomada (2026-12-10): (a)**
- **(a) Continuo: desde el vencimiento actual si la empresa no está suspendida; desde el día del pago si estaba
  suspendida por falta de pago (elegida).** Quien paga a tiempo o en la gracia no pierde ni regala días; quien
  estuvo suspendido no paga los días sin servicio.
- (b) Siempre desde el vencimiento, aunque haya estado suspendida (cobra los días suspendidos).
- (c) Siempre desde el día del pago (quien paga antes de vencer pierde los días que le quedaban).

**Decisión: (a).**

## Sedes (D54 = c, spec 060)
Cada sede es una empresa aparte dentro del grupo del cliente (spec 035), así que **cada sede tiene su propia
suscripción, su precio, sus pagos y su vencimiento**. Esta spec no cambia por eso; solo hay que tener presente:
- Un pago se registra **por sede** (por empresa). Pagar varias sedes juntas = un pago por cada una (la facturación
  consolidada del grupo queda fuera, como en la 035).
- Una sede suspendida deja de contar en el tablero del grupo (la 035 solo suma empresas con suscripción vigente); el
  super administrador la sigue viendo en su lista, pero dentro de ella recibe el mismo 403 que cualquier usuario.
- Los avisos de vencimiento van a los usuarios con `ADMIN_SISTEMA` de **esa** sede. Eso incluye al usuario Dueño con
  el que entra el super administrador del grupo (la 035 lo crea con ese rol): el dueño del grupo ve el aviso de cada
  sede al entrar a ella. No hay aviso consolidado del grupo (fuera de alcance).

## Permisos
- Rutas de la consola (`/api/plataforma/pagos/**` y las nuevas de `/api/plataforma/empresas/{id}`): token de
  plataforma con MFA, como el resto de la consola; sin `@RequierePermiso` (la plataforma no tiene permisos por acción).
- En la empresa no hay rutas nuevas: el vencimiento viaja en `GET /api/empresa/modulos`, y solo cuando la sesión tiene
  `ADMIN_SISTEMA`.

## Criterios de aceptación
- [ ] Un pago recibido de 3 meses de una empresa al día con vencimiento 10-ene lo deja en 10-abr; uno pendiente no
      cambia nada hasta marcarlo recibido.
- [ ] Una empresa suspendida por falta de pago que paga 1 mes queda activa con vencimiento = día del pago + 1 mes; una
      suspendida a mano no se reactiva sola.
- [ ] Una empresa en prueba que paga queda activa y su vencimiento sigue desde el fin de la prueba.
- [ ] Un pago no se edita; anular el último recibido devuelve el vencimiento anterior; anular uno que no es el último
      responde 409; todo queda en la auditoría global.
- [ ] La vista previa del periodo la calcula el servidor y coincide con lo que guarda el pago al recibirse.
- [ ] El proceso diario avisa 3 días antes, avisa cada día de la gracia y suspende al quinto día; correrlo dos veces el
      mismo día no repite avisos ni acciones.
- [ ] Sin un aviso de gracia previo, el proceso no suspende: avisa y cuenta la gracia desde ese aviso.
- [ ] Una empresa sin vencimiento no recibe avisos ni se suspende.
- [ ] Los avisos llegan solo a los usuarios con `ADMIN_SISTEMA` de esa empresa; la empresa no los puede apagar.
- [ ] La franja de vencimiento solo la ve el Dueño; `GET /api/empresa/modulos` de una empresa no trae datos de otra
      (prueba de fuga).
- [ ] Un token de empresa no entra a `/api/plataforma/pagos` (prueba de fuga).
- [ ] Un módulo apagado no aparece en el menú, las pestañas ni Inicio; al renovar la sesión el menú se actualiza.
- [ ] La lista de pagos filtra por empresa, estado y fechas, va de 20 en 20 y sus totales los calcula Java.

## Fuera de alcance
- Pasarela y cobro automático (fase 4 SaaS). Factura electrónica del pago de la suscripción (DIAN, fase futura).
- Precios por plan o por módulo y cálculo del valor a cobrar: el dueño escribe el valor que recibió.
- Que la empresa vea su historial de pagos dentro de la app (solo la franja y la fecha).
- Avisar al correo de emergencia (la persona pidió "solo al administrador"; queda guardado por la 060).
- Prorratear meses parciales: se paga por meses enteros (1 a 120).
