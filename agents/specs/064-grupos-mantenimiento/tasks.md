# Tasks 064

Detalle en `plan.md`. Una task a la vez; `[x]` solo con sus pruebas en verde. Javadoc en todo método y campo nuevo
(doclint del CI); sin dependencias nuevas; sin migraciones; la UI no decide permisos del servidor.

- [x] T1 Backend: acciones de auditoría, DTOs (renombrar, confirmaciones, `tieneTraslados`) y repositorio de traslados.
- [x] T2 Backend: `renombrar` y `eliminar` en el servicio y el controlador, con sus pruebas.
- [x] T3 Backend: confirmación de correo y clave al agregar dueño, con sus pruebas.
- [x] T4 Backend: prueba de integración con MySQL de eliminar.
- [x] T5 Frontend: servicio y tipos.
- [x] T6 Frontend: pantalla Grupos según el mockup, con sus pruebas; "Ver ficha" abre la empresa.
- [ ] T7 Verificación completa (verify, doclint, ng test, ng build) y revisión en Docker con evidencia.
