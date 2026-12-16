# 063 - Centro de costo "General" por defecto

**Estado:** **Aprobada (2026-12-16)** · **Rama:** `spec/centro-costo-general` (apilada sobre `fix/pago-suscripcion-meses`,
8499dca, que trae la V79; la construcción, en `feature/centro-costo-general`, sale de `develop` con la V79 ya mezclada) ·
**Depende de:** 018-a (presupuesto por centro de costo, V20), 022 (permisos, V43 y V44), 033 (bloqueo por presupuesto y
duplicadas, D21), 038 (compras y el Dueño solicitan, V61), 060 (alta de empresas y "Agregar sede") ·
**Responsable:** DiegoA-01 · **Origen:** el error `SIN_CENTRO_COSTO` que ve el Dueño, el comprador o el administrador
de compras al hacer su primera solicitud: tienen el permiso de solicitar pero nadie les asignó un centro ·
**Migración:** V80 (reservada) · **Decisiones:** D63 a D67 tomadas (2026-12-16): todas (a); falta que la persona apruebe la spec

## Objetivo
Que nadie que pueda hacer solicitudes de compra se quede sin centro de costo. Cada empresa nace con un centro
**"General" (código `GEN`)**; quien puede solicitar queda en él por defecto y el administrador lo puede mover a otro.

## Lo que hay hoy
- La solicitud toma el centro de costo **del usuario** (no se elige). Si no tiene, la solicitud falla con 409
  `SIN_CENTRO_COSTO` ("Tu usuario no tiene centro de costo...").
- Desde la V61 (spec 038) pueden solicitar el Dueño, el Administrador, el Admin. de compras, el Comprador y el
  Solicitante (permiso `SOLICITUD_GESTIONAR`), más los roles propios y los permisos sueltos que lo den. Pero al crear un
  usuario **solo** se exige centro al rol Solicitante (`CENTRO_COSTO_REQUERIDO`); los demás quedan sin centro y se
  enteran al solicitar.
- La empresa nace **sin ningún centro de costo**: el administrador de una empresa nueva ni siquiera puede asignarse uno
  sin crearlo antes.
- En Usuarios el campo "Centro de costo" se ve para todos (también para el cajero) con la opción "Sin centro de costo";
  hay un chip ámbar "Sin centro de costo" en la tabla para quien puede solicitar y no tiene.

## Comportamiento
1. **Cada empresa tiene "General" (`GEN`).** Se crea solo:
   - al dar de alta una empresa en la consola de la plataforma;
   - al "Agregar sede" (060), que es un alta de empresa;
   - con la migración, para cada empresa que ya existe (según D64 si ya tenía un centro `GEN`).
2. **"General" está protegido:** no se puede desactivar, no se borra (ningún centro se borra) y su código no cambia.
   Su **nombre sí** se puede editar (p. ej. "General / Administración"). Intentar desactivarlo o cambiarle el código da
   409 `CENTRO_GENERAL_PROTEGIDO` con un mensaje claro. Ningún otro centro puede tomar el código `GEN`.
3. **Quién "puede solicitar":** quien tiene el permiso `SOLICITUD_GESTIONAR` por alguno de sus roles (de fábrica o
   propios) o porque se le sumó a mano, y no se le quitó a mano (según D67). Es la misma regla que ya usa la pantalla
   para el chip y el aviso.
4. **Usuario nuevo** que puede solicitar: si el administrador no elige centro, queda en "General". Puede elegir otro
   centro activo.
5. **Usuario editado:** si con sus roles nuevos puede solicitar y no tiene centro, queda en "General"; si ya tenía uno,
   lo conserva. Si deja de poder solicitar, queda sin centro (según D66).
6. **Otros caminos que dan el permiso** (según D67): el super administrador del grupo que entra a una sede (Dueño),
   el administrador inicial de la empresa, sumarle a mano el permiso de solicitar a una persona o dárselo a un rol
   propio: si la persona queda pudiendo solicitar y no tiene centro, recibe "General".
7. **Migración:** los usuarios que ya existen y pueden solicitar, sin centro, quedan en "General" (según D65). Los que ya
   tienen un centro lo conservan.
8. **Pantalla Usuarios:** el campo "Centro de costo" **solo aparece** si los roles elegidos (o un permiso suelto)
   permiten hacer solicitudes; aparece con "General" ya elegido y sin la opción "Sin centro de costo". El chip "Sin
   centro de costo" se conserva como alarma (después de la migración no debería salir).
9. **Pantalla Centros de costo** (Configuración): "General" sale marcado **"Del sistema"**, sin botón Desactivar y con
   el código bloqueado al editar.
10. **No cambia:** la solicitud toma el centro del usuario (no se elige y no hay "respaldo" silencioso: si un usuario
    llegara sin centro, sigue el 409 `SIN_CENTRO_COSTO`), el bloqueo por presupuesto (D21), la detección de duplicadas,
    los informes y las exportaciones por centro. "General" es un centro como cualquiera para todo eso (se le puede
    poner presupuesto; sin presupuesto no hay control, como hoy).

## Aviso para la persona (efectos de tener a muchos en "General")
- **Más alertas de duplicadas:** la detección de solicitudes duplicadas es por centro y producto. Con mucha gente en
  "General" saldrán más alertas `SOLICITUD_DUPLICADA` entre **personas distintas** que piden el mismo producto. Con
  justificación pasan (D21); si molestan, la salida es mover a cada área a su propio centro.
- **Presupuesto compartido:** un presupuesto puesto a "General" lo comparten todos los que estén en él; lo que pide uno
  descuenta del mismo tope para los demás.

## Decisiones (tomadas el 2026-12-16: todas (a))

### D63 - ¿Cómo se marca "General" como protegido? **Tomada (2026-12-16): (a)**
- **(a) Columna `centro_costo.sistema` (booleano, 0 por defecto) (elegida).** Explícita, la lee la pantalla
  (`sistema` en la respuesta) y deja abierto marcar otros centros del sistema después. La unicidad `(empresa_id, codigo)`
  que ya existe garantiza un solo `GEN` por empresa.
- (b) Sin columna: es protegido el que tenga código `GEN`. Menos esquema, pero la regla queda escondida en un texto y
  la pantalla tendría que saber el código.
- (c) `empresa.centro_costo_general_id` (FK). Permite que el "General" tenga cualquier código, pero toca `empresa`
  (que lee la consola) y complica la migración.

### D64 - ¿Qué pasa si una empresa ya tiene un centro con código `GEN`? **Tomada (2026-12-16): (a)**
- **(a) Ese es su "General" (elegida):** se marca como del sistema, se reactiva si estaba inactivo y conserva su
  nombre. No hay dos "General" ni se cambia nada que ya usaron solicitudes o presupuestos.
- (b) Renombrar el existente a `GEN-ANT` y crear uno nuevo. Cambia un código que la empresa conoce y deja dos centros
  parecidos.
- (c) Crear "General" con otro código (`GEN-1`). Rompe la regla "General es `GEN`".

### D65 - ¿A qué usuarios existentes les asigna "General" la migración? **Tomada (2026-12-16): (a)**
- **(a) Solo a los que pueden solicitar (elegida):** usuarios internos (sin proveedor), activos o inactivos, sin
  centro, con `SOLICITUD_GESTIONAR` por rol o sumado a mano y no quitado a mano. Es la misma regla que aplica el
  servidor desde ahora; el cajero o el bodeguero no quedan con un centro que no usan y que la pantalla no les muestra.
- (b) A todos los internos sin centro. Más simple, pero deja datos que la pantalla esconde y que D66 (a) borraría en la
  siguiente edición.

### D66 - ¿Qué pasa con el centro de un usuario que no puede solicitar? **Tomada (2026-12-16): (a)**
- **(a) Al guardarlo desde Usuarios queda sin centro (elegida):** lo que la pantalla no muestra no se guarda; si
  después vuelve a poder solicitar, recibe "General" y el administrador lo cambia si quiere. Las solicitudes viejas no
  cambian (cada solicitud guarda su propio centro). Queda en la auditoría (antes y después).
- (b) Se conserva oculto. Recupera el centro anterior si vuelve a solicitar, pero el servidor tendría que ignorar lo
  que manda la pantalla y un centro inactivo oculto podría bloquear la edición.

### D67 - ¿Quién puede solicitar y cuándo se asigna "General" fuera de la pantalla de Usuarios? **Tomada (2026-12-16): (a)**
- **(a) Permisos efectivos (rol + sumado − quitado) y en todos los caminos (elegida):** además de crear y editar
  el usuario, al sumarle a mano el permiso de solicitar, al dárselo a un rol propio (a sus usuarios sin centro) y al
  vincular al super administrador del grupo. Es lo que revisa `@RequierePermiso` al solicitar, así que nadie con el
  permiso queda sin centro. Quitar el permiso por esos caminos **no** borra el centro (solo D66 al editar el usuario).
- (b) Solo por los roles, al crear y editar el usuario (literal). Los demás caminos siguen cayendo en
  `SIN_CENTRO_COSTO`.

## Criterios de aceptación
- [ ] Una empresa dada de alta en la consola (y una sede agregada) nace con "General" (`GEN`), activo y del sistema, y
      su administrador queda en él.
- [ ] Después de la V80 cada empresa existente tiene exactamente un centro del sistema con código `GEN`; si ya tenía
      un `GEN`, es ese (D64).
- [ ] Después de la V80 los usuarios que pueden solicitar y no tenían centro quedan en "General"; los demás no cambian
      (D65).
- [ ] Crear un Comprador sin centro lo deja en "General"; con otro centro, en ese; un Cajero queda sin centro.
- [ ] El Solicitante sin centro ya no da `CENTRO_COSTO_REQUERIDO`: queda en "General".
- [ ] Desactivar "General" o cambiarle el código da 409 `CENTRO_GENERAL_PROTEGIDO` y no cambia nada; cambiarle el
      nombre sí se puede.
- [ ] Sumar a mano el permiso de solicitar o dárselo a un rol propio deja en "General" a quien no tenía centro (D67).
- [ ] El Dueño de una empresa nueva hace su primera solicitud sin el error `SIN_CENTRO_COSTO` y queda cargada a
      "General".
- [ ] En Usuarios el campo "Centro de costo" no aparece para un Cajero y aparece con "General" elegido para un
      Comprador; no hay opción "Sin centro de costo".
- [ ] En Centros de costo, "General" sale "Del sistema", sin Desactivar y con el código bloqueado.
- [ ] Cada empresa ve y usa solo su "General": el de otra empresa da 404 y un usuario nuevo recibe el de su empresa
      (prueba de fuga).

## Fuera de alcance
- Elegir el centro de costo en la solicitud (sigue siendo el del usuario) o un "respaldo" silencioso a "General" al
  solicitar (descartado: esconde la asignación).
- Borrar centros de costo (no existe y no se agrega).
- Un "General" compartido entre las sedes de un grupo: cada sede es una empresa y tiene el suyo.
- Pasar el catálogo de centros de costo de la pantalla a permiso (`CENTRO_COSTO_GESTIONAR`) en vez de rol: otra spec.
- Mover a otro centro las solicitudes ya creadas.
