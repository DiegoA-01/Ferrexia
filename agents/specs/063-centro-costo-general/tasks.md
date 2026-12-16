# Tasks 063

Detalle de cada paso en `plan.md`. Una task a la vez; se marca `[x]` solo con sus pruebas en verde. Rama de construcción
`feature/centro-costo-general`, sacada de `develop` **con la V79 ya mezclada** (D50).

**Reglas de oro que aplican a toda la spec:** empresa del JWT (repositorios con `@TenantId`; el SQL a mano lleva
`empresa_id`); toda consulta nueva con su prueba de fuga en `AislamientoEmpresasTest`; los endpoints que se tocan
conservan su `@RequierePermiso`; no se edita ninguna `V*` ya ejecutada (solo se crea la V80); Javadoc en todo método y
campo nuevo (doclint del CI); sin dependencias nuevas; la UI no calcula ni decide permisos del servidor.

**No se toca:** `SolicitudService` (sigue el 409 `SIN_CENTRO_COSTO`, sin respaldo a General), `PresupuestoService`,
`InformeComprasService`, `ExportacionService`, `ProveedorService`, las migraciones V1 a V79, `CLAUDE.md`, otras specs
(055 incluida) ni pantallas fuera de Usuarios y del catálogo de Configuración.

## Antes de programar
- [ ] T0a: La persona toma D63 a D67 (recomendadas: todas (a)); si alguna cambia, corregir spec y plan primero
- [x] T0b (2026-12-16): La persona aprueba la spec; la V79 (`fix/pago-suscripcion-meses`) ya está mezclada en `develop`

## Construcción (rama `feature/centro-costo-general`, V80)
- [ ] T1: `V80__centro_costo_general.sql` (columna `sistema`, adoptar `GEN` existente, crear `GEN` por empresa, asignar
      usuarios que pueden solicitar; SQL exacto en el plan §1). `CentroCosto.sistema`, `CentroCostoResponse.sistema`,
      `CentroCostoRepository.findFirstBySistemaTrue` y `findByCodigoIgnoreCase`. `./mvnw clean`; `contextLoads` en
      verde.
      Cierra: el contexto arranca con la V80 aplicada en `supply_core_test`.
- [ ] T2: `empresa/service/CentroCostoGeneral.java` (`CODIGO`, `NOMBRE`, `asegurar`, `id`).
      Cierra: `CentroCostoGeneralTest` (nuevo).
- [ ] T3: Proteger General en `CentroCostoService.actualizar` y `cambiarEstado` (409 `CENTRO_GENERAL_PROTEGIDO`, el 404
      va antes) y Javadoc de `CentroCostoController`.
      Cierra: casos nuevos en `SedeYCentroCostoServiceTest`.
- [ ] T4: `usuario/service/CentroCostoUsuario.java` (`puedeSolicitar`, `ajusteSolicitar` con `empresa_id` a mano,
      `resolver`, `completar`); `UsuarioService.crear` y `actualizar` usan `resolver`; quitar
      `validarCentroDelSolicitante` y `CENTRO_COSTO_REQUERIDO`.
      Cierra: `CentroCostoUsuarioTest` (nuevo) y `UsuarioServiceTest` ajustado.
- [ ] T5: Los otros caminos: `EmpresaAltaService.sembrarAdministrador` (asegurar y asignar antes de guardar),
      `GrupoVinculoService.vincular` (las dos ramas), `UsuarioPermisoService.cambiar` y `RolService.editar` (solo si
      el rol gana el permiso; `UsuarioRepository.findByRoles_Id`), `DataInitializer`.
      Cierra: `EmpresaAltaServiceTest` y `GrupoVinculoServiceTest` ajustados.
- [ ] T6: `CentroCostoGeneralIntegracionTest` con MySQL real (los 7 casos del plan §4).
      Cierra: la prueba en verde con `./mvnw -q verify`.
- [ ] T7: Fugas en `AislamientoEmpresasTest`: `cadaEmpresaVeSoloSuGeneral`, `elUsuarioNuevoRecibeElGeneralDeSuEmpresa`,
      `elAjusteDeSolicitarLeeSoloSuEmpresa`; revisar las pruebas que cuentan centros de la empresa A.
      Cierra: `AislamientoEmpresasTest` completo en verde.
- [ ] T8: Front: `npm run api:tipos`; Usuarios (campo solo si puede solicitar, General elegido, sin "Sin centro de
      costo", guardar sin centro si no aplica, chip conservado); catálogo de Configuración (`protegida` en
      `catalogos.ts`, chip "Del sistema", sin Desactivar, código bloqueado).
      Cierra: `usuarios.spec.ts` y `catalogo.spec.ts` (Vitest), `npm test` y `npx ng build`.
- [ ] T9: Revisado en Docker **con evidencia**: `docker compose up -d --build` sobre una base con datos (sin `down -v`);
      consultas del plan (un `GEN` del sistema por empresa, usuarios antes y después, `flyway_schema_history` con la
      80); empresa nueva por la consola con su admin en General y su primera solicitud sin `SIN_CENTRO_COSTO`; 409 al
      desactivar General en los registros. Marcar criterios de aceptación y el índice.

## Puerta de verificación (la corre el hilo principal antes del commit; no basta el reporte)
```
cd backend && ./mvnw clean && ./mvnw -q verify
cd backend && sh mvnw -B -ntp -q org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc -Ddoclint=all -Dshow=private
   -> ninguna línea "warning:" ni "error:"
cd frontend && npm test && npx ng build
```
Más: una prueba de fuga por cada consulta nueva (T7) y T9 solo con filas de la base o peticiones en los registros.
