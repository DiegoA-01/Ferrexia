# Plan 064

Rama `feature/grupos-mantenimiento`, sacada de `style/ocultar-sede` (que trae `style/ventanas-opcion-a` y
`style/registrar-pago-en-empresa`, aún sin mezclar en `develop`): la pantalla usa el estilo de ventanas de esas ramas.
Sin migración.

## Lo que hay hoy (leído en el código)
- `grupo/controller/PlataformaGrupoController` (`/api/plataforma`): `GET/POST /grupos`, `PUT /empresas/{id}/grupo`,
  `POST /grupos/{id}/super-admin`, `PATCH /grupos/{id}/super-admin/{usuario}`, `POST .../reiniciar-mfa`.
- `grupo/service/GrupoPlataformaService`: `listar`, `crear` (409 `GRUPO_DUPLICADO`), `asignarEmpresa`,
  `crearSuperAdmin`, `cambiarEstado`, `reiniciarMfa`; audita con `AuditoriaPlataformaService.registrar` y
  `AccionPlataforma` (enum guardado como texto en `auditoria_plataforma.accion VARCHAR(60)`).
- Llaves foráneas a `grupo_empresa(id)` (V57): `empresa.grupo_id`, `usuario_grupo.grupo_id`, `traslado_grupo.grupo_id`.
- `GrupoDtos.GrupoResponse(id, nombre, activo, empresas[id, razonSocial], superAdmins[...])`.
- Frontend: `features/plataforma/grupos.ts` (plantilla en línea), `grupos.spec.ts`, `core/servicios/plataforma.service.ts`.
  La lista de empresas de la consola (`EmpresaPlataformaResponse`) ya trae `nombreComercial`, `nit`, `estado`,
  `venceEn`, `situacion` y `grupoId`.

## Backend
1. `AccionPlataforma`: `GRUPO_RENOMBRAR`, `GRUPO_ELIMINAR`.
2. `GrupoDtos`: `GrupoRenombrarRequest(@NotBlank @Size(max=150) nombre)`; `SuperAdminCrearRequest` suma
   `confirmarCorreo` y `confirmarPassword` (`@NotBlank`); `GrupoResponse` suma `boolean tieneTraslados`.
3. `TrasladoGrupoRepository.existsByGrupoId(Long)` (y el conteo por grupo para la lista sin N+1: una consulta que
   devuelva los `grupoId` con traslados).
4. `GrupoPlataformaService`:
   - `renombrar(id, nombre)`: 404 si no existe; `trim`; si es igual (sin distinguir mayúsculas) a otro grupo → 409
     `GRUPO_DUPLICADO`; guarda; audita `GRUPO_RENOMBRAR` con "antes → después".
   - `eliminar(id)`: 404 si no existe; 409 `GRUPO_CON_DATOS` si tiene empresas, super administradores o traslados
     (mensaje dice cuál); borra; audita `GRUPO_ELIMINAR` con el nombre.
   - `crearSuperAdmin`: antes de todo, si `correo` ≠ `confirmarCorreo` (sin distinguir mayúsculas, tras `trim`) o
     `password` ≠ `confirmarPassword` → 400 (mismo código que usa la 060 para el alta; reutilizarlo).
   - `listar`: llena `tieneTraslados`.
5. `PlataformaGrupoController`: `PATCH /grupos/{id}` y `DELETE /grupos/{id}` (204), con Javadoc.

## Frontend
6. `plataforma.service.ts`: `renombrarGrupo(id, nombre)`, `eliminarGrupo(id)`; `crearSuperAdmin` manda las
   confirmaciones. Regenerar `esquema.ts` (`npm run api:tipos` o a mano, igual que en la 063).
7. `grupos.ts` reescrita según el mockup aprobado: sin "Crear grupo"; buscador y filtro; tarjeta por grupo con
   Renombrar (ventana `sc-ventana-vidrio` con el estilo opción A), tabla de sedes (estado y vencimiento cruzando con
   la lista de empresas; "Ver ficha" navega a Empresas abriendo esa ficha), Quitar del grupo (confirmación), Unir
   empresa existente (con aviso si viene de otro grupo), Dueños (Desactivar/Activar, Reiniciar segundo factor con
   confirmación, Agregar otro dueño en ventana con correo y clave dos veces), Eliminar grupo solo si está vacío, sin
   dueños y sin traslados. Si la pantalla de Empresas no sabe abrir una ficha por parámetro, sumarle un
   `?empresa={id}` que la abra al cargar.

## Pruebas
- `GrupoPlataformaServiceTest`: renombrar (ok, duplicado, no existe, auditoría); eliminar (ok, con empresas, con
  dueños, con traslados, no existe, auditoría); super administrador con confirmaciones distintas → 400 sin crear.
- `PlataformaGrupoControllerTest` (o el que exista): rutas, 204, 409, 400 de validación.
- Integración con MySQL (`*IntegracionTest`, perfil `test`): eliminar un grupo vacío borra la fila; con una empresa da
  409 y no borra.
- No hay tabla de negocio nueva ni consulta con `empresa_id`: no aplica prueba de fuga nueva (la consola no lee
  negocio).
- Frontend (`grupos.spec.ts`): no sale "Crear grupo"; estado y vencimiento de cada sede; buscador y filtro;
  renombrar manda PATCH; eliminar solo en grupo vacío y manda DELETE tras confirmar; agregar dueño valida las
  confirmaciones y las manda; quitar/unir/desactivar/reiniciar siguen llamando a su endpoint.
