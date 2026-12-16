# Plan 063

Escrito por el arquitecto el 2026-12-16 contra `spec/centro-costo-general` (= `fix/pago-suscripcion-meses`, 8499dca, con
la V79). Rama de construcción `feature/centro-costo-general`, sacada de `develop` **con la V79 ya mezclada** (D50: la
V80 no puede entrar antes que la V79). **Migración V80** (reservada). El plan asume las recomendaciones
**D63 = (a), D64 = (a), D65 = (a), D66 = (a), D67 = (a)**; si la persona elige otra cosa, se corrige primero este plan.

## Lo que hay hoy (leído en el código)
- **Tabla** `centro_costo` (V1): `id`, `empresa_id`, `codigo VARCHAR(30)`, `nombre VARCHAR(150)`, `activo`; la V17 dejó
  el único `uq_centro_costo_empresa_codigo (empresa_id, codigo)`. `usuario.centro_costo_id` es NULL y con FK (V1).
  La V2 siembra la empresa demo; ninguna migración siembra centros de costo.
- **Entidad** `empresa/entity/CentroCosto.java` con `@TenantId`. **Servicio** `empresa/service/CentroCostoService.java`:
  `listar`, `obtener`, `crear`, `actualizar` (valida código repetido con `existsByCodigoIgnoreCaseAndIdNot`, 409
  `CODIGO_DUPLICADO`), `cambiarEstado`; no hay borrado. **Controlador** `CentroCostoController` (`/api/centros-costo`,
  `@UsuarioInterno`; POST, PUT y PATCH activar/desactivar con `CENTRO_COSTO_GESTIONAR`). `CentroCostoResponse(id,
  codigo, nombre, activo)`. Validadores: `@CentroCostoActivo` (usuarios) y `@CodigoCentroCostoUnico` (alta).
- **Usuarios** `usuario/service/UsuarioService.java`: `crear` (≈l.124) y `actualizar` (≈l.150) llaman a
  `validarCentroDelSolicitante` (≈l.193), que solo exige centro al **rol** `SOLICITANTE` (409
  `CENTRO_COSTO_REQUERIDO`) y guardan `req.centroCostoId()` tal cual. `UsuarioRequest` y `UsuarioUpdateRequest` traen
  `@CentroCostoActivo Long centroCostoId` (opcional).
- **Permiso de solicitar:** `Permisos.SOLICITUD_GESTIONAR` (V43; la V61 se lo dio a `ADMIN_SISTEMA`, `ADMINISTRADOR`,
  `ADMIN_COMPRAS`, `COMPRADOR`; ya lo tenía `SOLICITANTE`). Es el de `POST /api/solicitudes`. Roles propios (V44)
  pueden traerlo; permisos sueltos en `usuario_permiso (usuario_id, permiso_id, empresa_id, concedido)` lo suman o
  quitan (`UsuarioPermisoService.cambiar`, SQL a mano con `empresa_id`). `PermisosService.efectivos` decide con los
  roles del JWT; aquí hace falta decidir sobre un usuario que **no** es la sesión.
- **Solicitud:** `SolicitudService.centroCostoDe` (≈l.412) lanza 409 `SIN_CENTRO_COSTO` o `CENTRO_COSTO_INACTIVO`. No
  cambia.
- **Altas:** `EmpresaAltaService.sembrarAdministrador` (≈l.146) crea el admin `ADMIN_SISTEMA` sin centro, pesos,
  categorías de caja y "Sede principal", dentro de `EmpresaContexto.como(empresaNueva)`. "Agregar sede"
  (`SedeClientePlataformaService.agregar`) pasa por `EmpresaPlataformaService.crear` → mismo `sembrarAdministrador`.
  `GrupoVinculoService.vincular` (≈l.90) crea o reactiva el usuario Dueño del super administrador en cada empresa (ya
  corre dentro de la empresa: `GrupoPlataformaService` lo llama con `EmpresaContexto.como`). `DataInitializer` crea el
  admin de la primera empresa en desarrollo. `ProveedorService` crea usuarios PROVEEDOR (no solicitan: no se toca).
- **Roles propios:** `RolService.editar` (≈l.109) reemplaza los permisos del rol.
- **Front:** `features/usuarios/usuarios.{ts,html}`: ya tiene `PERMISO_SOLICITAR = 'SOLICITUD_GESTIONAR'`,
  `rolesDanSolicitar`, `ajusteSolicitar` (leído de la ficha de permisos al editar), `faltaCentro`,
  `avisoCentroSolicitudes` y `sinCentroConSolicitudes` (chip de la l.51). El campo está en `usuarios.html` ≈l.122 con la
  opción "Sin centro de costo". `centros` se carga con `compras.centros()` filtrado a activos. La pantalla de centros es
  el catálogo genérico `features/configuracion/catalogo.{ts,html}` con la entrada `centros-costo` de `catalogos.ts`.

## Reglas que aplican
1. **Empresa del JWT:** el "General" se busca con el repositorio de `CentroCosto` (`@TenantId`: Hibernate filtra). La
   consulta nueva de permisos sueltos es SQL a mano: lleva `empresa_id = EmpresaContexto.requerida()`. Fuga en
   `AislamientoEmpresasTest`.
2. **Permisos:** no hay endpoints nuevos; los que se tocan conservan su `@RequierePermiso` (`CENTRO_COSTO_GESTIONAR`,
   `USUARIO_GESTIONAR`, etc.). Un 404 de otra empresa va **antes** del 409 de protección (primero `buscar(id)`).
3. **Migración nueva** `V80`; no se edita ninguna `V*`. `./mvnw clean` después de crearla.
4. **Auditoría:** los cambios de centro de un usuario ya salen en `USUARIO_EDITAR` (`describir` incluye
   `centroCostoId`). La creación automática de "General" en el alta no se audita en la empresa (no hay sesión de
   empresa); la alta ya queda en `EMPRESA_CREAR` de la plataforma. La asignación por permiso suelto o rol propio queda
   en la auditoría de esa acción (sumar al detalle `centroGeneral=<n usuarios>`).
5. **Sin dinero ni stock** en esta spec. Javadoc en todo método y campo nuevo; doclint del CI sin avisos; sin
   dependencias nuevas.

## 1. Base de datos: V80
Archivo `backend/src/main/resources/db/migration/V80__centro_costo_general.sql`:
```sql
-- Spec 063: centro de costo "General" (GEN) en cada empresa, protegido (D63 = a), y asignado a quien puede
-- hacer solicitudes de compra y no tiene centro (D65 = a).
ALTER TABLE centro_costo
    ADD COLUMN sistema TINYINT(1) NOT NULL DEFAULT 0
        COMMENT 'Centro General de la empresa: no se desactiva ni cambia su código (spec 063)';

-- D64 = a: si la empresa ya tenía un centro GEN, ese es su General (se reactiva y conserva su nombre).
UPDATE centro_costo SET sistema = 1, activo = 1 WHERE codigo = 'GEN';

-- Las demás empresas reciben uno nuevo.
INSERT INTO centro_costo (empresa_id, codigo, nombre, activo, sistema)
SELECT e.id, 'GEN', 'General', 1, 1
FROM empresa e
WHERE NOT EXISTS (SELECT 1 FROM centro_costo c WHERE c.empresa_id = e.id AND c.codigo = 'GEN');

-- Usuarios internos sin centro que pueden solicitar: permiso sumado a mano, o por un rol y no quitado a mano.
UPDATE usuario u
JOIN centro_costo g ON g.empresa_id = u.empresa_id AND g.sistema = 1
SET u.centro_costo_id = g.id
WHERE u.centro_costo_id IS NULL
  AND u.proveedor_id IS NULL
  AND (
        EXISTS (SELECT 1 FROM usuario_permiso up JOIN permiso p ON p.id = up.permiso_id
                WHERE up.usuario_id = u.id AND up.empresa_id = u.empresa_id
                  AND p.codigo = 'SOLICITUD_GESTIONAR' AND up.concedido = 1)
     OR (    EXISTS (SELECT 1 FROM usuario_rol ur
                     JOIN rol_permiso rp ON rp.rol_id = ur.rol_id
                     JOIN permiso p ON p.id = rp.permiso_id
                     WHERE ur.usuario_id = u.id AND p.codigo = 'SOLICITUD_GESTIONAR')
         AND NOT EXISTS (SELECT 1 FROM usuario_permiso up JOIN permiso p ON p.id = up.permiso_id
                         WHERE up.usuario_id = u.id AND up.empresa_id = u.empresa_id
                           AND p.codigo = 'SOLICITUD_GESTIONAR' AND up.concedido = 0))
  );
```
Notas para el programador:
- La comparación `codigo = 'GEN'` no distingue mayúsculas (cotejamiento por defecto `_ci`); los códigos se guardan en
  mayúsculas de todos modos.
- Incluye a los usuarios internos del super administrador (`interno_grupo = 1`): son Dueño y pueden solicitar.
- Ninguna subconsulta lee `usuario` (no hay error 1093 de MySQL).
- No se agrega índice: el único `(empresa_id, codigo)` ya impide dos `GEN` en una empresa, y `sistema = 1` solo lo
  lleva el `GEN` (lo garantiza Java).

## 2. Backend

### 2.1 Entidad, DTO y repositorio
- `CentroCosto`: campo `private boolean sistema;` con `@Column(nullable = false)` y Javadoc ("Centro General de la
  empresa (spec 063): no se desactiva ni cambia su código. Solo lo marca {@code CentroCostoGeneral}"). Sin setter
  público en los DTO: ningún request lo trae.
- `CentroCostoResponse`: suma `boolean sistema` (al final; actualizar `@param` y `of`).
- `CentroCostoRepository`: `Optional<CentroCosto> findFirstBySistemaTrue()` y `Optional<CentroCosto>
  findByCodigoIgnoreCase(String codigo)`, con Javadoc (filtra `@TenantId`).

### 2.2 `CentroCostoGeneral` (nuevo, `empresa/service/CentroCostoGeneral.java`, `@Service`)
- Constantes públicas `CODIGO = "GEN"` y `NOMBRE = "General"` (Javadoc).
- `@Transactional public Long asegurar()`: en la empresa del contexto, busca `findByCodigoIgnoreCase(CODIGO)`. Si
  existe: `sistema = true`, `activo = true` (D64 = a) y devuelve su id. Si no: crea `GEN` / `General`, activo y del
  sistema (`saveAndFlush`) y devuelve el id. Sin auditoría (regla 4).
- `@Transactional public Long id()`: `findFirstBySistemaTrue().map(CentroCosto::getId).orElseGet(this::asegurar)`.
  El `orElseGet` cubre empresas creadas sin pasar por el alta (p. ej. la empresa B de `AislamientoEmpresasTest`, que se
  inserta por SQL).
- Javadoc en clase, constructor y métodos (`@return`, `@throws` si aplica).

### 2.3 `CentroCostoService` (proteger "General")
- `actualizar(id, req)`: después de `buscar(id)` y de normalizar, si `c.isSistema()` y el código nuevo no es
  `CentroCostoGeneral.CODIGO` → `NegocioException("CENTRO_GENERAL_PROTEGIDO", "El centro General es del sistema: su
  código no se cambia")`. El nombre sí se guarda.
- `cambiarEstado(id, false)`: si `c.isSistema()` → `NegocioException("CENTRO_GENERAL_PROTEGIDO", "El centro General no
  se puede desactivar: es el centro por defecto de quien hace solicitudes")`. Activarlo no hace nada distinto.
- Actualizar el Javadoc de la clase y los `@throws`. Sin borrado (no se agrega).
- `CentroCostoController`: solo Javadoc de los nuevos 409 en `actualizar` y `desactivar`.

### 2.4 Quién puede solicitar: `CentroCostoUsuario` (nuevo, `usuario/service/CentroCostoUsuario.java`, `@Component`)
Una sola regla para todos los caminos (D67 = a):
- `static boolean puedeSolicitar(Set<Rol> roles, Boolean ajuste)`: si `ajuste != null` devuelve `ajuste`; si no,
  algún rol tiene en `getPermisos()` el código `Permisos.SOLICITUD_GESTIONAR`.
- `Boolean ajusteSolicitar(Long usuarioId)`: `jdbc.query("SELECT up.concedido FROM usuario_permiso up JOIN permiso p ON
  p.id = up.permiso_id WHERE up.usuario_id = ? AND up.empresa_id = ? AND p.codigo = ?", ...)` con
  `EmpresaContexto.requerida()` y `Permisos.SOLICITUD_GESTIONAR`; `null` si no hay ajuste o `usuarioId == null`.
- `Long resolver(Set<Rol> roles, Long usuarioId, Long pedido)` (crear y editar; D66 = a): si no puede solicitar →
  `null`; si `pedido != null` → `pedido`; si no → `general.id()`.
- `boolean completar(Usuario u)` (los demás caminos; nunca borra): si `u.getProveedorId() == null`,
  `u.getCentroCostoId() == null` y puede solicitar (roles de `u` + su ajuste) → `u.setCentroCostoId(general.id())` y
  devuelve `true`.
- Dependencias: `CentroCostoGeneral`, `JdbcTemplate`. Javadoc en todo.

### 2.5 Caminos que asignan "General"
- `UsuarioService.crear`: `u.setCentroCostoId(centroCostoUsuario.resolver(rolesNuevos, null, req.centroCostoId()))`.
- `UsuarioService.actualizar`: `u.setCentroCostoId(centroCostoUsuario.resolver(roles, id, req.centroCostoId()))`.
- Quitar `validarCentroDelSolicitante` y el código `CENTRO_COSTO_REQUERIDO` (ya no puede ocurrir). Agregar el
  colaborador al constructor (con `@param`).
- `UsuarioPermisoService.cambiar`: después de guardar los ajustes y de `permisosService.limpiar()`, `boolean asignado =
  centroCostoUsuario.completar(u)`; si `asignado`, sumar `"; centro=GEN"` al detalle de la auditoría.
- `RolService.editar`: si el rol **no** tenía `SOLICITUD_GESTIONAR` y ahora sí, recorrer sus usuarios
  (`usuarioRepository.findByRoles_Id(id)`, nuevo, con Javadoc; filtra `@TenantId`) y llamar `completar`; sumar
  `"; centroGeneral=<n>"` al detalle de `ROL_EDITAR`. Quitar el permiso no toca a nadie.
- `GrupoVinculoService.vincular`: en las dos ramas (reactivar y crear), `centroCostoUsuario.completar(u)` antes de
  devolver (en la de crear, antes de `saveAndFlush`).
- `EmpresaAltaService.sembrarAdministrador`: primero `Long general = centroCostoGeneral.asegurar();` y
  `admin.setCentroCostoId(general)` antes de `usuarioRepository.save(admin)`. Constructor con el colaborador nuevo
  (`@param`). Actualizar el Javadoc del paso 2 ("... y el centro de costo General (spec 063)"). `deshacer` no cambia: el
  paso 2 es todo o nada.
- `DataInitializer.crearAdminSiHaceFalta`: `admin.setCentroCostoId(centroCostoGeneral.id())`.
- `SolicitudService`: **no se toca** (sigue el 409 `SIN_CENTRO_COSTO`; sin respaldo).

## 3. Frontend
- `npm run api:tipos` (trae `sistema` en `CentroCostoResponse`).
- `features/usuarios/usuarios.ts`:
  - `protected muestraCentro(): boolean` = `ajuste === 'SUMADO' || (ajuste !== 'QUITADO' && rolesDanSolicitar(roles
    del formulario))` (la misma lógica de `avisoCentroSolicitudes` sin mirar el centro).
  - `private general(): number | null` = id del centro con `sistema` en `centros()`.
  - Al abrir "Nuevo", al editar, al `alternarRol` y cuando llega `ajusteSolicitar`: si `muestraCentro()` y el centro
    está en `null`, poner `general()`.
  - `guardar`: `centroCostoId: this.muestraCentro() ? (v.centroCostoId ?? undefined) : undefined`.
  - Quitar `faltaCentro` y `avisoCentroSolicitudes`. Conservar `sinCentroConSolicitudes` (chip, l.51).
- `features/usuarios/usuarios.html` (≈l.120-133): envolver el campo en `@if (muestraCentro())`; quitar la opción
  `Sin centro de costo` y los mensajes de error y aviso; ayuda: "Sus solicitudes de compra se cargan a este centro. Por
  defecto, General."
- `features/configuracion/catalogos.ts`: en `ConfigCatalogo`, campo opcional `protegida?: { campo: string; etiqueta:
  string; fijos: string[]; motivo: string }` (con su comentario); en `centros-costo`: `protegida: { campo: 'sistema',
  etiqueta: 'Del sistema', fijos: ['codigo'], motivo: 'General es el centro por defecto de quien hace solicitudes: no
  se desactiva ni cambia su código.' }`.
- `features/configuracion/catalogo.{ts,html}`: método `protegida(f)`; en la tabla, chip con `etiqueta` (y `title` =
  `motivo`) junto al nombre y **sin** el botón Activar/Desactivar para esa fila; en el formulario, `editable(k)` es
  `false` si se edita una fila protegida y `k.clave` está en `fijos`, con la ayuda = `motivo`.
- La UI no decide permisos de servidor: el 409 `CENTRO_GENERAL_PROTEGIDO` se muestra con `avisos.error` como hoy.

## 4. Pruebas

### Unitarias (JUnit 5 + Mockito)
- `CentroCostoGeneralTest` (nuevo): `asegurar` crea `GEN`/`General` activo y del sistema si no existe; adopta el
  existente (lo marca y lo reactiva, conserva el nombre); `id` devuelve el marcado sin crear; `id` crea si falta.
- `SedeYCentroCostoServiceTest` (existe): desactivar General → 409 `CENTRO_GENERAL_PROTEGIDO` y sigue activo; cambiarle
  el código → 409; cambiarle el nombre → ok y auditado; desactivar un centro normal → ok; activar General → ok;
  `CentroCostoResponse.of` trae `sistema`.
- `CentroCostoUsuarioTest` (nuevo): `puedeSolicitar` (rol con el permiso, sin él, ajuste `true`, ajuste `false` con
  rol que lo da); `resolver` (sin permiso → `null` aunque pida uno; con permiso y `null` → General; con permiso y otro →
  ese); `completar` (asigna, no pisa un centro, no toca proveedores ni a quien no puede).
- `UsuarioServiceTest` (existe): crear Comprador sin centro → General; con centro → ese; Cajero con centro → `null`;
  Solicitante sin centro ya no lanza `CENTRO_COSTO_REQUERIDO`; actualizar quitando el último rol con el permiso →
  `null` y la auditoría lo dice. Ajustar las pruebas que esperaban `CENTRO_COSTO_REQUERIDO`.
- `EmpresaAltaServiceTest` (existe): `sembrarAdministrador` llama a `asegurar` y el admin se guarda con ese id
  (`ArgumentCaptor`); constructor con el colaborador nuevo.
- `GrupoVinculoServiceTest` (existe): vincular nuevo y reactivar llaman a `completar`.
- Revisar que compilen `SolicitudServiceTest` y `PedidoSolicitudServiceTest` (usan `SIN_CENTRO_COSTO`; no cambian).

### Integración con MySQL real (perfil `test`, `supply_core_test`)
- `CentroCostoGeneralIntegracionTest` (nuevo, en `common/tenant/` junto a las otras de integración):
  1. Tras Flyway, la empresa demo tiene exactamente un centro `sistema = 1` con código `GEN`, activo.
  2. Alta de una empresa por `EmpresaPlataformaService.crear` (o por los dos pasos de `EmpresaAltaService`,
     `crearEmpresa` y `EmpresaContexto.como(id, sembrarAdministrador)`, si la sesión de plataforma complica la prueba) → tiene `GEN` del sistema y su admin `centro_costo_id`
     apunta a él (consulta con `empresa_id` a mano).
  3. Como admin de esa empresa: crear un Comprador sin centro → General; un Cajero → `NULL`.
  4. Sumarle a mano `SOLICITUD_GESTIONAR` al Cajero → queda en General.
  5. Rol propio sin el permiso con un usuario; editar el rol sumándolo → el usuario queda en General.
  6. Desactivar General por el servicio → 409 y en la base sigue `activo = 1`.
  7. El admin de la empresa nueva crea y envía una solicitud sin `SIN_CENTRO_COSTO`; `solicitud_compra.centro_costo_id`
     = General.
- La asignación de **usuarios existentes** por la V80 no se puede probar con Flyway en la base de pruebas (corre antes
  de que existan usuarios): se verifica en Docker sobre una base con datos viejos (ver T9).

### Fuga entre empresas (`AislamientoEmpresasTest`)
- `cadaEmpresaVeSoloSuGeneral`: asegurar el General de B (`EmpresaContexto.como(empresaB, general::asegurar)`); como A,
  `GET /api/centros-costo` trae un solo `sistema = true` y es el de A; `GET`, `PUT` y `PATCH desactivar` del General
  de B dan **404** (no 409).
- `elUsuarioNuevoRecibeElGeneralDeSuEmpresa`: como A, crear un Comprador sin centro → su centro es el General de A,
  nunca el de B.
- `elAjusteDeSolicitarLeeSoloSuEmpresa`: una fila de `usuario_permiso` de B para el mismo permiso no cambia lo que
  `CentroCostoUsuario.ajusteSolicitar` responde en A (la consulta lleva `empresa_id`).
- Revisar las pruebas existentes que cuentan centros de costo de la empresa A (la V80 le suma `GEN`) y las que fijan
  `usuario.centro_costo_id` y lo restauran (siguen sirviendo: restauran el valor que leyeron).

### Frontend (Vitest)
- `usuarios.spec.ts`: el campo no aparece con solo Cajero; aparece con Comprador y trae General elegido; no existe la
  opción "Sin centro de costo"; con ajuste `SUMADO` aparece aunque el rol no lo dé y con `QUITADO` no; guardar un
  Cajero manda `centroCostoId` vacío; el chip sigue saliendo para quien puede solicitar sin centro.
- `catalogo.spec.ts`: la fila con `sistema = true` muestra "Del sistema", no tiene botón Desactivar y al editarla el
  código está deshabilitado; una fila normal sigue igual.

## Puerta de verificación (la corre el hilo principal antes del commit)
```
cd backend && ./mvnw clean && ./mvnw -q verify
cd backend && sh mvnw -B -ntp -q org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc -Ddoclint=all -Dshow=private
   (sin ninguna línea "warning:" ni "error:")
cd frontend && npm run api:tipos && npm test && npx ng build
```
Docker (T9) con evidencia: `docker compose up -d --build` sobre una base que ya tenía datos (sin `down -v`) y
consultas en MySQL:
```sql
SELECT empresa_id, COUNT(*) FROM centro_costo WHERE sistema = 1 GROUP BY empresa_id;          -- 1 por empresa
SELECT u.id, u.correo, u.centro_costo_id FROM usuario u WHERE u.proveedor_id IS NULL;          -- antes y después
SELECT version, success FROM flyway_schema_history WHERE version = '80';
```
más una empresa nueva por la consola, su primera solicitud y el 409 al desactivar General en los registros del backend.

## Riesgos
- **Duplicadas:** la detección de solicitudes duplicadas es por centro y producto; con muchos usuarios en General
  saldrán más alertas `SOLICITUD_DUPLICADA` entre personas distintas. Es el comportamiento esperado dentro de un mismo
  centro (con justificación pasa, D21); avisar a la persona.
- **Presupuesto:** un presupuesto puesto a General lo comparten todos los que estén en él.
- **Orden de mezcla:** la V80 exige la V79 en `develop` antes (D50). Si la 055 se construye antes, renumera a V81.
- **Pruebas que cuentan centros** en la empresa demo pueden romper por el `GEN` nuevo.
- **D66 (a)** borra el centro de quien deja de poder solicitar al editarlo: queda en la auditoría.
