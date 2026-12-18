# 064 - Grupos: de "fábrica" a consulta y mantenimiento

**Estado:** **Aprobada (2026-12-18)** (la persona pidió construirla en la misma conversación, sobre el mockup aprobado) ·
**Rama:** `feature/grupos-mantenimiento` · **Depende de:** 035, 060, 061 · **Responsable:** DiegoA-01 ·
**Migración:** ninguna (la auditoría de plataforma guarda la acción como texto, `VARCHAR(60)`)

## Objetivo
La pantalla **Grupos** de la consola nació con la spec 035, cuando era la única forma de armar un grupo (crear grupo,
asignar empresas, crear super administrador). Desde la 060, **"Agregar sede"** en la ficha de la empresa hace todo eso en
un paso. Hoy la pantalla confunde: invita a crear grupos vacíos (quedan grupos basura que no se pueden borrar) y no
muestra el estado ni el vencimiento de cada sede. Esta spec la convierte en la pantalla para **consultar y mantener**
los grupos.

## Comportamiento
### Pantalla (consola › Grupos)
1. Se quita el bloque **"Crear grupo"**. Arriba, una ayuda: "Para abrir una sede nueva usa 'Agregar sede' en la ficha
   de la empresa: el grupo se crea solo".
2. **Buscador** (nombre del grupo, nombre o NIT de una sede, nombre o correo de un dueño) y **filtro**: Todos, Con
   sedes, Vacíos. Se filtra en la pantalla con lo que ya trajo.
3. **Cada grupo es una tarjeta** con su nombre, cuántas sedes tiene y el botón **Renombrar**.
4. **Sedes del grupo:** nombre comercial (o razón social si no tiene), NIT, **estado** y **vencimiento** de la
   suscripción (salen de la lista de empresas de la consola que ya existe: `GET /api/plataforma/empresas`), botón
   **Ver ficha** (abre el detalle de esa empresa en Empresas) y botón **Quitar del grupo** (con confirmación).
5. **Unir empresa existente** (antes "Asignar empresa"), con la ayuda "Solo para una empresa que ya existía por
   separado. Para una sede nueva usa 'Agregar sede'". Si la empresa elegida está en otro grupo, se avisa antes.
6. **Dueños (super administradores):** nombre, correo, estado y segundo factor; **Desactivar/Activar** y **Reiniciar
   segundo factor** (con confirmación), y **Agregar otro dueño**: nombre, correo escrito dos veces y clave escrita
   dos veces (como en "Agregar sede", D55).
7. **Grupo vacío** (sin sedes): se ve distinto ("Sin empresas") y tiene **Eliminar grupo** (con confirmación). Si
   tiene dueños o traslados, el botón no sale y se explica por qué.
8. Cada acción muestra un aviso de éxito o el mensaje de error del servidor, y la pantalla se recarga sola.

### Backend (consola, token de plataforma con MFA)
9. **Renombrar:** `PATCH /api/plataforma/grupos/{id}` con `{nombre}` (obligatorio, 1 a 150, sin espacios de sobra).
   Nombre repetido con otro grupo (sin distinguir mayúsculas) → 409 `GRUPO_DUPLICADO`. Queda en la auditoría de
   plataforma (`GRUPO_RENOMBRAR`) con el antes y el después.
10. **Eliminar:** `DELETE /api/plataforma/grupos/{id}` → 204. Solo si el grupo **no tiene empresas, ni super
    administradores (activos o no), ni traslados**; si no, 409 `GRUPO_CON_DATOS` con el motivo. Queda en la
    auditoría (`GRUPO_ELIMINAR`) con el nombre.
11. **Agregar dueño:** `POST /api/plataforma/grupos/{id}/super-admin` pide además `confirmarCorreo` y
    `confirmarPassword`; si no coinciden, 400 y no se crea nada (D55).
12. La lista de grupos (`GET /api/plataforma/grupos`) dice además, por grupo, si tiene traslados (`tieneTraslados`),
    para que la pantalla sepa si se puede eliminar.
13. Un grupo que no existe → 404. La consola sigue sin leer datos de negocio.

## Fuera de alcance
- Crear grupos desde esta pantalla (el endpoint `POST /api/plataforma/grupos` se conserva, pero la UI ya no lo usa).
- Borrar super administradores (solo se desactivan) y fusionar grupos.

## Criterios de aceptación
- [ ] La pantalla no muestra "Crear grupo" y explica que las sedes nuevas se abren con "Agregar sede".
- [ ] Cada sede del grupo muestra estado y vencimiento; "Ver ficha" abre su detalle.
- [ ] Buscador y filtro funcionan.
- [ ] Renombrar cambia el nombre; con un nombre repetido el servidor responde 409 y la pantalla lo dice.
- [ ] Un grupo vacío se elimina; uno con empresas, dueños o traslados responde 409 `GRUPO_CON_DATOS`.
- [ ] Agregar dueño exige correo y clave escritos dos veces; distintos → 400.
- [ ] Quitar, unir, desactivar, reiniciar segundo factor siguen funcionando, con confirmación donde aplica.
- [ ] Renombrar y eliminar quedan en la auditoría de plataforma.
- [ ] Pruebas unitarias del servicio y del controlador, prueba de integración con MySQL, pruebas de la pantalla.
