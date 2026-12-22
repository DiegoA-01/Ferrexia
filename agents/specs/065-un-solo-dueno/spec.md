# 065 - Un solo dueño: una persona, una cuenta, todas sus sedes

**Estado:** Aprobada (2026-12-18; D68 a D74 tomadas en (a)) · **Rama de la spec:**
`spec/un-solo-dueno` (sacada de `feature/grupos-mantenimiento`, la 064, aún sin mezclar) · **Construcción:**
`feature/un-solo-dueno`, sacada de `develop` **después** de mezclar la 064 · **Depende de:** 035, 037, 060, 064 ·
**Responsable:** DiegoA-01 · **Migración:** V81 (reservada, solo datos) · **Cambia lo dicho en:** 035, 037, 060 y 064
(se dice en cada punto)

## Objetivo
Palabras de la persona (dueña del software): "Cuando uno crea una empresa la crea con el correo y la contraseña del
dueño del negocio. Esa persona crea su equipo: administradores, cajeros, bodegueros. En la ventana de crear empresa
dice 'Administrador' y no es un administrador: es el dueño, con todos los roles y permisos. Y cuando nosotros le
creamos otra sede, él entra directamente con el mismo correo y la misma contraseña que ya tiene."

**Una persona, una cuenta, todas sus sedes.** El dueño del negocio entra por el ingreso normal (`/ingreso`), con su
correo y su clave, a cualquiera de sus sedes y cambia entre ellas sin volver a escribir la clave.

## Problema de hoy
- El alta de la consola pide un **"Administrador"** (rol `ADMIN_SISTEMA`, etiqueta "Administrador") y no dice que es
  el dueño. Los administradores que ese dueño crea después se ven igual que él.
- **"Agregar sede"** (060) pide **otro administrador con otro correo** para la sede nueva y, si no hay grupo, **otro
  super administrador con un tercer correo**. El dueño termina con dos o tres cuentas.
- El super administrador del grupo (035) entra por **otra puerta** (`/grupo/ingreso`), con segundo factor obligatorio
  fijo en el código, y su sesión de grupo dura 15 minutos sin renovación: después de ese tiempo "Cambiar de empresa"
  le vuelve a pedir la clave.
- El dueño de una empresa con una sola sede es un usuario normal; el de varias sedes es una cuenta de grupo. Son dos
  modelos para la misma persona.
- El **correo de la empresa** es obligatorio en el alta y la edición, pero la columna ya admite vacío (V75) y nadie le
  envía correos.

## Modelo elegido (D71 = a, tomada)
**El dueño es la cuenta de grupo que ya existe (`usuario_grupo`, spec 035), y toda empresa nace dentro de su propio
grupo.**

- **Alta de empresa** = crear la empresa + crear su grupo (aunque tenga una sola sede) + crear al dueño como cuenta del
  grupo (`usuario_grupo`: correo, clave y segundo factor viven ahí) + vincularlo en la empresa con su usuario interno
  (`usuario_grupo_empresa`, usuario con `ADMIN_SISTEMA` y clave inservible, como hoy).
- **Agregar sede** = crear la empresa en el grupo del cliente y vincular en ella a **todos** los dueños activos del
  grupo. No se crea ninguna cuenta nueva.
- **"Dueño"** no es un rol nuevo: es el usuario interno vinculado a un dueño (existe una fila en
  `usuario_grupo_empresa`). Su rol sigue siendo `ADMIN_SISTEMA`, con los mismos 126 permisos de hoy (no se quita
  ninguno). Un `ADMIN_SISTEMA` sin vínculo es un **Administrador**.

**Por qué este modelo:**
- Reutiliza lo que ya funciona y ya está probado contra fugas (035): la cuenta de grupo no pertenece a ninguna
  empresa, el usuario interno sí, y cada sesión sigue siendo de **una sola empresa** con su `emp` en el JWT
  (regla 8). Las tablas de negocio no cambian.
- Un solo modelo para el dueño, tenga una sede o diez: abrir la segunda sede no convierte ni mueve credenciales.
- La protección del dueño ya existe: nadie de la empresa edita, desactiva, cambia la clave ni quita permisos al
  usuario interno (409 `USUARIO_DE_GRUPO`, 035 y 060); solo la consola.
- Tres niveles (regla 9) intactos: plataforma (sin cambios), dueño y administradores de la empresa (los dos con
  `ADMIN_SISTEMA`, solo dentro de sus empresas) y usuarios con rol.

**Alternativas descartadas:** (b) el dueño es un usuario normal marcado (`usuario.es_dueno`) y al abrir la segunda
sede se convierte en cuenta de grupo: dos modelos, y la conversión mueve clave y segundo factor en caliente. (c) Una
tabla nueva de identidades globales: duplica lo que ya hace `usuario_grupo`.

## Comportamiento

### Alta de la empresa (consola) — cambia la 060, puntos 1 y 2
1. La sección **"Administrador" pasa a llamarse "Dueño de la empresa"**: nombre, teléfono (se guarda en la empresa,
   como hoy), correo escrito dos veces y contraseña escrita dos veces (D55), con la misma regla de clave de hoy.
2. El alta crea, en este orden y validando todo **antes** de crear nada: la empresa y su sede principal (como hoy), su
   **grupo** (nombre = nombre comercial; si ya existe otro grupo con ese nombre, Java le agrega un número: "Ferretería
   XYZ 2"; se renombra en Grupos, 064), la **cuenta del dueño** en ese grupo y su **vínculo** en la empresa (usuario
   interno con `ADMIN_SISTEMA`, centro de costo General, 063).
3. **Correo de la empresa opcional** en el alta y en "Editar empresa": si se escribe, se valida el formato; si se deja
   vacío se guarda vacío.
4. El correo del dueño debe estar libre en **todo** el sistema: ni otro usuario de empresa (`correo_login`) ni otra
   cuenta de dueño lo usan. Si no, 409 `CORREO_DUPLICADO` ("ese correo ya está registrado", sin decir dónde).
5. Si algo falla después de crear la empresa (muy raro, son varias transacciones como en la 060), el error dice qué
   faltó y la pantalla Grupos lo repara ("Agregar dueño").

### Agregar sede (consola) — cambia la 060, puntos 11 a 13
6. El formulario pide **solo los datos de la sede**: nombre comercial, dirección, razón social y NIT (vienen de la
   empresa de origen y se pueden cambiar), correo de la empresa (opcional), subdominio, plan, módulos y suscripción
   (estado, inicio, días de prueba). **Ya no pide administrador ni super administrador.**
7. La sede nueva entra al grupo de la empresa de origen y **todos los dueños activos del grupo** quedan vinculados en
   ella, con el mismo correo y la misma clave que ya tienen.
8. Si la empresa de origen no tiene grupo (solo empresas viejas que la V81 no pudo arreglar) o su grupo no tiene ningún
   dueño activo, responde 409 `SIN_DUENO` ("Primero agrega el dueño en Grupos") y **no crea nada**.
9. El NIT sigue la regla de la 060 (se repite solo dentro del grupo).

### Ingreso del dueño — cambia la 035 y la 037
10. El dueño entra por **`/ingreso`** con `{correo, password}`, como cualquier usuario. El servidor busca primero un
    usuario de empresa con ese correo (037, sin cambios); si no lo hay, busca una **cuenta de dueño**. Correo
    inexistente, clave mala, cuenta bloqueada, cuenta inactiva o grupo inactivo responden **igual** (401 "Credenciales
    inválidas") y tardan igual. Los fallos suman al contador y bloquean la cuenta del dueño como hoy (mismos intentos y
    minutos que el resto).
11. **Segundo factor (D68):** si aplica, el ingreso pide el código con la misma pantalla que hoy usa el administrador
    (la primera vez muestra el secreto para vincular la app). El secreto es **uno solo** para todas las sedes (vive en
    la cuenta del dueño).
12. **Sedes disponibles** = empresas con vínculo activo del dueño cuya suscripción permite entrar (061). Entonces:
    - **una sola:** entra directo a ella (sesión normal de empresa: JWT de 15 minutos + refresh rotativo, regla 11);
    - **varias:** el servidor entrega la lista de sedes (id, nombre comercial, estado) y un **comprobante de elección**
      de corta vida (5 minutos, como el desafío del segundo factor). La pantalla muestra "¿A qué sede entras?" y al
      elegir abre la sesión de esa sede. Un comprobante vencido, alterado o con una sede que no es suya → 401 / 404;
    - **ninguna** (todas suspendidas): 403 con el mismo mensaje de suscripción de hoy.
13. **Cambiar de sede sin volver a escribir la clave:** dentro de la app, el dueño con más de una sede ve en la barra
    **"Cambiar de sede"** con la lista de sus sedes. Se hace con su **sesión de empresa** (no con un token de grupo):
    el servidor comprueba que el usuario de la sesión es un usuario interno vinculado, que su cuenta de dueño y su
    grupo siguen activos, y que la sede pedida tiene vínculo activo de esa misma cuenta y suscripción que permite
    entrar. Cierra la sesión de la sede anterior y abre la de la nueva. Cualquier otro caso → 404 (no se revela si la
    sede existe).
14. Cada entrada queda auditada **en la empresa** a la que entra (`GRUPO_ENTRAR`, como hoy) y el ingreso en la
    auditoría global (`GRUPO_LOGIN` / `GRUPO_MFA`, como hoy).
15. **Puerta del grupo (D73):** `/grupo/ingreso` deja de ser una puerta aparte: la ruta redirige a `/ingreso`, se
    retiran la zona `/grupo` y el ingreso de grupo de la API, y el **tablero del grupo** (035) pasa al menú de la app
    para el dueño con más de una sede (mismas cifras: solo sus sedes con vínculo activo y suscripción vigente).

### La cuenta del dueño
16. **Perfil › Cambiar contraseña** del dueño cambia la clave de su **cuenta de dueño** (no la del usuario interno),
    pide la actual y corta sus sesiones en **todas** sus sedes.
17. **Perfil › Segundo factor** del dueño actúa sobre su cuenta de dueño (activar, si D68 lo deja voluntario).
18. **"Olvidé mi contraseña"** funciona igual para el dueño (solo el correo; mismo mensaje exista o no; código de un
    solo uso). Restablecer cambia la clave de su cuenta de dueño y corta sus sesiones en todas sus sedes.
19. **Consola:** en la ficha de la empresa y en Grupos, **"Restablecer clave del dueño"** (clave escrita dos veces,
    regla de clave del alta, marca opcional para reiniciar el segundo factor). Corta sus sesiones en todas sus sedes;
    nadie ve la clave; queda en la auditoría de plataforma. Esto cierra lo que la 060 dejó fuera ("restablecer la
    clave del super administrador").
20. Desactivar al dueño (consola, 064) corta sus sesiones en todas sus sedes en la siguiente petición (versión de
    sesión, regla 11).

### Roles visibles y protección del dueño
21. En **Usuarios** de la empresa, en la barra y en el perfil, el usuario interno del dueño se muestra con el rol
    **"Dueño"**; los `ADMIN_SISTEMA` sin vínculo siguen como **"Administrador"**. El servidor entrega en el usuario una
    marca `dueno` (sale del vínculo, no la escribe nadie de la empresa).
22. Nadie de la empresa puede editar, desactivar, cambiar el rol, quitar o sumar permisos, cambiar la clave, reiniciar
    el segundo factor ni cerrar las sesiones del dueño: 409 `USUARIO_DE_GRUPO` (ya existe en edición, desactivación y
    permisos; esta spec lo exige en **todas** esas rutas y la pantalla no muestra esos botones en su fila). Solo la
    consola lo hace.
23. El dueño crea administradores, cajeros, bodegueros y demás como hoy. Un administrador que él crea **no** puede
    quitarle nada al dueño (punto 22).
24. **Reglas que hoy dicen "el Dueño" y miran el rol `ADMIN_SISTEMA` (D72):** decidir sus propias solicitudes,
    adjudicaciones, órdenes y facturas con observación (D30, D35, D36), autorizar en caja sin PIN (D24), aprobar su
    propio turno (D23) y ver el aviso de vencimiento (061). Con D72 = (a) pasan a valer **solo para el dueño**; los
    administradores siguen las reglas de segregación como cualquier aprobador.

### Consola › Grupos (064) — cambia la 064
25. Grupos sigue siendo la pantalla de **mantenimiento**. Ahora cada empresa tiene grupo, así que aparecen grupos de
    una sola sede (el filtro "Con sedes" de la 064 los incluye).
26. La sección "Dueños (super administradores)" se llama **"Dueños"**. **"Agregar dueño"** queda para casos especiales
    (socio, D69) y se vincula a todas las sedes del grupo, como hoy.
27. **Quitar del grupo (D74):** la sede pasa a un **grupo propio nuevo, sin dueño**; los dueños del grupo anterior
    pierden el acceso a ella (se desvinculan, como hoy). La confirmación lo avisa ("quedará sin dueño hasta que le
    agregues uno").
28. **Unir empresa existente:** la empresa sale de su grupo anterior (sus dueños de ese grupo pierden el acceso) y
    entran los dueños del grupo destino. La confirmación lo avisa. Si el grupo anterior queda vacío y con dueños, se
    desactiva la cuenta sobrante desde Grupos (no se borra, 064).

### Empresas que ya existen (V81, D70)
29. **Empresa sin grupo, con algún `ADMIN_SISTEMA` activo:** se crea su grupo (nombre comercial; con número si se
    repite), el `ADMIN_SISTEMA` activo **más antiguo** pasa a ser el dueño: su correo, nombre, clave (hash), segundo
    factor y bloqueo pasan a la cuenta de dueño; su usuario queda como usuario interno vinculado (sin `correo_login`,
    clave inservible) y conserva su id, así que su historia (auditoría, solicitudes, ventas) no cambia. Los demás
    `ADMIN_SISTEMA` siguen como administradores.
30. **Grupo con al menos un super administrador activo:** ese o esos son los dueños de todas sus sedes (ya tienen el
    vínculo); los administradores de cada sede siguen como administradores normales.
31. **Sin dueño posible** (empresa sin ningún `ADMIN_SISTEMA` activo, o grupo sin super administrador activo): la V81
    no inventa dueño. Las empresas sin grupo reciben su grupo propio; la consola les agrega el dueño en Grupos.
32. Si el correo del administrador elegido ya es de otra cuenta de dueño, o el correo de un super administrador ya es
    de un usuario de empresa (`correo_login`), la V81 **se detiene** con un mensaje que dice cuál y cómo corregirlo
    (como la V58), sin dejar cambios a medias.
33. El dueño migrado entra con **la misma clave** de siempre; su sesión en curso se corta y vuelve a ingresar una vez.

### Lo que la consola ve de una empresa
34. Sin cambios en la regla: la consola no lee datos de negocio. Lee, como hoy, nombre y correo de los administradores
    y, ahora, el nombre, correo y estado de los dueños (datos de la plataforma, 035).

## Decisiones (tomadas el 2026-12-18: todas en (a))

### D68 - ¿Segundo factor del dueño?
**Tomada: (a)** sigue la misma variable que los administradores (`MFA_ADMIN_OBLIGATORIO`,
`app.sesion.mfa-admin-obligatorio`): **obligatorio en producción, apagado en el Docker local**; con la variable
apagada es voluntario (el dueño lo activa en su perfil). (b) Siempre obligatorio (como hoy el super administrador,
fijo en el código). (c) Nunca: el dueño entra solo con correo y clave.
Nota: la persona dijo antes que "solo el dueño del software tiene dos pasos". Eso se cumple con (c), o con (a) dejando
la variable apagada también en producción. (a) deja la decisión en la configuración de cada despliegue sin otro
cambio de código; con (c), una clave robada del dueño abre **todas** sus sedes y la caja de todas.

### D69 - ¿Puede haber más de un dueño?
**Tomada: (a)** sí, solo agregado desde la consola (Grupos › Agregar dueño), para socios; cada uno con su correo
y su clave, vinculado a todas las sedes. (b) Uno solo por grupo.

### D70 - ¿Quién queda de dueño en las empresas que ya existen?
**Tomada: (a)** en empresas sin grupo, el `ADMIN_SISTEMA` activo más antiguo pasa a ser el dueño y los demás
siguen como administradores; en grupos con super administrador, ese super administrador es el dueño de todas sus
sedes y los administradores de cada sede siguen como administradores normales; donde no hay candidato, no se inventa
(puntos 29 a 33). (b) No migrar: cada dueño lo asigna a mano la consola.

### D71 - ¿Cómo se guarda la cuenta del dueño?
**Tomada: (a)** el dueño es la cuenta de grupo (`usuario_grupo`) con su usuario interno vinculado en cada sede, y
toda empresa nace con su propio grupo (sección "Modelo elegido"). (b) Usuario normal marcado como dueño, convertido
en cuenta de grupo al abrir la segunda sede. (c) Tabla nueva de identidades globales.

### D72 - ¿Las excepciones de "el Dueño" siguen para todo `ADMIN_SISTEMA`?
**Tomada: (a)** valen **solo para el dueño** (punto 24): las decisiones D23, D24, D30, D35 y D36 se tomaron
pensando en el dueño del negocio, y un administrador empleado no debería aprobarse lo suyo. Afecta a las empresas con
varios administradores (p. ej. Ferretería Demo): sus administradores pierden la autoaprobación. (b) Siguen para todo
`ADMIN_SISTEMA`, como hoy (la spec solo cambia etiquetas y el ingreso).

### D73 - ¿Qué pasa con `/grupo/ingreso` y la zona `/grupo`?
**Tomada: (a)** se retiran: una sola puerta (`/ingreso`), "Cambiar de sede" con la sesión de empresa y el tablero
del grupo dentro de la app. Menos superficie de ataque y sin la sesión de grupo de 15 minutos sin renovación.
(b) Se conservan como segunda puerta para el dueño.

### D74 - ¿Qué pasa con una sede que se quita de su grupo?
**Tomada: (a)** pasa a un grupo propio nuevo, sin dueño, y la consola le agrega uno (punto 27). (b) No se deja
quitar una sede de un grupo con dueño; primero se desvincula a mano.

## Permisos y seguridad
- Rutas nuevas de ingreso (elegir sede con el comprobante): públicas como `/api/auth/login` y con el mismo límite de
  peticiones por IP; el comprobante es la credencial.
- Rutas nuevas de sesión (mis sedes, cambiar de sede, tablero del dueño): exigen sesión de empresa y, además, que el
  usuario sea un usuario interno vinculado a un dueño activo; si no, 404. El plan decide su `@RequierePermiso` (regla
  de oro) o justifica que van con las rutas de sesión de `/api/auth/**`.
- Rutas nuevas de la consola (restablecer clave del dueño): token de plataforma con MFA, como el resto de
  `/api/plataforma/**`.
- El correo es único en todo el sistema entre **usuarios de empresa y cuentas de dueño**. La base no puede exigirlo
  entre dos tablas: lo exige Java en todas las altas y ediciones (usuarios, alta de empresa, agregar dueño) y la V81 lo
  revisa al migrar.
- Ninguna sesión abre datos de dos empresas a la vez: el dueño siempre trabaja en una sede, con su `emp`.

## Pruebas
- **Unitarias:** alta con dueño (grupo creado, nombre repetido con número, correo ocupado en usuario o en dueño, correo
  de la empresa vacío y mal escrito); agregar sede sin pedir administrador (vincula a todos los dueños activos;
  `SIN_DUENO`); ingreso del dueño (una sede, varias, ninguna; clave mala, bloqueada, inactiva, grupo inactivo con el
  mismo 401 y mismo tiempo; segundo factor según D68); comprobante de elección (vencido, alterado, sede ajena); cambiar
  de sede (usuario no vinculado, sede de otro grupo, vínculo inactivo, suscripción suspendida); cambio, recuperación y
  restablecimiento de la clave del dueño (cortan sesiones en todas las sedes); marca `dueno` en usuarios; protección
  del dueño en todas las rutas de usuarios (409); excepciones de D72.
- **Fuga entre empresas (`AislamientoEmpresasTest`, MySQL real):**
  1. el dueño de un grupo no cambia ni elige una sede de otro grupo (404);
  2. el dueño no entra a una sede de su mismo grupo donde su vínculo está inactivo (404);
  3. un `ADMIN_SISTEMA` sin vínculo no ve sedes ni cambia de sede (404);
  4. el comprobante de elección de un dueño no abre una sede de otro dueño (404);
  5. el tablero del dueño solo suma sus sedes con vínculo activo;
  6. crear un usuario en la empresa A con el correo de un dueño del grupo B responde 409 sin decir dónde;
  7. "Olvidé mi contraseña" del dueño no toca a ningún usuario de otra empresa.
- **Migración (integración con MySQL):** empresa sin grupo con dos administradores (el más antiguo queda dueño y entra
  con su clave de antes; el otro sigue administrador); grupo con super administrador (sin cambios de dueño); empresa
  sin administrador (grupo propio, sin dueño); correo en conflicto (la V81 se detiene con el mensaje).
- **Frontend:** alta con "Dueño de la empresa" y correo de la empresa opcional; agregar sede sin administrador; ingreso
  con elección de sede; "Cambiar de sede"; rol "Dueño" sin botones en Usuarios; `/grupo/ingreso` redirige.
- **Docker (con evidencia):** filas de `grupo_empresa`, `usuario_grupo` y `usuario_grupo_empresa` después de la V81 y
  de un alta y una sede nuevas; peticiones de ingreso, elección y cambio de sede en los registros.

## Criterios de aceptación
- [ ] El alta dice "Dueño de la empresa", crea empresa, sede principal, grupo, cuenta del dueño y su vínculo; el dueño
      tiene los mismos permisos de hoy (ninguno menos).
- [ ] El correo de la empresa es opcional en el alta y en la edición; si se escribe mal, 400.
- [ ] Agregar sede no pide administrador ni cuenta aparte; el dueño entra a la sede nueva con su mismo correo y clave.
- [ ] Sin dueño activo en el grupo, agregar sede responde 409 `SIN_DUENO` y no crea nada.
- [ ] El dueño entra por `/ingreso`: con una sede entra directo; con varias elige; cambia de sede sin escribir la clave,
      también después de 15 minutos de trabajo.
- [ ] El segundo factor del dueño sigue D68.
- [ ] El dueño se ve "Dueño" y los administradores que él crea "Administrador"; nadie de la empresa le quita permisos,
      lo desactiva ni le cambia la clave (409 `USUARIO_DE_GRUPO`); la consola sí.
- [ ] El dueño cambia su clave en el perfil, la recupera con "Olvidé mi contraseña" y la consola se la restablece; en
      los tres casos se cortan sus sesiones en todas sus sedes.
- [ ] Las excepciones de "el Dueño" siguen D72.
- [ ] `/grupo/ingreso` se retira según D73 (lleva a `/ingreso`); el tablero del grupo se ve dentro de la app para el dueño con varias sedes.
- [ ] Grupos (064) muestra "Dueños"; agregar dueño, quitar y unir empresa siguen D69 y D74.
- [ ] La V81 deja un dueño en cada empresa que tenía candidato, con su misma clave, y se detiene ante un correo en
      conflicto.
- [ ] Las siete pruebas de fuga nuevas pasan en `AislamientoEmpresasTest`; `./mvnw verify`, el `doclint` sin avisos,
      `npm test` y `ng build` pasan.

## Riesgos
- **Toca el ingreso de todos los dueños.** Un error en la V81 deja a un dueño sin entrar: se prueba contra una copia
  de la base de Docker antes de mezclar, la migración corre en una transacción y se detiene ante cualquier conflicto.
  Plan B: la consola restablece la clave del dueño (punto 19).
- **Correo único entre dos tablas sin índice de la base.** Dos altas simultáneas con el mismo correo (una de la consola
  y otra de un administrador) podrían pasar las dos. Riesgo bajo; el plan decide si se bloquea con un candado.
- **D72 cambia el comportamiento** de las empresas con varios administradores (pierden la autoaprobación). Se avisa en
  la nota de la versión.
- **Depende de la 064 sin mezclar:** esta spec cambia sus textos y "Agregar dueño". Se construye después de mezclarla.
- **Sesiones cortadas al migrar:** los dueños migrados vuelven a ingresar una vez.
- **Grupos de una sola sede:** la lista de Grupos crece (uno por empresa); el buscador y el filtro de la 064 lo
  manejan.
- **Unir empresas** con dueños distintos deja cuentas de dueño sobrantes en el grupo anterior; se desactivan a mano.

## Fuera de alcance
- Un empleado (cajero, bodeguero, administrador) que trabaje en varias sedes con un solo correo: sigue necesitando un
  usuario por sede (037).
- Cambiar los permisos del rol `ADMIN_SISTEMA` o crear un rol "Dueño" en el catálogo.
- Borrar cuentas de dueño (solo se desactivan) y fusionar grupos.
- Que el dueño cree sedes desde la app (las abre la consola, D54).
- Correo real para "Olvidé mi contraseña" (spec 055); hoy es el mismo correo simulado que los demás.

## Documentos que quedarán desactualizados (los corrige quien corresponda al aprobar)
- `CLAUDE.md`: regla 9 y "Decisiones vigentes" (Sedes D54: "super administrador del grupo, `/grupo/ingreso`").
- `agents/product.md`, línea "Administrador de la empresa (`ADMIN_SISTEMA`, el dueño del negocio)".
- Specs 035, 037, 060 y 064 (los puntos que esta spec cambia están marcados arriba).
