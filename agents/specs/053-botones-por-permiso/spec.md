# 053 - Botones por permiso, no por rol

**Estado:** Hecha (2026-12-02, revisada en Docker con el Dueño) · **Rama:** `feature/reunion-4` · **Depende de:** 022, 047, 050
· **Responsable:** por asignar · **Punto de la reunión 4:** 2 · **Migración:** ninguna
· **Decisión:** D33 (tomada)

## Objetivo
Que cada botón y acción de la aplicación aparezca según el **permiso** que tiene el usuario, no según el **nombre de su
rol**. Hoy el backend ya decide todo por permisos (222 endpoints con `@RequierePermiso`) y el Dueño tiene todos los
permisos (D25), pero unos 55 lugares del frontend preguntan `sesion.tieneRol(['COMPRADOR'])`, `['ALMACENISTA']`,
`['ADMINISTRATIVO']`, `['ADMIN_COMPRAS']`… Por eso el Dueño, y cualquier rol propio que la empresa cree, no ven opciones
que sí pueden usar.

Casos encontrados en la revisión del 2026-12-02:
- El Dueño entra a "Nueva RFQ" si escribe la dirección, pero no ve el botón "Nueva RFQ" (`rfq-lista.ts:63`) ni
  "Crear RFQ" en la solicitud aprobada (`aprobaciones.ts:77`).
- El Dueño no ve "Editar datos" del proveedor ni sus categorías (`proveedores.ts:77`, `puedeDecidir`).
- El Dueño de la demo no tiene centro de costo y no puede hacer solicitudes (`scripts/sembrar_demo.py`).

## Comportamiento
1. **Regla (D33):** un botón o acción se muestra si el usuario tiene el permiso que exige el endpoint que llama
   (`sesion.tienePermiso(...)`), más las condiciones de estado que ya existen (módulo activo, solo lectura por mora,
   estado del documento).
2. Se quedan con rol, a propósito, solo los casos que dependen de **quién es** el usuario y no de qué puede hacer:
   autoaprobación del Dueño (D30), reglas del Dueño (D23, D24, D29), textos como "Tú, como dueño de la empresa" y
   los avisos del inicio que se arman por rol. Cada uno queda listado en el plan con su razón.
3. Si un botón llama un endpoint cuyo permiso no existe o no coincide, se anota y se decide antes de crear uno.
4. La demo le asigna centro de costo al Dueño para que pueda pedir desde el principio.

## Criterios de aceptación
- [x] Tabla completa de `tieneRol([...])` del frontend con endpoint, permiso y cambio (en `plan.md`).
- [x] Ningún botón de acción depende del nombre del rol, salvo las excepciones listadas.
- [x] El Dueño ve Nueva RFQ, Crear RFQ, Editar proveedor (con categorías), Pagar, Registrar recepción y demás.
- [x] Un rol propio con el permiso ve el botón y uno sin el permiso no (pruebas).
- [x] El Dueño de la demo tiene centro de costo y puede crear solicitudes.
- [x] Revisado en Docker con el Dueño y el cajero (el jefe de compras queda cubierto por las pruebas; falta verlo en Docker).

## Fuera de alcance
- Cambiar qué permisos tiene cada rol plantilla (eso es de la spec 047 y de las migraciones de permisos).
- Cambiar permisos del backend: si aparece un hueco, se anota y se decide aparte.
