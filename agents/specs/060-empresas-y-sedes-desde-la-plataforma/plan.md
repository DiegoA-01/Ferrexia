# Plan 060

Revisado por el arquitecto el 2026-12-10 contra `develop` 41ca780. Rama de construcción `feature/plataforma-empresas`,
sacada de `develop` actualizado. **Migración V75** (reservada). Decisiones tomadas el 2026-12-10: **D54 = (c)** (sede =
empresa del grupo, modelo de la 035) y **D55 = (a)** (correo escrito dos veces y validado en el servidor).

Orden de las tres specs: **060 → 061 → 062**. La 061 usa las columnas de fechas que agrega la V75 y la 062 usa el
nombre comercial y la edición de la consola.

**Requisito previo de las pruebas manuales:** la revisión en Docker de la 035 (ingreso del grupo, cambiar de empresa,
tablero y traslado). Las pruebas automáticas no dependen de ella.

## Lo que hay hoy (develop 41ca780)
- `PlataformaEmpresaController` (`/api/plataforma/empresas`): GET lista, GET `/{id}`, POST alta, PUT `/{id}/plan`,
  PUT `/{id}/modulos/{modulo}`, PATCH `/{id}/estado`. Sin `@RequierePermiso`: el `AuthFilter` exige el token de
  plataforma en `/api/plataforma/**` y lo rechaza en la API de una empresa.
- `EmpresaPlataformaService.crear` (no transaccional): valida plan, módulos, estado inicial (PRUEBA o ACTIVA), NIT
  único (`existsByNitIgnoreCase`, ≈143) y correo global (`CorreoGlobal`); `altaService.crearEmpresa` (empresa +
  suscripción, sin empresa en el contexto) y luego `EmpresaContexto.como(id, () -> altaService.sembrarAdministrador(...))`
  (admin, pesos, categorías de caja). Si el paso 2 falla, `deshacer`. Auditoría `EMPRESA_CREAR`.
- `EmpresaCrearRequest`: `razonSocial`, `nit`, `codigoPublico`, `planCodigo`, `estadoInicial`, `adminNombre`,
  `adminCorreo`, `adminPassword` (`ReglasPassword`: 8 a 72, letra y número), `modulos`. Tiene un constructor de 8
  argumentos que usan las pruebas.
- `EmpresaDetalleResponse(empresa, modulos, administrador)`; `EmpresaPlataformaResponse` (id, razonSocial, nit, plan,
  planNombre, estado, motivoEstado, creadoEn). El administrador sale de `UsuarioRepository.administradorDe(empresaId)`
  (SQL nativo con `u.empresa_id = :empresaId` y rol `ADMIN_SISTEMA`). **Hoy incluye al usuario interno del super
  administrador** (la 035 lo crea con `ADMIN_SISTEMA`).
- `empresa.nit` es `UNIQUE` en toda la base (V1, índice implícito llamado `nit`; la V17 no lo tocó).
  `EmpresaService.actualizar` (admin de la empresa) también lo valida; la 062 se lo quita (D58).
- `Suscripcion` (V23): `empresa_id`, `plan`, `estado`, `motivo_estado`, `desde`, `actualizada_en`; sin `@TenantId`.
- Grupos (035, V57): `PlataformaGrupoController` (`/api/plataforma/grupos`, `PUT /empresas/{id}/grupo`,
  `POST /grupos/{id}/super-admin`...) sobre `GrupoPlataformaService`: `crear(nombre)` (409 `GRUPO_DUPLICADO`),
  `asignarEmpresa(empresaId, grupoId)` (vincula a cada super administrador activo con un usuario Dueño
  `ADMIN_SISTEMA` dentro de la empresa; idempotente: "repara los vínculos que falten"), `crearSuperAdmin(grupoId,
  SuperAdminCrearRequest)` (correo único entre super administradores, `exigirCorreoLibre` en cada empresa del grupo,
  clave fuerte por anotaciones del DTO; se vincula en todas las empresas del grupo). Ninguno es transaccional por sí
  mismo; usan `PlataformaActual.usuario()` para la auditoría. `EmpresaRepository.findByGrupoIdOrderByIdAsc`,
  `UsuarioGrupoRepository.findByGrupoIdOrderByIdAsc` y `GrupoEmpresaRepository.existsByNombreIgnoreCase` ya existen.
- `CorreoGlobal.enUso` busca en `usuario.correo_login`: el usuario interno del grupo no cuenta (037), así que el correo
  del super administrador **no** choca con el alta. El choque aparece después, en `exigirCorreoLibre` al vincular:
  por eso se comprueba antes (B7).
- Sedes: `Sede` con `@TenantId`; `SedeController` (`/api/sedes`, `@UsuarioInterno`): GET lista y detalle, POST, PUT,
  PATCH activar/desactivar con `SEDE_GESTIONAR`. `SedeService.crear` y `cambiarEstado` solo los usa ese controlador.
- Restablecer clave: `UsuarioService.restablecerPassword` (usa `SesionActual.usuario()` en el log: no sirve desde la
  consola), `exigirNoEsDeGrupo` (409 `USUARIO_DE_GRUPO`) y `ReglasCredencial.validar` (fuerte para quien administra).
  MFA: `MfaUsuarioService.vaciar(u)`. `SesionUsuarioService.revocarSesiones(u)` sube la versión de sesión.
- Front: `features/plataforma/empresas.{ts,html}` (alta y detalle), `features/plataforma/grupos` (035),
  `features/configuracion/catalogos.ts` (catálogo "sedes" con roles `['ADMIN_SISTEMA']`) y `catalogo.ts`.
- Usos de `POST /api/sedes` fuera de la app: `AislamientoEmpresasTest.laSedeConEnlaceDeMapaEsDeSuEmpresa` (≈1262),
  `EmpresaModuloControllerTest` (≈119) y `scripts/sembrar_demo.py` (≈139).

## Reglas que aplican
1. **Empresa del contexto:** lo que la consola escribe dentro de una empresa (admin, sede principal, restablecer clave)
   va en `EmpresaContexto.como(empresaId, ...)`; el usuario se busca con el repositorio filtrado por `@TenantId`.
2. **La consola no lee negocio:** dentro de una empresa solo lee nombre y correo de sus administradores. Las sedes
   físicas **no** se leen desde la consola (se quita la excepción que proponía la versión anterior del plan). Lo del
   grupo (empresas, nombre, super administradores) son tablas de la plataforma.
3. **Claves:** nunca se devuelven, loguean ni auditan. Solo "restablecida" con el correo y si se reinició el MFA.
4. **Auditoría:** toda acción nueva de la consola en `auditoria_plataforma`; las que tocan la empresa también en su
   `auditoria` (usuario `null`, detalle "por la plataforma").
5. **Fechas:** las calcula Java (`LocalDate`); la pantalla solo las muestra.
6. **NIT:** único, salvo entre empresas del **mismo grupo** (regla en Java, B2; la base deja de exigirlo, V75).
7. **Javadoc** en todo método nuevo o tocado; doclint en verde. Sin dependencias nuevas. No se edita ninguna `V*`.
8. Toda ruta nueva de empresa con `@RequierePermiso` (aquí no hay rutas nuevas de empresa; se quitan dos).

## Base de datos (V75)
Archivo: `backend/src/main/resources/db/migration/V75__empresa_datos_y_sede_principal.sql`.
```sql
-- Spec 060: datos de contacto de la empresa, subdominio, NIT compartido entre sedes del grupo, sede principal y
-- fechas de la suscripción.
ALTER TABLE empresa
    ADD COLUMN nombre_comercial  VARCHAR(150) NULL AFTER razon_social,
    ADD COLUMN correo_empresa    VARCHAR(150) NULL,
    ADD COLUMN telefono_admin    VARCHAR(20)  NULL,
    ADD COLUMN correo_emergencia VARCHAR(150) NULL,
    ADD COLUMN subdominio        VARCHAR(63)  NULL,
    ADD UNIQUE KEY uq_empresa_subdominio (subdominio);

UPDATE empresa SET nombre_comercial = razon_social;
ALTER TABLE empresa MODIFY nombre_comercial VARCHAR(150) NOT NULL;

-- D54 = c: cada sede es una empresa del grupo y las sedes de un mismo negocio comparten NIT. La base deja de exigir
-- NIT único; Java lo exige salvo entre empresas del mismo grupo (spec 060).
ALTER TABLE empresa DROP INDEX nit, ADD INDEX idx_empresa_nit (nit);

-- Toda empresa tiene al menos una sede física (antes el alta no creaba ninguna y el admin la creaba a mano).
INSERT INTO sede (empresa_id, nombre, direccion, activo)
SELECT e.id, 'Sede principal', e.direccion_principal, 1 FROM empresa e
WHERE NOT EXISTS (SELECT 1 FROM sede s WHERE s.empresa_id = e.id);

-- Fechas de la suscripción (la 061 las usa para el vencimiento). NULL en las que ya existían: no entran al ciclo de
-- vencimiento hasta que la consola les registre un pago o les fije un vencimiento (061).
ALTER TABLE suscripcion
    ADD COLUMN inicio_periodo DATE     NULL,
    ADD COLUMN dias_prueba    SMALLINT NULL,
    ADD COLUMN vence_en       DATE     NULL,
    ADD CONSTRAINT chk_suscripcion_dias_prueba CHECK (dias_prueba IS NULL OR dias_prueba BETWEEN 1 AND 90),
    ADD INDEX idx_suscripcion_vence (vence_en);

-- D54: el administrador ya no crea ni activa sedes; el permiso queda para editar la suya.
UPDATE permiso SET nombre = 'Editar sede (nombre, dirección y mapa)' WHERE codigo = 'SEDE_GESTIONAR';
```
- **Antes de escribirla**, confirmar el nombre del índice con `SHOW INDEX FROM empresa` en `supply_core_test` (debe
  ser `nit`, como el de `proveedor` que la V17 quitó con `DROP INDEX nit`). Si se llama distinto, usar ese nombre.
- Revisar con Grep que la tabla `sede` no tenga más columnas `NOT NULL` sin valor por defecto que el `INSERT` deje
  vacías (si las hay, sumarlas al `INSERT`).
- **Sin** `sedes_contratadas`: con D54 = (c) no hay cupo.
- `vence_en` = **primer día sin servicio pagado** (la 061 lo define así). En el alta: PRUEBA → `inicio + dias_prueba`;
  ACTIVA → `NULL` (sin vencimiento hasta el primer pago, 061).
- El subdominio se guarda en minúsculas; el `UNIQUE` de MySQL (collation `_ci`) ya no distingue mayúsculas, igual se
  normaliza en Java.
- Correr `./mvnw clean` después de crear la migración (trampa de `target/classes`).

## Backend

### B1. Entidades y DTO
- `Empresa`: campos `nombreComercial`, `correoEmpresa`, `telefonoAdmin`, `correoEmergencia`, `subdominio`, con
  Javadoc. Si la entidad declara `@Column(unique = true)` en `nit`, quitarlo (solo documenta; `ddl-auto: none`).
- `Suscripcion`: `inicioPeriodo` (`LocalDate`), `diasPrueba` (`Integer`), `venceEn` (`LocalDate`).
- `EmpresaCrearRequest`: agregar, con validación:
  - `nombreComercial` `@NotBlank @Size(max=150)`; `correoEmpresa` `@NotBlank @Email @Size(max=150)`;
    `direccionPrincipal` `@NotBlank @Size(max=250)`; `subdominio` opcional, `@Size(max=63)`
    `@Pattern("^$|^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?$")`; `correoEmergencia` opcional `@Email @Size(max=150)`.
  - `adminTelefono` `@NotBlank @Pattern("^[0-9+()\\- ]{7,20}$")`.
  - `adminCorreoConfirmacion` `@NotBlank`; `adminPasswordConfirmacion` `@NotBlank`.
  - `inicioPeriodo` (`LocalDate`, opcional = hoy); `diasPrueba` (`Integer`, opcional = 15, `@Min(1) @Max(90)`).
  - Mantener el constructor corto que usan las pruebas: completa `nombreComercial = razonSocial`, `correoEmpresa =
    adminCorreo`, `direccionPrincipal = "Sin dirección"`, `adminTelefono = "3000000000"`, las confirmaciones iguales y
    fechas `null`. Actualizar su Javadoc.
- `EmpresaPlataformaResponse`: sumar `nombreComercial`, `correoEmpresa`, `telefonoAdmin`, `correoEmergencia`,
  `subdominio`, `direccionPrincipal`, `grupoId`, `inicioPeriodo`, `diasPrueba`, `venceEn`. `of(e, s)` los copia.
- `EmpresaDetalleResponse`: `administrador` pasa a `administradores` (`List<Administrador>`), conservando
  `administrador` (el primero) para no romper el front de golpe; sumar `grupo` (`GrupoDeEmpresa` o `null`: `id`,
  `nombre`, `superAdmins` (`List<String>` con los correos de los activos), `sedes` (`List<SedeDelGrupo(id,
  nombreComercial, nit, estado)>`, todas las empresas del grupo, incluida esta)). **Sin sedes físicas.**
- `EmpresaCambiosRequests`: nuevos records
  - `EditarEmpresa(nombreComercial, razonSocial, nit, correoEmpresa, telefonoAdmin, correoEmergencia, subdominio,
    direccionPrincipal)` con las mismas validaciones del alta.
  - `AjustarPrueba(@NotNull LocalDate inicioPeriodo, @NotNull @Min(1) @Max(90) Integer diasPrueba)`.
  - `RestablecerAdmin(@NotBlank @Email correo, @NotBlank passwordNueva, @NotBlank passwordConfirmacion,
    boolean reiniciarMfa)`.
  - `AgregarSede(@NotNull @Valid EmpresaCrearRequest sede, @Size(max=150) String grupoNombre, @Valid SuperAdminNuevo
    superAdmin)`.
  - `SuperAdminNuevo(nombre, correo, correoConfirmacion, password, passwordConfirmacion)`: mismas anotaciones que
    `SuperAdminCrearRequest` (035: clave fuerte de 12 a 72 con `ReglasPassword.PATRON`) más las dos confirmaciones
    `@NotBlank`; método `aCrear()` que devuelve el `SuperAdminCrearRequest`.
  - `SedeAgregadaResponse(EmpresaDetalleResponse sede, Long grupoId, boolean grupoCreado, Long superAdminId)`.

### B2. Validaciones compartidas: `plataforma/service/DatosEmpresa` (nuevo, final, estático)
- `normalizarSubdominio(String)`: `null`/vacío → `null`; si no, `trim().toLowerCase(Locale.ROOT)`.
- `RESERVADOS = Set.of("www", "api", "app", "admin", "plataforma", "grupo", "portal", "ferrexia", "mail", "smtp",
  "static", "cdn", "soporte", "ayuda")`; `exigirSubdominioPermitido(String)` → 400 `SUBDOMINIO_RESERVADO`.
- `exigirConfirmacion(String valor, String confirmacion, String campo)` → `ParametroInvalidoException(campo + ": no
  coincide")` con código `CONFIRMACION_NO_COINCIDE` (correos con `equalsIgnoreCase` tras `trim`; claves con `equals`).
- `finPrueba(LocalDate inicio, int dias)` = `inicio.plusDays(dias)` (primer día sin prueba).
- `exigirInicioRazonable(LocalDate inicio, LocalDate hoy)`: entre `hoy − 90` y `hoy + 90` días; si no, 400
  `INICIO_FUERA_DE_RANGO`.
- `nitPermitido(List<Empresa> conEseNit, Long grupoPermitido, Long idPermitido)`: `true` si **toda** empresa de la
  lista cumple `e.getId().equals(idPermitido)` **o** (`grupoPermitido != null` y `grupoPermitido.equals(e.getGrupoId())`).
  Usos: alta normal `(lista, null, null)` = "nadie lo usa"; editar `(lista, empresa.getGrupoId(), id)`; agregar sede
  `(lista, grupoDeLaOrigen, origenId)` (la origen cuenta aunque todavía no tenga grupo). Pura, con prueba propia.
- `EmpresaRepository.findByNitIgnoreCase(String)` → `List<Empresa>` (nuevo; la plataforma trabaja sin empresa en el
  contexto y `Empresa` no tiene `@TenantId`). Envolver las lecturas en `EmpresaContexto.sinEmpresa` si
  `codigoOcupado` lo hace hoy (mismo patrón).

### B3. Alta (`EmpresaPlataformaService.crear` y `EmpresaAltaService`)
- Separar `crear(EmpresaCrearRequest)` (público, como hoy) de `crear(EmpresaCrearRequest, NitCompartido nit)`
  (de paquete o público con Javadoc), donde `NitCompartido(Long grupoId, Long origenId)` dice con qué empresas puede
  repetirse el NIT. El público llama con `null` (NIT único como hoy, 409 `NIT_DUPLICADO`).
- Antes de crear: `exigirConfirmacion` de correo y clave; subdominio normalizado, permitido y libre
  (`empresaRepository.existsBySubdominio`, nuevo; ocupado → 409 `SUBDOMINIO_DUPLICADO`); inicio razonable; NIT con
  `nitPermitido(findByNitIgnoreCase(nit), nit.grupoId(), nit.origenId())` (con `nit == null`: `(lista, null, null)`);
  si no, 409 `NIT_DUPLICADO`.
- `crearEmpresa` guarda los campos nuevos y en la suscripción: `inicioPeriodo` (o hoy), y si PRUEBA `diasPrueba`
  (o 15) y `venceEn = finPrueba(...)`; si ACTIVA `diasPrueba = null`, `venceEn = null`.
- `sembrarAdministrador` recibe también la dirección y crea la **sede principal** (`Sede` "Sede principal", dirección
  de la empresa, activa, con `SedeRepository.save` directo) en la misma transacción. Si falla, el `deshacer` actual
  sigue bastando; **revisar que `deshacer` borre también la sede** (si borra por empresa, nada que hacer; si borra
  tabla por tabla, sumar `sede`). Cambiar la firma y su Javadoc.
- `DataIntegrityViolationException` por el único de subdominio (dos altas a la vez) → 409 `SUBDOMINIO_DUPLICADO`.
- Auditoría `EMPRESA_CREAR`: sumar `subdominio`, `inicio`, `diasPrueba` (nunca la clave).
- Reloj: agregar un `Clock` como en `ClasificacionService` (constructor público con `Clock.systemDefaultZone()` y otro
  de paquete para pruebas).

### B4. Editar (`PUT /api/plataforma/empresas/{id}`)
- `EmpresaPlataformaService.editar(id, EditarEmpresa)` `@Transactional`: NIT con
  `nitPermitido(findByNitIgnoreCase(nit), empresa.getGrupoId(), id)` (409 `NIT_DUPLICADO`: "Otra empresa fuera del
  grupo ya usa el NIT ..."); si el NIT cambia, decir en la ayuda de la pantalla que las demás sedes del grupo no se
  cambian solas; subdominio con `existsBySubdominioAndIdNot` (nuevo; 409) y reservados.
- Auditoría `EMPRESA_EDITAR` con solo los campos que cambiaron: `"nit: 900 -> 901; subdominio: null -> xyz"`.
- No se revocan sesiones ni cambia el acceso.

### B5. Ajustar la prueba (`PUT /api/plataforma/empresas/{id}/prueba`)
- `ajustarPrueba(id, AjustarPrueba)` `@Transactional`: si `estado != PRUEBA` → 409 `NO_ESTA_EN_PRUEBA`; inicio
  razonable; guarda `inicioPeriodo`, `diasPrueba`, `venceEn = finPrueba(...)`. Auditoría `EMPRESA_PRUEBA` con antes y
  después. (La 061 suma: tampoco si ya tiene pagos recibidos.)

### B6. Restablecer la clave del administrador (`POST /api/plataforma/empresas/{id}/administrador/clave`)
- `EmpresaPlataformaService.restablecerAdmin(id, RestablecerAdmin)`: empresa existe (404); `exigirConfirmacion`;
  luego `EmpresaContexto.como(id, () -> usuarioService.restablecerPorPlataforma(correo, clave, reiniciarMfa))`.
- `UsuarioService.restablecerPorPlataforma(String correo, String clave, boolean reiniciarMfa)` `@Transactional`
  (nuevo):
  - Busca por correo (`findByCorreoIgnoreCase`; con el contexto fijado, `@TenantId` filtra la empresa). No existe o no
    tiene `ADMIN_SISTEMA` → 404 `NoEncontradoException("Administrador")` (no revela si el correo existe en otra empresa).
  - `exigirNoEsDeGrupo` → 409 `USUARIO_DE_GRUPO` (el usuario interno del super administrador lo maneja la consola de
    grupos).
  - `ReglasCredencial.validar(roles, id, empresaId, clave)` (fuerte por D10), hash, `intentosFallidos = 0`,
    `bloqueadoHasta = null`, `sesiones.revocarSesiones(u)`; si `reiniciarMfa`, `mfa.vaciar(u)` (inyectar
    `MfaUsuarioService`; si hay dependencia circular, hacer el paso en `EmpresaPlataformaService` con un método de
    `MfaUsuarioService` que reciba el id, también dentro del `como`).
  - Auditoría de empresa `USUARIO_RESTABLECER_PASSWORD` con `"correo=...; tipo=CLAVE; por la plataforma"` y, si aplica,
    `MFA_DESACTIVAR` `"por la plataforma"`. Log sin `SesionActual`.
- Auditoría global `EMPRESA_ADMIN_CLAVE` `"admin=correo; mfaReiniciado=true|false"`. Respuesta 204.
- `UsuarioRepository.administradorDe`: excluir a los usuarios internos del grupo con
  `AND NOT EXISTS (SELECT 1 FROM usuario_grupo_empresa uge WHERE uge.usuario_id = u.id)` (sigue en SQL nativo con
  `empresa_id` a mano). Actualizar su Javadoc. Así el detalle y el selector de "Restablecer" no muestran al usuario
  Dueño del grupo.

### B7. Agregar sede a un cliente (`POST /api/plataforma/empresas/{id}/sedes`)
Servicio nuevo `plataforma/service/SedeClientePlataformaService` (depende de `EmpresaPlataformaService`,
`GrupoPlataformaService`, `EmpresaRepository`, `GrupoEmpresaRepository`, `UsuarioGrupoRepository`,
`GrupoVinculoService`, `PlataformaAuditoriaService`). **No** transaccional (como el alta y la 035): cada paso abre la
suya. Método `agregar(Long origenId, AgregarSede req)` → `SedeAgregadaResponse` (201):

1. **Cargar:** empresa de origen (404). `grupo = origen.getGrupoId()`. Si tiene grupo y está inactivo → 409
   `GRUPO_INACTIVO`. `superActivos = usuarioGrupoRepository.findByGrupoIdOrderByIdAsc(grupo)` filtrados por activos
   (lista vacía si no hay grupo).
2. **Validar todo antes de crear nada:**
   - Sin grupo: `req.superAdmin()` obligatorio (400 `FALTA_SUPER_ADMIN`: "Para la segunda sede hay que crear al super
     administrador del grupo"). `nombreGrupo = req.grupoNombre()` o, si viene vacío, `origen.getNombreComercial()`
     (limpio como `GrupoPlataformaService.crear`); `grupoRepository.existsByNombreIgnoreCase` → 409 `GRUPO_DUPLICADO`.
   - Con grupo y sin super administrador activo: `req.superAdmin()` obligatorio (400 `FALTA_SUPER_ADMIN`).
   - Con grupo y con super administrador activo: si `req.superAdmin() != null` → 409 `GRUPO_CON_SUPER_ADMIN` (otros
     super administradores se crean en la pantalla de grupos).
   - Si viene `superAdmin`: `exigirConfirmacion` de su correo y su clave; correo normalizado
     (`trim().toLowerCase(Locale.ROOT)`); `usuarioGrupoRepository.existsByCorreoIgnoreCase` → 409 `CORREO_DUPLICADO`;
     libre en cada empresa del grupo y en la de origen (`EmpresaContexto.como(e, () ->
     vinculoService.exigirCorreoLibre(null, e, correo))` → 409 `CORREO_EN_USO_EMPRESA`).
   - El correo del administrador de la sede (`req.sede().adminCorreo()`) no puede ser el de ningún super administrador
     activo del grupo ni el del nuevo → 409 `CORREO_EN_USO_EMPRESA` ("ese correo es del super administrador del
     grupo; el administrador de la sede necesita otro").
   - NIT, confirmaciones, subdominio, módulos, plan y correo global: los valida el propio alta en el paso 3, **antes**
     de escribir (ya es así en `crear`). NIT con `NitCompartido(grupo, origenId)`: permitido si toda empresa con ese
     NIT es la de origen o está en su grupo.
3. **Alta de la sede:** `empresaPlataformaService.crear(req.sede(), new NitCompartido(grupo, origenId))` (crea empresa,
   suscripción, administrador y sede principal; deshace si su paso 2 falla). Desde aquí la sede ya existe.
4. **Grupo:** sin grupo → `grupoPlataformaService.crear(nombreGrupo)` y `asignarEmpresa(origenId, grupoNuevo)`.
5. `grupoPlataformaService.asignarEmpresa(sedeId, grupo)` (vincula a los super administradores activos que ya hay).
6. Si vino `superAdmin`: `grupoPlataformaService.crearSuperAdmin(grupo, req.superAdmin().aCrear())` (se vincula en
   todas las empresas del grupo, incluidas origen y sede).
7. Auditoría global `EMPRESA_SEDE_AGREGAR` (nueva) con `empresa = sedeId`: `"origen=1; sede=7; grupo=3;
   grupoCreado=true; superAdmin=correo|ninguno"`.
- **Falla en 4 a 6:** `try/catch` alrededor de 4-6: `log.error` con los ids, auditoría `EMPRESA_SEDE_AGREGAR` con
  `exito = false` y `"sede=7 creada; falló: <paso>; reparar en Grupos"`, y relanzar la excepción. No se borra la sede
  (puede tener ya vínculos o un grupo nuevo; deshacer a medias es peor). El front muestra el mensaje y un enlace a la
  pantalla de grupos.
- Ruta en `PlataformaEmpresaController`: `@PostMapping("/{id}/sedes")`, `@ResponseStatus(CREATED)`,
  `@PathVariable @Positive Long id`, `@Valid @RequestBody AgregarSede`. Javadoc con los códigos de error.
- **No** hay rutas de la consola sobre sedes físicas (ni GET, ni crear, ni activar, ni cupo).

### B8. Sede física en la empresa (D54 = c)
- `SedeController`: **quitar** `POST /api/sedes` y los dos `PATCH`. Quedan GET lista, GET detalle y PUT (nombre,
  dirección, mapa) con `SEDE_GESTIONAR`. Javadoc de la clase: "Las sedes se contratan aparte: cada una es una empresa
  del grupo (spec 060, D54). Aquí solo se ve y se edita la sede física".
- `SedeService`: borrar `crear` y `cambiarEstado` (no quedan usos; confirmar con Grep, incluidas las pruebas). Si
  algún DTO o código de error queda sin uso, borrarlo también. Actualizar `SedeYCentroCostoServiceTest`.

### B9. Acciones nuevas de la auditoría global
`AccionPlataforma`: `EMPRESA_EDITAR`, `EMPRESA_PRUEBA`, `EMPRESA_ADMIN_CLAVE`, `EMPRESA_SEDE_AGREGAR`, con Javadoc.
La columna es `VARCHAR(60)`: no pide migración. Front: sus textos en `auditoria-global.ts`.

### B10. Demo y pruebas que crean sedes
- `scripts/sembrar_demo.py`: en vez de `POST /api/sedes`, leer `GET /api/sedes` y usar la "Sede principal" que creó el
  alta; mandar en el alta los campos nuevos (nombre comercial, correo de la empresa, dirección, teléfono,
  confirmaciones, `diasPrueba` o `ACTIVA`). Si la demo usaba una segunda sede física, pasa a una sola (las bodegas
  pueden ir sin sede o en la principal). **No** crear sedes-empresa en la demo en esta spec.

## Frontend

### F1. Alta (`features/plataforma/empresas.{ts,html}`)
- Formulario en tres grupos con título: **Empresa** (nombre comercial o marca, razón social, NIT, correo de la empresa,
  dirección, subdominio con el sufijo `.ferrexia.com` a la derecha del campo, correo de emergencia), **Administrador**
  (nombre, teléfono, correo, confirmar correo, contraseña, confirmar contraseña, con el botón de ver clave en las dos),
  **Suscripción** (estado inicial; fecha de inicio por defecto hoy; si es prueba, días con botones 7, 15, 30 y campo
  "otro" de 1 a 90).
- Validador de grupo `coinciden('adminCorreo', 'adminCorreoConfirmacion')` y otro para la clave; el error se muestra
  bajo el campo de confirmación ("no coincide"). `ETIQUETAS` y `PROBLEMAS` con los campos nuevos (spec 036).
- El "prueba hasta" **no** se calcula en la pantalla: lo muestra el detalle con lo que devuelve el servidor.
- Sacar el formulario a un componente reutilizable (`empresa-formulario`) con una entrada `modo: 'alta' | 'sede'` y
  valores iniciales, para usarlo también en F3.

### F2. Detalle
- Pares: nombre comercial, razón social, NIT, correo de la empresa, teléfono del administrador, correo de emergencia,
  dirección, subdominio (como `https://xyz.ferrexia.com`, solo texto), **Creada el** (`creadoEn`), inicio del
  periodo, días de prueba, prueba hasta (`venceEn` cuando está en PRUEBA), administradores (todos los que lleguen).
- Botón **Editar datos** → formulario en la misma tarjeta con los campos de `EditarEmpresa`; guardar llama
  `PUT /api/plataforma/empresas/{id}`.
- Si está en PRUEBA: **Ajustar prueba** (inicio y días) → `PUT .../prueba`.
- **Restablecer contraseña del administrador** → ventana (`sc-ventana-vidrio`) con selector del administrador (si hay
  varios), clave y confirmación, casilla "Reiniciar también su segundo factor" y aviso "Dile la clave por un medio
  seguro; no la verás de nuevo".
- Tarjeta **Grupo y sedes**: si `grupo` viene, su nombre, los correos de sus super administradores y la lista de sus
  empresas (nombre comercial, NIT, estado; cada una enlaza a su detalle). Si no, "Esta empresa tiene una sola sede".
  Botón **Agregar sede** en los dos casos.
- Lista: columna "Empresa" muestra el nombre comercial y debajo la razón social en texto chico; el buscador también
  busca por nombre comercial y subdominio.
- `PlataformaService` (`core/servicios/plataforma.service.ts`): métodos `editar`, `ajustarPrueba`,
  `restablecerAdmin`, `agregarSede`.

### F3. Agregar sede
- Ventana o página con `empresa-formulario` en modo `sede`: precarga razón social, NIT, correo de la empresa, plan y
  módulos de la empresa de origen; nombre comercial y dirección vacíos; ayuda "El administrador de la sede necesita un
  correo propio".
- Si la empresa **no tiene grupo**: sección **Grupo** con "Nombre del grupo" (por defecto el nombre comercial de la
  origen) y **Super administrador** (nombre, correo, confirmar correo, clave, confirmar clave; ayuda "Con este correo
  el dueño entra por /grupo/ingreso a todas sus sedes"). Si **tiene grupo sin super administrador activo**, solo la
  sección Super administrador. Si tiene uno activo, solo el texto "Entrará a esta sede con: correo".
- Al terminar, ir al detalle de la sede nueva. Si el servidor responde error después de crear (auditoría fallida), se
  muestra el mensaje con un enlace a Grupos.
- Pantalla de grupos (035): sin cambios, salvo mostrar el nombre comercial de cada empresa si la lista lo trae.

### F4. Sede en la empresa (`features/configuracion/catalogos.ts` y `catalogo.ts`)
- En `ConfigCatalogo` agregar `sinCrear?: boolean`, `sinEstado?: boolean` y `nota?: string`. En "sedes":
  `sinCrear: true`, `sinEstado: true`, `nota: 'Cada sede se contrata aparte. Para abrir otra, comunícate con
  Ferrexia.'` y permiso `SEDE_GESTIONAR` con `conPermiso` (053) para el botón Editar. Etiqueta del menú: "Sede".
- `catalogo.ts/html`: esconder "Nueva …" con `sinCrear`, los botones de activar/desactivar con `sinEstado`, y mostrar
  `nota` como aviso bajo el encabezado.

### F5. Tipos
- `npm run api:tipos` con el backend arriba (o a mano en `esquema.ts` y `modelos.ts` si no se puede, y anotarlo).

## Pruebas

### Backend unitarias
- **`DatosEmpresaTest`** (nuevo): subdominio normalizado (`" XYZ "` → `"xyz"`), reservado (`WWW` → 400), confirmación
  (correo igual con mayúsculas distintas pasa; clave con un carácter distinto da `CONFIRMACION_NO_COINCIDE`),
  `finPrueba(10-dic, 15) = 25-dic`, inicio a 91 días → 400, a 90 → pasa; `nitPermitido`: lista vacía → sí; otra
  empresa sin grupo → no; otra del mismo grupo → sí; una del grupo y otra fuera → no; la de `idPermitido` sin grupo →
  sí; `grupoPermitido = null` con otra empresa → no.
- **`EmpresaPlataformaServiceTest`** (existe; ampliar):
  - alta en PRUEBA sin inicio ni días → `inicioPeriodo = hoy` (reloj fijo), `diasPrueba = 15`, `venceEn = hoy + 15`;
  - alta ACTIVA → `diasPrueba` y `venceEn` en `null`;
  - clave de confirmación distinta → 400 y **no** se llama `altaService.crearEmpresa`;
  - subdominio ocupado → 409 `SUBDOMINIO_DUPLICADO`;
  - alta normal con NIT existente → 409 `NIT_DUPLICADO`; con `NitCompartido(grupo, origen)` y el NIT de la origen → pasa;
  - `editar` con NIT de una empresa fuera del grupo → 409; con el de una del mismo grupo → pasa; auditoría
    `EMPRESA_EDITAR` solo con los campos que cambiaron (capturar el detalle con `ArgumentCaptor`);
  - `ajustarPrueba` en ACTIVA → 409 `NO_ESTA_EN_PRUEBA`; en PRUEBA recalcula `venceEn`;
  - `restablecerAdmin` con confirmación distinta → 400 sin entrar a la empresa; con datos buenos llama
    `restablecerPorPlataforma` y audita `EMPRESA_ADMIN_CLAVE` **sin** la clave en el detalle.
- **`EmpresaAltaServiceTest`** (o donde se pruebe el alta): `sembrarAdministrador` crea la "Sede principal" con la
  dirección; `deshacer` deja la base sin la sede.
- **`UsuarioServiceTest`**: `restablecerPorPlataforma` con correo de un usuario sin `ADMIN_SISTEMA` → 404; usuario
  interno del grupo → 409 `USUARIO_DE_GRUPO`; clave débil → 400; con `reiniciarMfa` llama `vaciar`; revoca sesiones;
  resetea intentos y bloqueo.
- **`SedeClientePlataformaServiceTest`** (nuevo, Mockito, con `InOrder`):
  - sin grupo y sin `superAdmin` → 400 `FALTA_SUPER_ADMIN` y **no** se llama `crear` de empresa;
  - sin grupo: orden `crear(sede)` → `grupo.crear(nombre)` → `asignarEmpresa(origen)` → `asignarEmpresa(sede)` →
    `crearSuperAdmin`; nombre del grupo por defecto = nombre comercial de la origen; auditoría con `grupoCreado=true`;
  - nombre de grupo repetido → 409 `GRUPO_DUPLICADO` sin alta;
  - con grupo y super administrador activo: no crea grupo ni super administrador; si llega `superAdmin` → 409
    `GRUPO_CON_SUPER_ADMIN` sin alta;
  - con grupo sin super administrador activo y sin `superAdmin` → 400;
  - correo del admin de la sede = correo de un super administrador activo (o del nuevo) → 409 `CORREO_EN_USO_EMPRESA`
    sin alta; confirmación del super administrador distinta → 400 sin alta;
  - grupo inactivo → 409 `GRUPO_INACTIVO`;
  - falla en `asignarEmpresa(sede)` → relanza, auditoría con `exito = false` y **no** se borra la sede.
- **`SedeYCentroCostoServiceTest`**: quitar los casos de crear y cambiar estado; `actualizar` sigue igual.
- **`EmpresaModuloControllerTest`** (≈119): `POST /api/sedes` con ADMIN_SISTEMA → **405**; `PATCH
  /api/sedes/{id}/desactivar` → 405 (o 404 si el mapeo no existe en ninguna variante: aceptar lo que dé Spring, nunca
  2xx); `PUT /api/sedes/{id}` sigue con 200 para ADMIN_SISTEMA y 403 sin `SEDE_GESTIONAR`.

### Fuga entre empresas (`AislamientoEmpresasTest`, MySQL real)
- Reescribir `laSedeConEnlaceDeMapaEsDeSuEmpresa`: tomar la "Sede principal" de A (`GET /api/sedes`) en lugar de
  crearla con `POST /api/sedes`, ponerle el enlace con `PUT`; el resto igual (B no la ve, 404 al leer y al editar).
- Nueva `agregarSedeCreaUnaEmpresaAisladaEnElGrupo`: la consola agrega una sede a A (sin grupo) con super
  administrador; el admin de A y el admin de la sede nueva no ven los datos del otro (producto creado en una → 404 en la
  otra; `GET /api/sedes` de cada uno solo trae la suya); el grupo tiene las dos empresas; el super administrador entra
  a las dos con `/api/grupo/entrar`.
- Nueva `laSedePuedeRepetirElNitSoloDentroDelGrupo`: agregar sede a A con el NIT de A → 201; alta normal con el NIT de
  A → 409; agregar sede a B (otro grupo o sin grupo) con el NIT de A → 409 y no se creó la empresa.
- Nueva `unTokenDeEmpresaNoEntraALasRutasNuevasDeLaConsola`: con el token de ADMIN_SISTEMA de A, `PUT
  /api/plataforma/empresas/{A}`, `PUT .../prueba`, `POST .../administrador/clave` y `POST .../sedes` → lo que hoy
  responda el filtro para la consola (401/403), nunca 2xx.
- Nueva `restablecerLaClaveDelAdminSoloTocaSuEmpresa`: la consola restablece al admin de A usando el correo del admin
  de B en la ruta de A → 404 y el hash de B no cambia.
- Nueva o ampliada: `administradorDe` no devuelve al usuario interno del grupo (detalle de una empresa del grupo).
- El alta (≈872) manda los campos nuevos.

### Migración
- Con la base de pruebas recreada por Flyway: toda empresa sembrada tiene `nombre_comercial = razon_social` y al menos
  una sede; dos empresas con el mismo NIT se pueden insertar (el índice ya no es único). Una aserción en la prueba de
  alta o una prueba de integración corta.

### Frontend (Vitest)
- `empresas.spec.ts`: el alta no envía si la confirmación de correo o de clave no coincide (muestra "no coincide");
  envía los campos nuevos; el detalle muestra "Creada el", subdominio, "prueba hasta" y el grupo tal como llegan;
  restablecer exige confirmación.
- `agregar-sede.spec.ts` (o dentro de `empresas.spec.ts`): sin grupo pide nombre de grupo y super administrador; con
  grupo y super administrador activo no los pide; precarga razón social y NIT de la origen; no envía si las
  confirmaciones del super administrador no coinciden.
- `catalogo.spec.ts`: el catálogo de sedes no muestra "Nueva sede" ni activar/desactivar y sí la nota; Editar sigue
  con el permiso.

### Cierre
- `cd backend && ./mvnw verify` (doclint) y `cd frontend && npm test`.
- **Antes:** revisión en Docker de la 035 (requisito previo).
- Docker: desde la consola crear una empresa con prueba de 7 días, editarla, restablecer la clave del admin y entrar
  con ella; "Agregar sede" a esa empresa (sin grupo) con super administrador; entrar por `/grupo/ingreso`, cambiar
  entre las dos sedes, crear un empleado en la sede nueva y comprobar que solo ve su sede; trasladar un producto (mismo
  código en las dos) y ver el tablero del grupo; con el admin de una sede comprobar que no aparece "Nueva sede" y que
  edita la dirección.

## Revisión del arquitecto sobre lo construido (2026-12-10, antes del commit)
Desvíos aceptados (no cambian el comportamiento de la spec):
- `DatosEmpresa.exigirConfirmacion(valor, confirmacion, campo, esCorreo)`: el cuarto parámetro dice si se compara
  como correo (sin mayúsculas ni espacios) o exacto (clave).
- `SuperAdminNuevo.password`: las mismas anotaciones que `SuperAdminCrearRequest` de la 035 (12 a 72, letra y
  número), no la clave fuerte completa de D10. Se alinea con la 035 en la misma spec que suba la clave del alta (fuera
  de alcance); el super administrador tiene MFA obligatorio.
- Se borró la prueba "sede con bodegas activas no se desactiva" (el método ya no existe) y las tres filas de
  `SedeController` (crear, activar, desactivar) de `acceso-antes-022.tsv` (los endpoints ya no existen).
- Front: un fallo de "Agregar sede" después del alta solo muestra el mensaje con enlace a `/plataforma/grupos`;
  `window.prompt` de `cambiarEstado` es anterior a esta spec y se queda.

Correcciones pedidas (T11-bis):
1. **V75, relleno de `nombre_comercial`:** `razon_social` es `VARCHAR(200)` y `nombre_comercial` `VARCHAR(150)`; con
   una razón social de más de 150 caracteres el `UPDATE` falla en modo estricto y la migración no corre. Usar
   `UPDATE empresa SET nombre_comercial = LEFT(razon_social, 150);`. La V75 no ha salido de esta rama: se corrige
   antes del commit (la base de pruebas la recrea Flyway; una base local que ya la corrió: `flyway repair` o
   recrearla). El constructor corto de `EmpresaCrearRequest` copia la razón social al nombre comercial: recortarla a
   150 también.
2. **Editar en la consola (`EmpresaPlataformaService.editar`):** validar el NIT **solo si cambia**
   (`!nit.equalsIgnoreCase(e.getNit())`). Hoy se valida siempre: una empresa que sale de su grupo (o pasa a otro) por
   la pantalla de grupos queda con el NIT de sus antiguas sedes y ya no se le puede editar ni el teléfono (409).
   Prueba: empresa con NIT compartido fuera de su grupo edita otro campo → 200.
3. **Editar desde la empresa (`EmpresaService.actualizar`):** hoy `existsByNitIgnoreCaseAndIdNot` da 409 a toda sede
   que comparte NIT con su cliente, así que ni el administrador ni el super administrador pueden guardar
   Configuración › Empresa en una sede creada con "Agregar sede". La 062 (D58) quita el NIT de esa pantalla, pero si
   la 060 se despliega sola es una regresión. Arreglo mínimo aquí: validar solo si el NIT cambia y con
   `DatosEmpresa.nitPermitido(findByNitIgnoreCase(nit), e.getGrupoId(), e.getId())`. Prueba en
   `AislamientoEmpresasTest` (la sede agregada guarda sus datos de empresa con el mismo NIT → 200).
4. Menores: en `editar`, el `catch (DataIntegrityViolationException)` traduce todo a `SUBDOMINIO_DUPLICADO`; hacer
   como en `crear` (solo si el subdominio está ocupado, si no relanzar). `BodegaRepository.existsBySedeIdAndActivoTrue`
   quedó sin uso: borrarlo. **No** borrar `AccionAuditoria.SEDE_CREAR` ni `SEDE_CAMBIAR_ESTADO`: las filas viejas de
   `auditoria` los usan.
