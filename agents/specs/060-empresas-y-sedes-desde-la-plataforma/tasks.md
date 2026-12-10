# Tasks 060

Detalle de cada paso en `plan.md`. Una task a la vez; se marca `[x]` solo con sus pruebas en verde.

## Antes de programar
- [x] T0a: D54 = (c) (sede = empresa del grupo, 035) y D55 = (a) (correo escrito dos veces) tomadas el 2026-12-10;
      spec, plan y tasks corregidos; V75 reservada en `agents/specs/README.md`
- [x] T0b (2026-12-10): La persona aprueba la spec (incluida la regla nueva de NIT repetido solo dentro de un grupo, que sale de
      D54 = c)

## Construcción (rama `feature/plataforma-empresas`, V75)
- [ ] T1: `V75__empresa_datos_y_sede_principal.sql` (columnas de empresa, subdominio único, NIT sin único global,
      sede principal donde falte, fechas de la suscripción, nombre del permiso `SEDE_GESTIONAR`; confirmar antes el
      nombre del índice del NIT); campos en `Empresa` y `Suscripcion`; `./mvnw clean`; `contextLoads` en verde
- [ ] T2: `DatosEmpresa` (subdominio, reservados, confirmación, fin de prueba, inicio razonable, `nitPermitido`) y
      `EmpresaRepository.findByNitIgnoreCase` / `existsBySubdominio` / `existsBySubdominioAndIdNot`; `DatosEmpresaTest`
- [ ] T3: Alta: `EmpresaCrearRequest` (campos nuevos y constructor corto), `EmpresaAltaService` (fechas y sede
      principal; `deshacer` la borra), `EmpresaPlataformaService.crear` (confirmaciones, subdominio, NIT con
      `NitCompartido`, reloj), respuestas `EmpresaPlataformaResponse` y `EmpresaDetalleResponse` (administradores y
      grupo, sin sedes físicas), `administradorDe` sin el usuario interno del grupo; pruebas en
      `EmpresaPlataformaServiceTest` y del alta
- [ ] T4: Editar (`PUT /{id}`, NIT solo repetido dentro del grupo) y ajustar prueba (`PUT /{id}/prueba`) con
      auditoría de cambios; `AccionPlataforma` nuevas; pruebas
- [ ] T5: Restablecer la clave del administrador (`POST /{id}/administrador/clave`) con
      `UsuarioService.restablecerPorPlataforma` y reinicio de MFA opcional; pruebas (clave fuerte, 404 sin
      `ADMIN_SISTEMA`, 409 al usuario interno del grupo, sin la clave en auditoría ni log)
- [ ] T6: Agregar sede (`POST /{id}/sedes`): `AgregarSede`, `SuperAdminNuevo`, `SedeAgregadaResponse`,
      `SedeClientePlataformaService` (validar todo antes; alta; crear grupo y asignar la origen si no tiene; asignar la
      sede; crear super administrador; auditoría `EMPRESA_SEDE_AGREGAR`, también si falla a mitad);
      `SedeClientePlataformaServiceTest`
- [ ] T7: `SedeController` sin `POST` ni `PATCH`; `SedeService` sin `crear` ni `cambiarEstado`;
      `SedeYCentroCostoServiceTest` y `EmpresaModuloControllerTest` (405 y PUT con permiso)
- [ ] T8: Fugas en `AislamientoEmpresasTest`: sede reescrita con la sede principal, agregar sede crea una empresa
      aislada en el grupo, NIT repetido solo dentro del grupo, token de empresa en las rutas nuevas de la consola,
      restablecer con correo de otra empresa, `administradorDe` sin el usuario del grupo; alta con los campos nuevos;
      aserción de la migración
- [ ] T9: `scripts/sembrar_demo.py`: alta con los campos nuevos y uso de la sede principal en vez de `POST /api/sedes`
- [ ] T10: Front de la consola: formulario de empresa reutilizable (alta en tres grupos con confirmaciones), detalle
      con todos los datos, "Creada el" y tarjeta Grupo y sedes, editar, ajustar prueba, restablecer clave, Agregar
      sede (con grupo y super administrador cuando hace falta); textos de la auditoría global; Vitest
- [ ] T11: Front de la empresa: catálogo "Sede" sin crear ni activar/desactivar y con la nota; Vitest;
      `npm run api:tipos`
- [ ] T12: `./mvnw verify`, `npm test`; revisión en Docker de la 035 (requisito previo) y luego de esta spec (empresa
      en prueba de 7 días, editar, restablecer y entrar, agregar sede con super administrador, entrar por
      `/grupo/ingreso` a las dos, empleado que solo ve su sede, traslado y tablero, admin sin "Nueva sede"); marcar
      criterios de aceptación y el índice
