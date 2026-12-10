# 060 - Empresas y sedes desde la plataforma

**Estado:** **Aprobada (2026-12-10)** (D54 = c y D55 = a; regla del NIT repetido solo dentro de un grupo confirmada) · **Rama:**
`spec/plataforma-empresas-pagos-bodegas` (la construcción, en `feature/plataforma-empresas`) · **Depende de:** SaaS 2
(V23), 020, 024, 035, 037 · **Responsable:** por asignar · **Origen:** reunión 5 (2026-12-10), PDF puntos 1 a 7, y lo
dicho de viva voz · **Migración:** V75 (reservada) · **Decisiones:** D54 = (c) y D55 = (a), tomadas el 2026-12-10

## Objetivo
Que el dueño del software (la consola de plataforma) dé de alta una empresa con todos sus datos de contacto, la pueda
editar después, le restablezca la clave al administrador, ajuste su periodo de prueba y sea **el único que abre
sedes**. Cada sede es un negocio y un precio aparte: **una sede es una empresa más del grupo del cliente** (modelo de
la spec 035, D12), con su propia suscripción (spec 061).

## Problema de hoy
- El alta pide razón social, NIT, nombre, correo y clave del administrador. No pide marca, correo de la empresa,
  teléfono, correo de emergencia, subdominio, dirección, ni fecha de inicio o días de prueba.
- La clave del administrador se escribe una sola vez: un error de tecleo deja a la empresa sin entrar.
- Una empresa ya creada no se puede editar desde la consola. Tampoco se le puede restablecer la clave al
  administrador ni reiniciarle el segundo factor (pendiente de SaaS 4 en `references/saas.md`).
- El administrador de la empresa crea sedes desde Configuración › Sedes (`POST /api/sedes`, permiso
  `SEDE_GESTIONAR`). La reunión pide lo contrario: las sedes las abre solo el dueño del software, porque cada una se
  cobra aparte.
- Abrir una segunda sede como empresa del grupo hoy son cuatro pasos sueltos en la consola (alta, crear grupo,
  asignar las dos empresas, crear el super administrador) y el NIT repetido lo impide: dos sedes del mismo negocio
  tienen el mismo NIT y hoy el NIT es único en toda la base.
- Una empresa nueva nace sin ninguna sede física; el administrador la crea a mano (la demo lo hace en
  `sembrar_demo.py`).

## Qué se entiende por cada pedido
- **"Nombre de la compañía o marca (en lugar de nombre de administración)":** el alta pide el **nombre comercial**
  (la marca que ve el cliente, p. ej. "Ferretería XYZ") además de la razón social. La lista de la consola y el
  tiquete muestran el nombre comercial; los documentos legales siguen con la razón social.
- **Correo de la empresa = correo de contacto** que dijo la persona. Es distinto del correo con el que entra el
  administrador.
- **Teléfono del administrador:** se guarda como dato de contacto de la empresa (la tabla `usuario` no tiene teléfono).
- **Subdominio del POS** (p. ej. `ferreteriaxyz.ferrexia.com`): **solo se guarda y se valida** (formato y único). El DNS,
  el certificado y entrar por subdominio quedan fuera: el ingreso sigue siendo por correo (spec 037).
- **Sede (D54 = c):** una sede es una **empresa aparte** (sus usuarios, productos, precios, bodegas, cajas, compras,
  ventas y suscripción) dentro del **grupo** del cliente (spec 035). "Las sedes se comunican entre APIs" = el traslado
  de mercancía entre empresas del grupo y el tablero del grupo, que ya existen (035). "Son un valor aparte" = cada sede
  tiene su suscripción y su precio (061).
- **Un solo login para el dueño de la ferretería:** es el **super administrador del grupo** (035): entra por
  `/grupo/ingreso`, ve todas sus sedes, cambia entre ellas sin volver a ingresar y en cada una actúa como Dueño (crea
  empleados, sube productos, crea y abre cajas, compra y vende). Cada empleado tiene su propio login y solo ve su sede.
- **Sede física dentro de la empresa:** la tabla `sede` sigue existiendo (la usan bodegas, cajas, mínimos y máximos),
  pero cada empresa nueva tiene **una sola**, la "Sede principal" que crea el alta.

## Comportamiento

### Alta de la empresa (consola)
1. Datos de la empresa: **nombre comercial** (obligatorio), razón social, NIT, **correo de la empresa** (obligatorio),
   **dirección** (obligatoria), **subdominio** (opcional), **correo de emergencia** (opcional).
2. Administrador: nombre, **teléfono** (obligatorio), correo **escrito dos veces**, contraseña **escrita dos veces**
   (D55). Si no coinciden, el formulario lo dice y el servidor responde 400 (no se confía solo en la pantalla).
3. Suscripción: estado inicial (prueba o activa), **fecha de inicio del periodo** (por defecto hoy) y, si es prueba,
   **días de prueba** (7, 15, 30 u otro de 1 a 90; por defecto 15). Java calcula "prueba hasta" = inicio + días.
4. Módulos, como hoy (spec 024).
5. El alta crea también la **sede principal** con la dirección de la empresa (antes no creaba ninguna).
6. El NIT de un alta normal sigue siendo único: si otra empresa ya lo usa, 409 `NIT_DUPLICADO`.

### Detalle y edición (consola)
7. El detalle muestra todos los datos, la **fecha de creación** ("Creada el", ya existe como "Cliente desde"), los
   administradores (nombre y correo; no el usuario interno del super administrador del grupo), el inicio del periodo,
   los días de prueba, la fecha en que termina la prueba y, si es de un grupo, **el grupo y sus sedes** (nombre
   comercial, NIT y estado de cada empresa del grupo, con enlace a su detalle).
8. **Editar empresa:** el dueño del software cambia nombre comercial, razón social, NIT, correos, teléfono,
   dirección y subdominio de cualquier empresa. El NIT solo se puede repetir con empresas del **mismo grupo**. Cada
   cambio queda en la auditoría global con el antes y el después.
9. **Ajustar la prueba:** mientras la empresa está en prueba, el dueño cambia los días o la fecha de inicio; Java
   recalcula el fin. Fuera de prueba no se puede (lo de después lo maneja la 061).
10. **Restablecer la contraseña del administrador:** el dueño elige al administrador (por su correo), escribe la clave
    nueva dos veces (clave fuerte de D10: 12 a 72 caracteres con mayúscula, minúscula, número y símbolo) y, si lo
    marca, también **reinicia su segundo factor**. Se cortan las sesiones del administrador. Nadie ve la clave; queda
    auditado en la plataforma y en la auditoría de la empresa. El usuario interno del super administrador no se
    restablece por aquí (409 `USUARIO_DE_GRUPO`; su MFA se reinicia en la pantalla de grupos, como hoy).

### Agregar sede a un cliente (consola, D54 = c)
11. En el detalle de una empresa, el botón **Agregar sede** abre el mismo formulario del alta, con la razón social, el
    NIT, el correo de la empresa, el plan y los módulos de la empresa de origen ya escritos (se pueden cambiar). La
    sede pide su propio nombre comercial (p. ej. "Ferretería XYZ Norte"), su dirección, su administrador (con un
    correo distinto: el correo es único en todo el sistema) y su suscripción (estado, inicio y días de prueba).
12. **Si el cliente ya tiene grupo**, la sede nueva entra a ese grupo y el super administrador del grupo queda
    vinculado como Dueño en ella. Si el grupo no tiene un super administrador activo, el formulario lo pide.
13. **Si el cliente aún no tiene grupo** (está agregando su segunda sede), en el mismo paso la consola **crea el
    grupo** (nombre por defecto: el nombre comercial de la empresa de origen), mete en él a la empresa de origen y a la
    sede nueva, y **crea al super administrador** (nombre, correo escrito dos veces y clave fuerte escrita dos veces).
    Ese correo debe ser distinto del de los administradores de las dos empresas.
14. Todo se valida **antes** de crear nada (NIT, correos, nombre del grupo, subdominio, confirmaciones). Si algo falla
    después del alta (muy raro), la sede queda creada y el error dice qué faltó; la pantalla de grupos lo repara
    (asignar la empresa al grupo es idempotente).
15. La sede puede repetir el NIT de su cliente (son el mismo negocio). Un NIT de otra empresa que no es del grupo da
    409 `NIT_DUPLICADO`.
16. Una empresa que ya está en un grupo también se puede sumar a mano por la pantalla de grupos, como hoy (035).

### Sede física dentro de cada empresa
17. El administrador de la empresa **no crea, activa ni desactiva** sedes: se quitan `POST /api/sedes` y los `PATCH`
    de activar y desactivar. **Ve** su sede y **edita nombre, dirección y enlace de mapa**. La pantalla dice: "Cada sede
    se contrata aparte. Para abrir otra, comunícate con Ferrexia."
18. Las empresas que ya existen no pierden nada: la que tenga varias sedes las conserva tal cual (las puede ver y
    editar, no crear ni cambiar de estado); la que no tenga ninguna recibe una "Sede principal".

### Lo que la consola ve de una empresa
La consola sigue sin leer datos de negocio (ventas, compras, inventario, clientes, sedes). Lo único que lee dentro de
una empresa es nombre y correo de sus administradores (ya lo hacía). Lo del grupo (nombre, empresas, super
administradores) son datos de la plataforma (035).

## Decisiones

### D54 - ¿Qué puede hacer el administrador de la empresa con las sedes? **Tomada (2026-12-10): (c)**
**(c) Sede = una empresa más del grupo del cliente (spec 035).** Palabras de la persona: el dueño de la ferretería no
crea sedes porque son negocio y precio aparte; las crea el dueño del software. Con un solo login (el super
administrador del grupo) entra a todas sus sedes, cambia entre ellas sin volver a ingresar y en cada una actúa como
Dueño; ve los reportes del grupo y traslada mercancía entre sedes. Cada empleado tiene su login y solo ve su sede. Cada
sede tiene su suscripción y su precio (061).

Consecuencias en esta spec: no hay cupo de sedes ni sedes creadas por la consola dentro de una empresa; "Agregar sede"
= alta de una empresa nueva + vínculo al grupo del cliente (creándolo si hace falta); el administrador de la empresa
no crea sedes físicas; el NIT se puede repetir entre empresas del mismo grupo.

### D55 - ¿Cómo se confirma el correo del administrador al crear la empresa? **Tomada (2026-12-10): (a)**
**(a) Escribirlo dos veces en el alta (como la contraseña) y validarlo en el servidor.** La verificación por enlace se
agrega cuando la 055 traiga correo real. Vale igual para el correo del super administrador al agregar sede.

## Permisos
- Endpoints de la consola: token de plataforma con MFA (el filtro rechaza cualquier otro), como el resto de
  `/api/plataforma/**`. No llevan `@RequierePermiso` (la plataforma no tiene permisos por acción).
- En la empresa: `SEDE_GESTIONAR` pasa a significar "Editar sede (nombre, dirección y mapa)". `POST /api/sedes` y
  `PATCH /api/sedes/{id}/activar|desactivar` se quitan. No hay rutas nuevas de empresa.

## Criterios de aceptación
- [ ] El alta guarda nombre comercial, correo de la empresa, teléfono del administrador, correo de emergencia,
      subdominio, dirección, inicio del periodo y días de prueba; crea la sede principal.
- [ ] Con la contraseña o el correo de confirmación distintos, el servidor responde 400 y no crea nada.
- [ ] Un subdominio repetido (sin distinguir mayúsculas) da 409; con formato inválido o reservado (`www`, `api`,
      `app`, `plataforma`...) da 400.
- [ ] El dueño del software edita los datos de una empresa; la auditoría global guarda el antes y el después.
- [ ] En prueba, cambiar días o inicio recalcula la fecha de fin (Java); fuera de prueba responde 409.
- [ ] Restablecer la clave del administrador exige clave fuerte y confirmación, corta sus sesiones, y con la marca
      reinicia su MFA; la clave no aparece en ninguna auditoría ni log; el usuario interno del grupo da 409.
- [ ] Agregar sede a una empresa sin grupo crea la empresa nueva con su sede principal, crea el grupo, mete a las dos
      y crea al super administrador; con él se entra por `/grupo/ingreso` a las dos sedes.
- [ ] Agregar sede a una empresa con grupo mete la nueva en ese grupo y vincula a su super administrador.
- [ ] Sin super administrador (cuando hace falta), con su correo igual al de un administrador, con un nombre de grupo
      repetido o con un NIT de otra empresa fuera del grupo, responde 400 / 409 y **no crea nada**.
- [ ] La sede puede repetir el NIT de su cliente; un alta normal con un NIT existente sigue dando 409.
- [ ] El administrador de la empresa no puede crear, activar ni desactivar sedes (405 / sin botones) y sí editar
      nombre, dirección y mapa.
- [ ] Un token de empresa no entra a las rutas nuevas de la consola; el administrador de una sede no ve datos de la
      otra sede del grupo; restablecer con el correo de un administrador de otra empresa da 404 (pruebas de fuga en
      `AislamientoEmpresasTest`).
- [ ] Las empresas que ya existían quedan con sus sedes y una sede principal si no tenían.

## Riesgos y límites (de la 035, que esta spec hereda)
- **Catálogo y precios por sede, no compartidos** (D12): cada sede sube sus productos y precios (p. ej. con la carga
  por Excel, paso 18-d). El traslado entre sedes exige el **mismo código** de producto en las dos (035).
- **Correo único en todo el sistema** (037): un empleado que trabaja en dos sedes necesita dos correos (dos usuarios).
  El administrador de cada sede y el super administrador del grupo también necesitan correos distintos.
- **La 035 no se ha revisado en Docker** (está "Hecha; falta revisión en Docker"). Es **requisito previo** de las
  pruebas manuales de esta spec: antes de probar "Agregar sede" en Docker se revisa la 035 (ingreso del grupo, cambiar
  de empresa, tablero, traslado).
- **Agregar sede no es atómico** (como el alta y los grupos de la 035, son varias transacciones en empresas distintas):
  se valida todo antes; si falla a mitad de camino se repara desde la pantalla de grupos.
- **NIT repetido entre sedes:** la V75 quita el único de la base y Java lo exige (solo se repite dentro de un grupo).
  Sacar una empresa del grupo o pasarla a otro no revisa el NIT (queda anotado; se revisa si causa problemas). Sin el
  único de la base, dos altas simultáneas con el mismo NIT podrían pasar las dos (solo las hace el dueño del software:
  riesgo bajo, aceptado). Es una regla nueva que sale de D54 = (c): se confirma al aprobar la spec; la alternativa es
  mantener el NIT único y que cada sede use otro NIT, lo que no sirve para sucursales de un mismo negocio.
- **Empresas que hoy tienen varias sedes físicas** se quedan así (no se convierten en empresas del grupo); su
  administrador no puede crear más ni desactivarlas.
- Cada sede exige su propio administrador con MFA (regla de `ADMIN_SISTEMA`), aunque el dueño entre como super
  administrador. Si la persona prefiere sedes sin administrador propio, es otra spec.
- La 061 cobra y vence **cada sede por separado**; una sede suspendida sale del tablero del grupo.

## Fuera de alcance
- DNS, certificados y entrar al POS por subdominio. Enviar correos reales (spec 055).
- Que la empresa solicite más sedes desde la app (lo pide por fuera; la consola las abre).
- Integraciones por API con llave (otro sistema que cree sedes).
- Catálogo, precios o clientes compartidos entre sedes; facturación consolidada del grupo; un empleado con un solo
  login en varias sedes (límites de la 035).
- Restablecer la clave del super administrador del grupo (hoy solo se reinicia su MFA o se desactiva; queda para SaaS 4).
- Convertir las sedes físicas que ya existen en empresas del grupo.
- Cambiar la regla de la clave del alta del administrador (hoy 8 caracteres con letra y número; D10 pide la fuerte para
  quien administra). Se alinea en otra spec para no romper las altas de las pruebas y la demo.
