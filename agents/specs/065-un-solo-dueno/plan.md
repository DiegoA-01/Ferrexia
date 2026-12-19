# Plan 065

Escrito por el arquitecto el 2026-12-18 contra `spec/un-solo-dueno` (sacada de `feature/grupos-mantenimiento`, la 064,
`48c5f18`). Spec **Aprobada** con D68 a D74 en (a). **Migración V81** (reservada, solo datos).

**Plan aprobado por la persona el 2026-12-18**, con los cinco puntos de "Decisiones del plan" (rutas de sesión sin
`@RequierePermiso`, correo único sin candado en la base, reglas de clave del dueño, aviso de vencimiento y la Empresa Demo).


**Rama de construcción:** `feature/un-solo-dueno`, sacada de `develop` **después** de mezclar la 064 (esta spec cambia
sus textos y "Agregar dueño"). Si la 055 u otra rama mezcla una migración antes, la V81 se renumera a la siguiente libre
(D50) y se corrige la reserva del README.

## Lo que hay hoy (leído en el código)

**Grupo y super administrador (035, 060, 064)** — paquete `grupo/`:
- Tablas (V57): `grupo_empresa (id, nombre UNIQUE, activo)`, `empresa.grupo_id`, `usuario_grupo (grupo_id, nombre,
  correo UNIQUE, hash_password, activo, version_sesion, mfa_*, intentos_fallidos, bloqueado_hasta, ultimo_acceso)` y
  `usuario_grupo_empresa (usuario_grupo_id, empresa_id, usuario_id UNIQUE)`. La V58 dejó `usuario.correo_login`
  (UNIQUE, NULL para el usuario interno del grupo); `Usuario.internoGrupo` (transitorio) lo deja en NULL al crear.
- `GrupoAuthService` + `GrupoAuthController` (`/api/grupo/auth/login` y `/mfa`): login con MFA **fijo**, desafío
  `JwtUtil.generarDesafioMfaGrupo` (claim `mfag`) y token de grupo `JwtUtil.generarGrupo` (claim `grp`, 15 min, sin
  refresh). `GrupoSesionService.exigirVigente` lo revisa en el `AuthFilter` (rama `PREFIJO_GRUPO`).
- `GrupoController` (`/api/grupo/empresas`, `/entrar/{id}`, `/tablero`) → `GrupoEmpresaService` (empresas con vínculo y
  suscripción que permite entrar; `entrar` llama `AuthService.iniciarSesionDeGrupo` dentro de
  `EmpresaContexto.como`) y `GrupoTableroService` (ventas, compras e inventario por empresa con `EmpresaContexto.como`).
- `GrupoVinculoService` (`vincular`, `desvincular`, `cortarSesiones`, `exigirCorreoLibre`): crea o reactiva el usuario
  interno (`ADMIN_SISTEMA`, clave aleatoria, `centroCostoUsuario.completar`) dentro de cada empresa. "Vínculo activo" =
  el usuario interno está activo (desvincular lo desactiva y conserva la fila).
- `GrupoPlataformaService` (consola): `listar`, `crear`, `renombrar`, `eliminar`, `asignarEmpresa` (saca, cambia o mete;
  vincula a los super administradores activos que entran y desvincula a los del grupo anterior), `crearSuperAdmin`
  (mínimo 12 caracteres, `CORREO_DUPLICADO` si otro super administrador lo tiene, `CORREO_EN_USO_EMPRESA` si un usuario
  de las empresas del grupo lo tiene), `cambiarEstado`, `reiniciarMfa`. No es transaccional: cada paso abre su
  transacción en su empresa.
- `RolInterceptor` y `RateLimitFilter` tienen ramas y rutas de `/api/grupo/`.

**Ingreso y sesión** — paquete `security/`:
- `AuthController`: `/login` busca la empresa con `CorreoGlobal.empresaDe(correo)` (solo `correo_login`); si no hay,
  `AuthService.loginCorreoDesconocido` (BCrypt de relleno, 401). `/mfa` lee el desafío de empresa
  (`validarDesafioMfaEmpresa`). `/recuperar` y `/restablecer` resuelven la empresa por correo o por el hash del token.
  `/mfa/configurar`, `/mfa/activar`, `/logout`, `/logout-todo` y `/me` no llevan `@RequierePermiso` (basta la sesión).
- `AuthService.login` rechaza con el mismo 401 al usuario interno del grupo (`contarVinculosDeGrupo > 0`).
  `AuthService.iniciarSesionDeGrupo(usuarioId, usuarioGrupoId)` abre la sesión normal de la empresa (JWT 15 min + refresh
  rotativo) y audita `GRUPO_ENTRAR`. `emitirSesion` arma `UsuarioSesionResponse(id, nombre, correo, roles, proveedorId)`.
- `MfaUsuarioService.requiere` usa `app.sesion.mfa-admin-obligatorio`; `configurar` y `activar` actúan sobre el usuario de
  la sesión. `RecuperacionPasswordService.solicitar` ignora al usuario interno; `restablecer` cambia `usuario.hash_password`.
  La tabla `recuperacion_password` lleva `empresa_id` y `usuario_id` (FK a `usuario`).
- `SesionUsuarioService.exigirVigente` (versión de sesión del usuario + memoria de `cache-segundos`) y `revocarSesiones`.
- `RolInterceptor` no revisa la suscripción en `/api/auth/**` (así una empresa morosa o suspendida puede cerrar sesión).
- `spring.jpa.open-in-view: false`: una transacción toma la empresa del contexto **al abrirse**; dentro de una transacción
  abierta, `EmpresaContexto.como(otra, ...)` no cambia de empresa (los servicios que recorren sedes no deben ser
  `@Transactional`; patrón de `GrupoEmpresaService.entrar` y `GrupoPlataformaService`).

**Alta y sede (060)** — `plataforma/`:
- `EmpresaPlataformaService.crear(req, NitCompartido)`: valida confirmaciones (D55), plan, módulos, subdominio, NIT y
  `correoGlobal.enUso(adminCorreo)`; `crearConCodigo` (→ `EmpresaAltaService.crearEmpresa`, que exige
  `req.correoEmpresa().trim()`), `apagar` módulos, `EmpresaContexto.como(e, altaService.sembrarAdministrador(...))`; si
  falla, `deshacer`. Audita `EMPRESA_CREAR`. `editar` también exige `correoEmpresa`.
- `EmpresaAltaService.sembrarAdministrador(nombre, correo, password, direccion)`: General (063), admin `ADMIN_SISTEMA`,
  pesos, calificación, checklist, categorías de caja y "Sede principal", todo en una transacción.
- `SedeClientePlataformaService.agregar(origenId, AgregarSede)`: `AgregarSede(sede: EmpresaCrearRequest, grupoNombre,
  superAdmin)`; crea el grupo y el super administrador si faltan (`FALTA_SUPER_ADMIN`, `GRUPO_CON_SUPER_ADMIN`).
- `EmpresaDetalleResponse.GrupoDeEmpresa(id, nombre, superAdmins: List<String> correos activos, sedes)`;
  `restablecerAdmin` (`POST /api/plataforma/empresas/{id}/administrador/clave`) rechaza al interno con
  `USUARIO_DE_GRUPO`.
- `EmpresaCrearRequest.correoEmpresa` es `@NotBlank`; la columna ya admite NULL (V75).

**Usuarios** — `usuario/`:
- `UsuarioService.exigirNoEsDeGrupo` (409 `USUARIO_DE_GRUPO`) ya está en `actualizar`, `activar`, `desactivar`,
  `reiniciarMfa`, `restablecerPassword`, `restablecerPorPlataforma` y `cambiarPasswordPropia`;
  `UsuarioPermisoService.cambiar` también. No hay ruta para cerrar las sesiones de otro usuario.
- `CorreoGlobal.enUso(correo, excluirId)` solo mira `usuario.correo_login`; lo usan `UsuarioService.actualizar`,
  `CorreoUnicoValidator` (`UsuarioRequest` y `RegistroProveedorRequest`) y el alta.
- `UsuarioResponse.of(u)` sin marca de dueño. `etiquetas.ts` del frontend: `ADMIN_SISTEMA: 'Administrador'`.

**Excepciones de "el Dueño" que hoy miran `roles.contains(ADMIN_SISTEMA)` (D72):**
`TurnoService.aprobar` (≈l.342, D23), `AutorizacionService.consumir` (≈l.165, D24), `AprobacionSolicitudService`
(≈l.106 y l.160, D30), `AdjudicacionService` (≈l.222 y l.297, D35), `OrdenDirectaService` (≈l.113, D36),
`FacturaService` (≈l.202, D36), `PagoService` (≈l.167, D36) y `AccesoEmpresaService.vencimientoParaDueno` (061, la
llama `EmpresaController` ≈l.63). **No son excepciones de D72** y no se tocan: `SolicitudService` l.268 (a quién se
enruta la aprobación), `LimiteDescuentoService`, `PreciosService`, las notificaciones por rol y `ventas.ts` /
`informes.ts` / `caja.ts` l.79 del frontend (permisos, no autoaprobación).

**Frontend:** zona `/grupo` (`features/grupo/ingreso-grupo.ts`, `grupo-inicio.ts`, `layout/grupo-shell/`,
`core/sesion/grupo-sesion.service.ts`, `core/servicios/grupo.service.ts`, `grupoGuard` en `guards.ts`, ramas
`/api/grupo/` en `core/http/auth.interceptor.ts`); `SesionService.desdeGrupo`/`iniciarDesdeGrupo`/`volverAlGrupo` y el
botón "Cambiar de empresa" en `layout/shell/shell.html` (l.30, 58 y 93). Consola: `features/plataforma/
empresa-formulario.{ts,html}` (modos `alta`, `sede`, `editar`; `pideGrupo`, `pideSuperAdmin`), `empresas.{ts,html}`,
`grupos.ts`. Ingreso: `features/ingreso/ingreso.{ts,html}` (paso de contraseña y paso de código).

## Reglas que aplican
1. **Empresa del JWT y SQL a mano con `empresa_id`.** Las consultas nuevas que cruzan sedes (las sedes de un dueño)
   parten de la sesión (`usuario_id` + `empresa_id` del JWT) o de la cuenta de dueño ya autenticada, nunca de un dato del
   request. Cada sesión sigue siendo de **una** empresa (`emp`). Toda consulta nueva lleva su prueba de fuga.
2. **Permisos.** Endpoints nuevos: ver §2.6 (decisión sobre `@RequierePermiso`). Los que se tocan conservan el suyo.
3. **Migración V81 solo de datos**; no se edita ninguna `V*`. `./mvnw clean` después de crearla.
4. **Auditoría:** ingreso en la auditoría global (`GRUPO_LOGIN`, `GRUPO_MFA`, como hoy); cada entrada a una sede en la
   empresa (`GRUPO_ENTRAR`); restablecer la clave del dueño en la de plataforma (acción nueva); nunca la clave.
5. **Claves solo en variables de entorno** (D68 usa `MFA_ADMIN_OBLIGATORIO`, sin variable nueva).
6. Sin dinero ni stock nuevos (el tablero reutiliza los cálculos de Java de hoy). Javadoc en todo método, record y
   campo nuevo (doclint); sin dependencias nuevas; la UI no decide permisos del servidor.

## Decisiones del plan (sin decisión D nueva)
- **P1 · `@RequierePermiso` de las rutas de sesión nuevas.** `GET /api/auth/sedes` y `POST /api/auth/sedes/{id}/entrar`
  van **sin** `@RequierePermiso`, junto a `/me`, `/logout` y `/mfa/configurar`: (1) no son una función del negocio sino
  de la sesión, y ningún permiso del catálogo expresa "es dueño" (un administrador sin vínculo tiene los mismos 126
  permisos); (2) la regla real es el vínculo con una cuenta de dueño activa, que el servicio exige y responde 404;
  (3) bajo `/api/auth/**` el `RolInterceptor` no aplica el "solo lectura" de una sede morosa, y el dueño debe poder
  salir de ella hacia otra sede (es un `POST`). El **tablero** sí lee datos de negocio: va en un controlador aparte,
  `GET /api/dueno/tablero`, con `@RequierePermiso(Permisos.TABLERO_VER)` **y** el 404 de no-dueño en el servicio.
- **P2 · Correo único entre `usuario.correo_login` y `usuario_grupo.correo`.** Lo exige `CorreoGlobal.enUso`, que pasa a
  mirar las dos tablas; así lo heredan sin cambios `CorreoUnicoValidator` (usuarios y registro de proveedores),
  `UsuarioService.actualizar` y el alta. "Agregar dueño" y "activar dueño" lo usan también. **Sin candado:** dos altas
  simultáneas con el mismo correo (consola y administrador, ventana de milisegundos) son improbables y un candado
  correcto entre dos tablas y varias transacciones (alta en pasos) exige `GET_LOCK` atado a la conexión o una tabla
  nueva (la V81 es solo datos). Mitigación: (a) la revisión se hace justo antes de escribir en cada camino; (b) el
  ingreso busca primero el usuario de empresa (037) y, si un correo apareciera en las dos tablas, lo registra con
  `log.warn("Correo repetido entre usuario y dueño: {}")` para corregirlo a mano; (c) la consulta de control del Docker
  (T18) lo detecta. Si la persona prefiere el candado, se agrega después como spec pequeña.
- **P3 · Usuario interno de la V81.** Conserva su id, su `correo` (igual al de la cuenta de dueño, como los internos
  de la 035) y su PIN de supervisor; queda con `correo_login = NULL`, clave inservible (`'!sin-clave-v81'`, que BCrypt
  nunca acepta), sin segundo factor y con la versión de sesión subida y sus refresh tokens revocados.
- **P4 · Regla de clave del dueño.** Alta y "Restablecer clave del dueño" de la consola: la regla del alta
  (`ReglasPassword`, 8 a 72 con letra y número; punto 19). Cambio en el perfil y "Olvidé mi contraseña": la regla
  fuerte de hoy para quien administra (`ReglasCredencial.esFuerte`: 12 a 72 con mayúscula, minúscula, número y
  símbolo). "Agregar dueño" (064) conserva su mínimo
  de 12.
- **P5 · Aviso de vencimiento (061) con D72:** solo cambia el aviso de la barra (`vencimientoParaDueno`); las
  notificaciones por rol `ADMIN_SISTEMA` del job de vencimientos siguen llegando a todo administrador (son información,
  no una excepción de segregación).
- **P6 · Reparar fallos del alta.** Si falla algo **antes** de que la empresa quede en su grupo (empresa, módulos,
  sembrado), se deshace todo (empresa, suscripción y el grupo vacío recién creado). Si falla **después** (cuenta del
  dueño o vínculo), la empresa queda en su grupo, se audita qué faltó y la pantalla Grupos lo repara ("Agregar dueño" o
  "Activar" al dueño que quedó desactivado, como hace hoy `crearSuperAdmin`).

## 1. Base de datos: V81 (solo datos)

Archivo `backend/src/main/resources/db/migration/V81__un_solo_dueno.sql`. Mismo molde que la V58: un procedimiento que
**primero revisa** y se detiene con `SIGNAL` sin haber escrito nada, y después migra. `CREATE/DROP PROCEDURE` hacen
commit implícito en MySQL, pero el `CALL` corre entero en la transacción de Flyway: si algo falla dentro, no queda
nada a medias.

```sql
-- Spec 065 (D70 = a): un solo dueño. Toda empresa sin grupo recibe su grupo propio; su ADMIN_SISTEMA activo más
-- antiguo pasa a ser la cuenta de dueño (usuario_grupo) con su misma clave, y su usuario queda como el interno
-- vinculado (sin correo_login, clave inservible). Los grupos que ya tienen super administrador no cambian. Donde no
-- hay candidato no se inventa dueño (la consola lo agrega en Grupos).
-- Se detiene sin cambiar nada si un correo choca entre un usuario de empresa y una cuenta de dueño.
-- p_empresa: NULL = todas (así la llama Flyway); un id = solo esa empresa (lo usa la prueba de integración).

DROP PROCEDURE IF EXISTS sp_v81_un_solo_dueno;

DELIMITER //
CREATE PROCEDURE sp_v81_un_solo_dueno(IN p_empresa BIGINT)
BEGIN
    DECLARE v_correo  VARCHAR(150) DEFAULT NULL;
    DECLARE v_usuario BIGINT DEFAULT NULL;
    DECLARE v_cuenta  BIGINT DEFAULT NULL;
    DECLARE v_emp     BIGINT DEFAULT NULL;
    DECLARE v_mensaje VARCHAR(128);

    -- 1) El administrador que pasaría a dueño usa un correo que ya es de una cuenta de dueño
    SELECT LOWER(u.correo), u.id, u.empresa_id, g.id INTO v_correo, v_usuario, v_emp, v_cuenta
      FROM empresa e
      JOIN usuario u ON u.empresa_id = e.id
      JOIN usuario_grupo g ON g.correo = LOWER(u.correo)
     WHERE e.grupo_id IS NULL AND (p_empresa IS NULL OR e.id = p_empresa)
       AND u.id = (SELECT MIN(a.id) FROM usuario a
                     JOIN usuario_rol ur ON ur.usuario_id = a.id
                     JOIN rol r ON r.id = ur.rol_id AND r.codigo = 'ADMIN_SISTEMA'
                    WHERE a.empresa_id = e.id AND a.activo = 1 AND a.proveedor_id IS NULL
                      AND NOT EXISTS (SELECT 1 FROM usuario_grupo_empresa v WHERE v.usuario_id = a.id))
     LIMIT 1;
    IF v_correo IS NOT NULL THEN
        SET v_mensaje = LEFT(CONCAT('V81: ', v_correo, ' (usuario ', v_usuario, ', empresa ', v_emp,
                                    ') ya es del dueno ', v_cuenta, '. Cambie un correo y reinicie'), 128);
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_mensaje;
    END IF;

    -- 2) Una cuenta de dueño (super administrador) usa un correo con el que ingresa un usuario de empresa
    SELECT g.correo, g.id, u.id, u.empresa_id INTO v_correo, v_cuenta, v_usuario, v_emp
      FROM usuario_grupo g
      JOIN usuario u ON u.correo_login = LOWER(g.correo)
     WHERE p_empresa IS NULL OR u.empresa_id = p_empresa
     LIMIT 1;
    IF v_correo IS NOT NULL THEN
        SET v_mensaje = LEFT(CONCAT('V81: ', v_correo, ' del dueno ', v_cuenta, ' lo usa el usuario ', v_usuario,
                                    ' (empresa ', v_emp, '). Cambie un correo y reinicie'), 128);
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_mensaje;
    END IF;

    -- 3) Migrar cada empresa sin grupo
    BEGIN
        DECLARE v_fin    INT DEFAULT 0;
        DECLARE v_e      BIGINT;
        DECLARE v_base   VARCHAR(150);
        DECLARE v_nombre VARCHAR(150);
        DECLARE v_n      INT;
        DECLARE v_grupo  BIGINT;
        DECLARE v_admin  BIGINT;
        DECLARE v_dueno  BIGINT;
        DECLARE c_empresas CURSOR FOR
            SELECT id FROM empresa WHERE grupo_id IS NULL AND (p_empresa IS NULL OR id = p_empresa) ORDER BY id;
        DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_fin = 1;

        OPEN c_empresas;
        empresas: LOOP
            FETCH c_empresas INTO v_e;
            IF v_fin = 1 THEN
                LEAVE empresas;
            END IF;
            -- nombre del grupo = nombre comercial sin espacios de más; si ya existe, con número (" 2", " 3"...)
            SET v_base = (SELECT LEFT(TRIM(REGEXP_REPLACE(COALESCE(NULLIF(TRIM(nombre_comercial), ''), razon_social),
                                                         '[[:space:]]+', ' ')), 150)
                            FROM empresa WHERE id = v_e);
            SET v_nombre = v_base;
            SET v_n = 1;
            WHILE EXISTS (SELECT 1 FROM grupo_empresa WHERE nombre = v_nombre) DO
                SET v_n = v_n + 1;
                SET v_nombre = CONCAT(LEFT(v_base, 150 - CHAR_LENGTH(CONCAT(' ', v_n))), ' ', v_n);
            END WHILE;
            INSERT INTO grupo_empresa (nombre, activo) VALUES (v_nombre, 1);
            SET v_grupo = LAST_INSERT_ID();
            UPDATE empresa SET grupo_id = v_grupo WHERE id = v_e;

            -- el ADMIN_SISTEMA activo más antiguo (menor id), sin vínculo, no proveedor
            SET v_admin = (SELECT MIN(a.id) FROM usuario a
                             JOIN usuario_rol ur ON ur.usuario_id = a.id
                             JOIN rol r ON r.id = ur.rol_id AND r.codigo = 'ADMIN_SISTEMA'
                            WHERE a.empresa_id = v_e AND a.activo = 1 AND a.proveedor_id IS NULL
                              AND NOT EXISTS (SELECT 1 FROM usuario_grupo_empresa v WHERE v.usuario_id = a.id));
            IF v_admin IS NOT NULL THEN
                INSERT INTO usuario_grupo (grupo_id, nombre, correo, hash_password, activo, version_sesion, mfa_secreto,
                                           mfa_activo, mfa_ultimo_paso, intentos_fallidos, bloqueado_hasta,
                                           ultimo_acceso, creado_en)
                SELECT v_grupo, LEFT(u.nombre_completo, 150), LOWER(TRIM(u.correo)), u.hash_password, 1, 0,
                       u.mfa_secreto, u.mfa_activo, u.mfa_ultimo_paso, u.intentos_fallidos, u.bloqueado_hasta,
                       u.ultimo_acceso, u.creado_en
                  FROM usuario u WHERE u.id = v_admin;
                SET v_dueno = LAST_INSERT_ID();
                INSERT INTO usuario_grupo_empresa (usuario_grupo_id, empresa_id, usuario_id) VALUES (v_dueno, v_e, v_admin);
                UPDATE usuario
                   SET correo_login = NULL, hash_password = '!sin-clave-v81', version_sesion = version_sesion + 1,
                       mfa_secreto = NULL, mfa_activo = 0, mfa_ultimo_paso = NULL, intentos_fallidos = 0,
                       bloqueado_hasta = NULL
                 WHERE id = v_admin;
                UPDATE refresh_token SET revocado_en = NOW() WHERE usuario_id = v_admin AND revocado_en IS NULL;
            END IF;
        END LOOP;
        CLOSE c_empresas;
    END;
END//
DELIMITER ;

CALL sp_v81_un_solo_dueno(NULL);
DROP PROCEDURE sp_v81_un_solo_dueno;
```

Notas para el programador:
- Las revisiones van en el bloque externo **sin** manejador de `NOT FOUND`: un `SELECT ... INTO` sin filas solo deja un
  aviso y las variables siguen en `NULL`. El manejador vive en el bloque interno, solo para el cursor (si estuviera
  afuera, un `SELECT ... INTO` vacío lo dispararía y cortaría el ciclo).
- `MESSAGE_TEXT` admite 128 caracteres: por eso los mensajes son cortos y van con `LEFT(..., 128)`.
- Las comparaciones de correo y de nombre de grupo siguen el cotejamiento de la base (sin mayúsculas ni tildes), igual
  que el índice único de `grupo_empresa.nombre` y el `existsByNombreIgnoreCase` de Java.
- "Más antiguo" = menor `id` (los ids son crecientes; `creado_en` puede repetirse).
- Grupos con super administrador activo: no se tocan (sus dueños ya tienen el vínculo, punto 30). Grupos sin dueño
  activo: tampoco (punto 31).
- `CHAR_LENGTH` y no `LENGTH` (bytes) al recortar, por las tildes.
- **Si la V81 se detiene:** corregir el correo que dice el mensaje (Usuarios de esa empresa o Grupos en la consola), borrar
  la fila fallida (`DELETE FROM flyway_schema_history WHERE version = '81' AND success = 0;`) y arrancar de nuevo. El
  `DROP PROCEDURE IF EXISTS` del comienzo limpia el procedimiento que haya quedado.

**Cómo se prueba:**
1. **Base vacía del CI** (Flyway recrea `supply_core_test`; la empresa 1 de la V2 no tiene usuarios porque
   `app.admin.password: ""`): la V81 le crea el grupo "Empresa Demo S.A.S." sin dueño y no falla. Lo cubre el arranque
   de cualquier prueba con contexto (`contextLoads`). **Efecto en otras pruebas:** la empresa 1 ya no está "sin grupo";
   revisar las que lo asumían (T1).
2. **Prueba de integración contra MySQL** (`UnSoloDuenoMigracionIntegracionTest`, §5): como Flyway corre antes de que
   haya datos, la prueba lee el archivo de la V81 del classpath, toma el texto entre `DELIMITER //` y `//`, crea el
   procedimiento con `jdbc.execute`, lo llama con el id de cada empresa de prueba (`CALL sp_v81_un_solo_dueno(?)`) y lo
   borra. Es el mismo código que corre Flyway, limitado a las empresas que la prueba siembra.
3. **Copia de la base de Docker, antes de mezclar** (T18, sin tocar la base real):
   ```
   docker compose exec mysql sh -c 'mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" --routines supply_core > /tmp/antes-v81.sql'
   docker compose exec mysql sh -c 'mysql -u root -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE copia_v81"'
   docker compose exec mysql sh -c 'mysql -u root -p"$MYSQL_ROOT_PASSWORD" copia_v81 < /tmp/antes-v81.sql'
   docker compose exec -T mysql sh -c 'mysql -u root -p"$MYSQL_ROOT_PASSWORD" copia_v81' < backend/src/main/resources/db/migration/V81__un_solo_dueno.sql
   ```
   (el cliente `mysql` entiende `DELIMITER`), revisar con las consultas de T18 sobre `copia_v81` y borrarla
   (`DROP DATABASE copia_v81`). Ajustar el nombre de la base y de la variable de la clave a los del `.env` y
   `docker-compose.yml`.

**Lo que debe quedar en el Docker local** (estado de la base en la V80; se confirma con la consulta previa de T18 antes
de aplicar):
- **Ferretería Demo** (sin grupo, varios administradores): grupo propio "Ferretería Demo" (o con número si el nombre ya
  existe); su `ADMIN_SISTEMA` activo de menor id pasa a cuenta de dueño con su misma clave; los demás siguen como
  administradores (pierden la autoaprobación, D72).
- **Andati / andati norte** (grupo con super administrador): sin cambios; su super administrador es el dueño de las dos
  sedes y entra ahora por `/ingreso`. Si su correo coincide con el de un usuario de empresa, la V81 se detiene (revisión 2).
- **Empresa Demo (id 1):** grupo propio sin dueño (la persona confirmó que no tiene `ADMIN_SISTEMA` activo; si la
  consulta previa muestra uno, la V81 lo hará dueño por D70 y hay que avisarle antes de aplicar).

## 2. Backend

### 2.1 `CorreoGlobal` (P2) y `DuenoVinculos` (nuevo)
- `usuario/service/CorreoGlobal.enUso(correo, excluirUsuarioId)`: una consulta que suma
  `SELECT COUNT(*) FROM usuario WHERE correo_login = ? AND id <> ?` y `SELECT COUNT(*) FROM usuario_grupo WHERE correo =
  ?`. Javadoc: "ni otro usuario de empresa ni una cuenta de dueño". Método nuevo `enUsoPorUsuario(correo)` (solo
  `usuario.correo_login`), para reactivar a un dueño sin chocar con su propia cuenta.
- `grupo/service/DuenoVinculos.java` (nuevo, `@Component`, solo `JdbcTemplate`, sin otros servicios para no formar
  ciclos de beans). Consultas a mano:
  - `Optional<Long> cuentaDe(Long usuarioId, Long empresaId)`: `SELECT usuario_grupo_id FROM usuario_grupo_empresa
    WHERE usuario_id = ? AND empresa_id = ?`.
  - `boolean esDuenoActivo(Long usuarioId, Long empresaId)`: vínculo + `usuario_grupo.activo = 1` + `grupo_empresa.activo
    = 1`.
  - `boolean sesionEsDueno()`: `SesionActual.usuario()` tiene `ADMIN_SISTEMA` y `esDuenoActivo(id,
    EmpresaContexto.requerida())`. Es lo que usan las excepciones de D72.
  - `Set<Long> usuariosDuenos(Long empresaId)`: `SELECT usuario_id FROM usuario_grupo_empresa WHERE empresa_id = ?` (marca
    `dueno` en Usuarios, sin N+1).
  - `List<SedeDeDueno> sedes(Long usuarioGrupoId)`: record interno `(empresaId, usuarioId, nombreComercial, estado)`:
    `SELECT v.empresa_id, v.usuario_id, e.nombre_comercial, s.estado FROM usuario_grupo_empresa v JOIN usuario u ON
    u.id = v.usuario_id AND u.empresa_id = v.empresa_id JOIN empresa e ON e.id = v.empresa_id LEFT JOIN suscripcion s ON
    s.empresa_id = v.empresa_id WHERE v.usuario_grupo_id = ? AND u.activo = 1 ORDER BY e.id`. Solo lee datos de la
    plataforma y `usuario.activo`; el filtro "suscripción permite entrar" lo aplica Java con
    `EstadoSuscripcion.permiteAcceso()`.
  - Javadoc de clase: por qué cruza empresas (la cuenta de dueño es global, 035) y que **nunca** recibe un id del request.

### 2.2 JWT y DTOs de sesión
- `JwtUtil`:
  - `generarEleccionSede(Long usuarioGrupoId, int versionSesion)` y `EleccionSede validarEleccionSede(String token)`
    (record nuevo `security/jwt/EleccionSede(usuarioGrupoId, versionSesion)`): claim nuevo `dsel` (`CLAIM_ELECCION_SEDE`),
    `sv`, sin `emp`, 300 s (`VIGENCIA_DESAFIO_SEGUNDOS`). Un token de sesión, de plataforma o un desafío no pasan como
    comprobante, y el comprobante no pasa en `validar` (ya exige `emp`), `validarPlataforma` ni los desafíos.
  - `boolean esDesafioDueno(String token)`: `true` si es un desafío con `mfag` vigente (para que `/api/auth/mfa` sepa qué
    camino tomar). Se conservan `generarDesafioMfaGrupo` y `validarDesafioMfaGrupo` (los usa el dueño).
  - Se **quitan** `generarGrupo`, `validarGrupo` y `CLAIM_GRUPO` (D73). `validar` deja de mirar `grp`; un token viejo de
    grupo deja de servir porque no lleva `emp`.
- `security/dto/LoginResponse`: campo nuevo al final `EleccionSedeResponse eleccionSede` (Javadoc; los constructores y
  `conDesafio` lo dejan en `null`) y fábrica `conEleccion(String comprobante, List<SedeDuenoResponse> sedes)`.
  `EleccionSedeResponse(String comprobante, List<SedeDuenoResponse> sedes)` y `SedeDuenoResponse(Long id, String
  nombreComercial, String estado)` (nuevos, `security/dto/`).
- `UsuarioSesionResponse`: campo `boolean dueno` (al final). `of(UsuarioAutenticado u, boolean dueno)` reemplaza a
  `of(u)` (el compilador muestra los usos: `AuthService.emitirSesion` y `AuthController.me`).
- `security/dto/ElegirSedeRequest(@NotBlank String comprobante, @NotNull @Positive Long empresaId)`.

### 2.3 Ingreso del dueño (puntos 10 a 12, D68)
- `grupo/service/DuenoAuthService.java` (nuevo; se arma con el código de `GrupoAuthService`, que se borra):
  - Constructor con `@Value("${app.sesion.mfa-admin-obligatorio:true}") boolean mfaObligatorio` (D68).
  - `@Transactional(noRollbackFor = NoAutenticadoException.class) ResultadoDueno login(LoginRequest req)`: busca
    `usuarioGrupoRepository.findByCorreoIgnoreCase`; **un** BCrypt (con el hash de relleno si no existe); correo
    inexistente, clave mala, bloqueada, inactiva o grupo inactivo → 401 `"Credenciales inválidas"` (mismo texto que
    `AuthService.CREDENCIALES_INVALIDAS`), auditoría `GRUPO_LOGIN` fallida y `registrarFallo` (mismos `SesionProperties`).
    Si `mfaObligatorio || u.isMfaActivo()` → devuelve el desafío (`generarDesafioMfaGrupo`; la primera vez crea el
    secreto y entrega `secretoMfa` y `otpauthUri`). Si no → limpia intentos, `ultimoAcceso`, audita `GRUPO_LOGIN` éxito y
    devuelve "cuenta lista" (`usuarioGrupoId`). `ResultadoDueno` = record `(Long usuarioGrupoId, LoginResponse desafio)`.
  - `@Transactional(noRollbackFor = ...) Long verificarMfa(String desafio, String codigo)`: igual que
    `GrupoAuthService.verificarMfa` pero devuelve el id de la cuenta (no emite token de grupo).
  - Es transaccional **sin empresa** (ruta pública): no llama a `EmpresaContexto.como`.
- `grupo/service/DuenoSedesService.java` (nuevo, **sin** `@Transactional`; recorre sedes con `EmpresaContexto.como`):
  - `LoginResponse abrir(Long usuarioGrupoId)`: `sedes = duenoVinculos.sedes(id)` filtradas por `permiteAcceso`.
    Ninguna → `AccesoDenegadoException` con el mismo código y mensaje que `AccesoEmpresaService.exigirPuedeEntrar` para
    una suscripción suspendida (reutilizar su constante; si no la hay, crearla allí y usarla en los dos lados). Una → `entrar(cuenta, sede)`. Varias →
    `LoginResponse.conEleccion(jwtUtil.generarEleccionSede(id, version), lista)`.
  - `LoginResponse elegir(ElegirSedeRequest req)`: valida el comprobante (401 si vencido o alterado); la cuenta existe,
    está activa, su grupo activo y su `version_sesion` es la del comprobante (si no, 401); la sede está en `sedes(id)`
    y permite entrar (si no, 404 `"La empresa indicada no existe"`); `entrar`.
  - `List<SedeDuenoResponse> misSedes()`: desde la sesión: `cuentaDe(sesion.id(), EmpresaContexto.requerida())`; si no
    hay vínculo, o la cuenta o su grupo no están activos → 404. Devuelve las sedes que permiten entrar.
  - `LoginResponse cambiar(Long empresaId, String refreshTokenActual)`: mismas comprobaciones que `misSedes`; la sede
    pedida debe estar en la lista (y no ser la actual); si no → 404. Abre la nueva con `entrar` y después cierra la sesión
    actual con `authService.cerrarSesion(refreshTokenActual, sesion.id())` (en la sede actual, como `/logout`).
  - `private LoginResponse entrar(Long cuenta, SedeDeDueno s)`: `EmpresaContexto.como(s.empresaId(), () ->
    authService.iniciarSesionDeGrupo(s.usuarioId(), cuenta))` (ya audita `GRUPO_ENTRAR` en la empresa y revisa usuario
    activo, `ADMIN_SISTEMA` y suscripción).
- `AuthService`:
  - `emitirSesion` llena `dueno` con `duenoVinculos.esDuenoActivo(usuario.getId(), usuario.getEmpresaId())`.
  - Javadoc de `iniciarSesionDeGrupo` y del rechazo `deGrupo` (ya no mencionan `/api/grupo/entrar`); el rechazo se
    conserva como defensa.
- `AuthController`:
  - `/login`: si `correoGlobal.empresaDe` no encuentra empresa → `duenoAuth.login(req)`; con desafío lo devuelve; con
    cuenta lista → `duenoSedes.abrir(id)`. Si el correo no es de un dueño, `DuenoAuthService` ya respondió 401 con el
    mismo tiempo (se retira `AuthService.loginCorreoDesconocido` o queda solo para las pruebas: borrarlo si nadie más lo
    usa).
  - `/mfa`: si `jwtUtil.esDesafioDueno(desafio)` → `duenoSedes.abrir(duenoAuth.verificarMfa(...))`; si no, el camino de
    hoy.
  - `POST /sedes/elegir` (pública) → `duenoSedes.elegir`.
  - `GET /sedes` → `duenoSedes.misSedes()`; `POST /sedes/{empresaId}/entrar` con `RefreshRequest` →
    `duenoSedes.cambiar(...)` (P1: sin `@RequierePermiso`, Javadoc que lo explica).
  - `/me`: `UsuarioSesionResponse.of(sesion, duenoVinculos.esDuenoActivo(sesion.id(), sesion.empresaId()))`.
- `AuthFilter.RUTAS_PUBLICAS` y `RateLimitFilter.RUTAS_LIMITADAS`: suman `/api/auth/sedes/elegir`.

### 2.4 Retirar la puerta del grupo (D73)
- Borrar `GrupoAuthController`, `GrupoController`, `GrupoAuthService`, `GrupoSesionService`, `GrupoEmpresaService`,
  `security/context/GrupoActual`, `security/context/GrupoAutenticado`, los DTO `LoginGrupoRequest`,
  `MfaGrupoRequest`, `SesionGrupoResponse`, `EmpresaEntrableResponse` (si nadie más los usa) y sus pruebas
  (`GrupoAuthServiceTest`, `GrupoControllerTest`, `GrupoEmpresaServiceTest`, `GrupoSesionServiceTest`, la parte de token
  de grupo de `JwtUtilGrupoTest`).
- `AuthFilter`: quitar `"/api/grupo/auth/**"`, `PREFIJO_GRUPO`, su rama y el colaborador `GrupoSesionService`. Una
  petición a `/api/grupo/...` cae en la rama normal: sin token 401; con token de empresa 404 (no hay controlador).
- `RolInterceptor`: quitar `PREFIJO_GRUPO` y actualizar su Javadoc. `RateLimitFilter`: quitar `"/api/grupo/auth/**"`.
- `GrupoTableroService`: en vez de `GrupoEmpresaService.empresas()` usa `DuenoSedesService.misSedes()`; sigue sin
  `@Transactional` y suma con `EmpresaContexto.como` por sede (mismas cifras de hoy).
- `grupo/controller/DuenoController.java` (nuevo, `/api/dueno`): `GET /tablero` con
  `@RequierePermiso(Permisos.TABLERO_VER)` (P1), parámetros `desde`/`hasta` como hoy, Javadoc.
- `AccionAuditoria.GRUPO_ENTRAR` y `AccionPlataforma.GRUPO_LOGIN`/`GRUPO_MFA` se conservan (cambia el Javadoc).

### 2.5 La cuenta del dueño: clave, segundo factor, recuperación (puntos 16 a 20)
- `grupo/service/DuenoCuentaService.java` (nuevo, **sin** `@Transactional`; la escritura de la cuenta va en un método
  `@Transactional` de un bean aparte o con `usuarioGrupoRepository.save`, y el corte de sesiones fuera de ella):
  - `void cambiarClavePropia(CambioPasswordRequest req)`: cuenta de la sesión (`cuentaDe`, 404 si no); actual correcta
    (409 `PASSWORD_ACTUAL`), distinta (409 `PASSWORD_REPETIDA`), fuerte (P4, 400 `ReglasCredencial.MENSAJE_FUERTE`);
    guarda el hash, sube `version_sesion`, limpia intentos y bloqueo; corta sesiones en **todas** sus sedes; audita
    `PASSWORD_CAMBIAR` en la sede actual (sin la clave).
  - `void fijarClave(Long usuarioGrupoId, String nueva)` (recuperación) y el método común
    `private void cortarSesionesEnTodas(Long usuarioGrupoId)`: para cada vínculo, `EmpresaContexto.como(eid, () ->
    vinculoService.cortarSesiones(cuenta, eid))`.
  - `ConfiguracionMfaResponse configurarMfa()` y `void activarMfa(String codigo)`: la misma lógica de
    `MfaUsuarioService.configurar/activar` sobre `UsuarioGrupo` (secreto, `mfaUltimoPaso`, `MFA_YA_ACTIVO`,
    `MFA_SIN_CONFIGURAR`, `CODIGO_MFA_INVALIDO`); audita `MFA_ACTIVAR` en la sede actual.
  - `void solicitarRecuperacion(String correo)`: cuenta por correo, activa y con grupo activo; primera sede con vínculo
    activo (`sedes(id)`, cualquier estado de suscripción); `EmpresaContexto.como(sede, () ->
    recuperacionService.solicitarParaDueno(usuarioId, cuenta.getCorreo(), cuenta.getNombre()))`. Si no hay cuenta o
    sede, no hace nada (el controlador responde igual).
- `RecuperacionPasswordService`:
  - `solicitarParaDueno(Long usuarioInternoId, String correo, String nombre)`: el mismo token de hoy (fila con el
    usuario interno y la empresa de esa sede), la misma espera entre pedidos y el correo a la cuenta de dueño.
  - `restablecer(token, nueva)` devuelve `Long`: `null` para un usuario normal (como hoy) y, si el usuario del token
    está vinculado (`duenoVinculos.cuentaDe`), exige la regla fuerte, cierra el token y los pendientes, audita
    `PASSWORD_RECUPERAR_USAR` ("cuenta de dueño") y devuelve el id de la cuenta **sin** tocar la clave del usuario
    interno. `solicitar` sigue ignorando al usuario interno.
- `AuthController`: `/recuperar` → si no hay empresa por correo, `duenoCuenta.solicitarRecuperacion(correo)`; mismo
  mensaje siempre. `/restablecer` → si `restablecer` devolvió una cuenta, `duenoCuenta.fijarClave(cuenta, nueva)`
  fuera de la transacción de la empresa. `/mfa/configurar` y `/mfa/activar` → si la sesión es de un usuario vinculado
  (`cuentaDe` presente), `DuenoCuentaService`; si no, `MfaUsuarioService`.
- `PerfilController.cambiarPassword`: igual, dueño → `DuenoCuentaService.cambiarClavePropia`; si no, `UsuarioService`
  (que conserva su `exigirNoEsDeGrupo` como defensa).
- `UsuarioService.perfil()`: `dueno = true` y `mfaActivo` de la cuenta de dueño cuando la sesión es la de un vinculado.
- Desactivar al dueño (punto 20): ya lo hace `GrupoPlataformaService.desactivar` (versión de sesión + desvincular); solo
  se prueba.

### 2.6 Consola: alta, sede, grupos y restablecer clave (puntos 1 a 9, 19, 25 a 28, 34)
- `plataforma/dto/EmpresaCrearRequest`: `correoEmpresa` sin `@NotBlank` (sigue `@Email` y `@Size`); Javadoc de los
  campos `admin*` → "dueño de la empresa". Los nombres JSON `admin*` **no cambian** (evita romper clientes y pruebas).
- `EmpresaCambiosRequests`:
  - `EditarEmpresa.correoEmpresa` opcional (igual que arriba).
  - `AgregarSede` pasa a ser solo los datos de la sede: record nuevo `SedeNueva(razonSocial, nombreComercial, nit,
    correoEmpresa opcional, direccionPrincipal, subdominio, correoEmergencia, planCodigo, estadoInicial,
    inicioPeriodo, diasPrueba, modulos)` con las mismas validaciones de `EmpresaCrearRequest`; se quitan `grupoNombre`,
    `superAdmin` y `SuperAdminNuevo`. `SedeAgregadaResponse(sede, grupoId, duenosVinculados)`.
    `SedeNueva.aAlta(String telefono)` arma el `EmpresaCrearRequest` interno (campos `admin*` en `null` salvo
    `adminTelefono` = teléfono de la empresa de origen), así `crearEmpresa` no cambia de firma; ese request no pasa por
    `@Valid` (lo arma Java) y `crearBase` nunca lee los `admin*`.
  - `RestablecerDueno(passwordNueva, passwordConfirmacion, boolean reiniciarMfa)` con `ReglasPassword` (P4).
- `EmpresaAltaService`: `crearEmpresa` guarda `correoEmpresa` vacío como `NULL` (el teléfono sigue saliendo de
  `adminTelefono`; en la sede lo pone `SedeNueva.aAlta`); `sembrarAdministrador` se convierte en `sembrarEmpresa(String direccion)`
  (General, pesos, calificación, checklist, caja, "Sede principal"; **sin** usuario). `deshacer` sin cambios.
- `GrupoPlataformaService`:
  - `String nombreLibre(String base)` (público, Javadoc): limpia espacios, recorta a 150 y agrega " 2", " 3"... hasta
    que `existsByNombreIgnoreCase` dé falso (tope 1000; al pasarlo, 409 `GRUPO_DUPLICADO`).
  - `crearParaEmpresa(String base)`: crea el grupo con `nombreLibre`; si la restricción única salta (carrera), reintenta
    una vez.
  - `crearSuperAdmin`: `CORREO_DUPLICADO` "Ese correo ya está registrado" con `correoGlobal.enUso(correo, null)`
    (reemplaza el `existsByCorreoIgnoreCase` y el `exigirCorreoLibre` por empresa). Se separa en
    `crearDueno(Long grupoId, String nombre, String correo, String clave)` (sin las confirmaciones ni el mínimo del DTO),
    que el alta reutiliza; si vincular falla, desactiva la cuenta (como hoy) y relanza.
  - `cambiarEstado(..., true)`: revisa `correoGlobal.enUsoPorUsuario(correo)` antes de reactivar.
  - `asignarEmpresa(empresaId, null)` (Quitar del grupo, D74): crea un grupo propio nuevo (`crearParaEmpresa` con el
    nombre comercial) y asigna la empresa a él; los dueños del grupo anterior se desvinculan (como hoy). La respuesta
    trae el grupo nuevo. Unir a otro grupo (punto 28) ya hace lo pedido.
  - `restablecerClave(Long grupoId, Long id, RestablecerDueno req)` (punto 19): 404 si la cuenta no es del grupo;
    confirmación (400 `CONFIRMACION_NO_COINCIDE`); hash; `version_sesion + 1`; intentos y bloqueo en cero; si
    `reiniciarMfa`, borra secreto, `mfaActivo` y `mfaUltimoPaso`; corta sesiones en todas sus sedes; audita
    `AccionPlataforma.GRUPO_DUENO_CLAVE` (nueva) con grupo, cuenta, correo y `mfaReiniciado` (nunca la clave).
- `PlataformaGrupoController`: `POST /grupos/{id}/super-admin/{usuario}/clave` (`@Valid RestablecerDueno`, 204).
  Javadoc. (La ruta sigue con "super-admin" para no romper la 064; la pantalla dice "dueño".)
- `EmpresaPlataformaService.crear(req)` (alta, punto 2), en este orden:
  1. Validar **todo** antes de escribir: confirmaciones, plan, módulos, estado, subdominio, inicio, NIT,
     `correoGlobal.enUso(adminCorreo, null)` (409 `CORREO_DUPLICADO` "Ese correo ya está registrado") y
     `DatosEmpresa.correoOpcional(correoEmpresa)` (vacío → `null`).
  2. `grupo = grupoService.crearParaEmpresa(nombreComercial)`.
  3. `crearConCodigo` (empresa + suscripción, sin grupo) → `apagar` módulos → `EmpresaContexto.como(e,
     altaService.sembrarEmpresa(direccion))`. Si algo de este paso falla: borrar módulos, `deshacer(e)` y borrar el grupo
     vacío; auditar `EMPRESA_CREAR` fallido; relanzar.
  4. `grupoService.asignarEmpresa(e, grupo)` (sin dueños todavía) y `grupoService.crearDueno(grupo, adminNombre,
     adminCorreo, adminPassword)`. Si falla: la empresa queda en su grupo; auditar `EMPRESA_CREAR` exitoso con
     `"falló: dueño; reparar en Grupos"` y relanzar (P6).
  5. Auditar `EMPRESA_CREAR` con `grupo=`, `dueno=<correo>`.
  - La versión con `NitCompartido` se conserva para la sede, pero sin crear dueño ni grupo (método privado
    `crearBase(...)` que hacen los pasos 1 y 3 sin el correo del dueño; la usan el alta y la sede).
- `SedeClientePlataformaService.agregar(origenId, SedeNueva)` (puntos 6 a 9):
  1. Origen (404); su grupo (`null` → 409 `SIN_DUENO` "Primero agrega el dueño en Grupos"); grupo activo (409
     `GRUPO_INACTIVO`); dueños activos del grupo (ninguno → 409 `SIN_DUENO`). Todo antes de escribir.
  2. `crearBase(sede, NitCompartido(grupo, origen))` con el teléfono de la empresa de origen.
  3. `grupoService.asignarEmpresa(sede, grupo)`: vincula a **todos** los dueños activos (idempotente; repara si se
     repite). Si falla: la sede queda creada, auditoría `EMPRESA_SEDE_AGREGAR` fallida con el paso y relanzar (como hoy).
  4. Auditar con `duenos=<correos>`.
  - Se borran `validar` (lo del super administrador), `faltaSuperAdmin` y los códigos `FALTA_SUPER_ADMIN`,
    `GRUPO_CON_SUPER_ADMIN`.
- `EmpresaDetalleResponse.GrupoDeEmpresa`: `superAdmins` (correos) se reemplaza por `duenos:
  List<DuenoResumen(id, nombre, correo, activo)>` (punto 34; tablas de plataforma). `PlataformaEmpresaController`
  `agregarSede` recibe `SedeNueva`.

### 2.7 Usuarios: marca "Dueño" y protección (puntos 21 a 23)
- `UsuarioResponse`: campo `boolean dueno` (al final, Javadoc "usuario interno vinculado a una cuenta de dueño; lo marca
  el servidor"). `of(u, dueno)`; `of(u)` queda con `false` solo para los caminos donde el usuario no puede ser dueño
  (crear, actualizar, activar, desactivar: los tres últimos ya rechazan al dueño).
- `UsuarioService.buscar` y `obtener`: `duenoVinculos.usuariosDuenos(EmpresaContexto.requerida())` una vez por página.
- Protección (punto 22): ya está en todas las rutas de `/api/usuarios/{id}/...` que modifican; esta spec **la prueba**
  en todas (`actualizar`, `activar`, `desactivar`, `mfa/reiniciar`, `password`, `permisos`) y revisa que
  `UsuarioPermisoService.cambiar` rechace antes de escribir. El 404 de otra empresa va antes del 409.

### 2.8 Excepciones de "el Dueño" (D72)
Reemplazar `roles.contains(Roles.ADMIN_SISTEMA)` por `duenoVinculos.sesionEsDueno()` en: `TurnoService.aprobar`,
`AutorizacionService.consumir`, `AprobacionSolicitudService` (autoaprobación y el `esDueno` que pasa al repositorio),
`AdjudicacionService` (las dos), `OrdenDirectaService`, `FacturaService`, `PagoService`.
`AccesoEmpresaService.vencimientoParaDueno(Long empresaId, boolean esDueno)` y `EmpresaController` le pasa
`duenoVinculos.sesionEsDueno()`. Actualizar Javadoc y comentarios ("el Dueño (ADMIN_SISTEMA)" → "el dueño (usuario
vinculado a una cuenta de dueño, D72)"). Los mensajes de error no cambian. Las consultas de repositorio que reciben
`esDueno` (`SolicitudCompraRepository`, `AdjudicacionRepository`) no cambian su SQL.

## 3. Frontend
- `npm run api:tipos` (o a mano, como en la 063): `LoginResponse.eleccionSede`, `SedeDuenoResponse`,
  `UsuarioSesionResponse.dueno`, `UsuarioResponse.dueno`, `SedeNueva`, `RestablecerDueno`, `GrupoDeEmpresa.duenos`.
  Quitar de `modelos.ts` `SesionGrupo`, `EmpresaEntrable`, `SuperAdminDeSede` y `DesafioMfa` si ya nadie los usa.
- `core/sesion/sesion.service.ts`: `esDueno = computed(() => this.usuario()?.dueno === true)`; `sedes` (señal, se carga
  con `GET /api/auth/sedes` solo si es dueño, al cargar el contexto); `elegirSede(comprobante, empresaId)` (guarda la
  sesión); `cambiarSede(empresaId)` (manda el refresh token actual, guarda la sesión nueva, recarga el contexto). Se
  quitan `desdeGrupo`, `iniciarDesdeGrupo`, `volverAlGrupo` y la clave `sc.desdeGrupo` (borrar también `sc.grupo` de
  `sessionStorage` al iniciar, para no dejar restos).
- `features/ingreso/ingreso.{ts,html}`: tercer paso "¿A qué sede entras?" cuando la respuesta (de la clave o del código)
  trae `eleccionSede`: lista de sedes con nombre y estado, botón por sede → `elegirSede` → `entrar()`. "Volver" regresa
  a la clave. Un 401 (comprobante vencido) muestra "Tu tiempo para elegir terminó. Ingresa de nuevo." y vuelve al
  primer paso.
- `layout/shell/shell.{ts,html}`: en los tres lugares donde hoy está "Cambiar de empresa", **"Cambiar de sede"** si
  `esDueno() && sedes().length > 1`: abre la lista (`sc-ventana-vidrio` con el estilo de ventanas vigente) y marca la
  actual; al elegir, `cambiarSede` y navegar a `/app/inicio`. El nombre del rol en la barra: "Dueño" si `esDueno()`.
  Entrada "Tablero de mis sedes" (→ `/app/tablero-sedes`) para el mismo caso.
- `features/dueno/tablero-sedes.ts` (nuevo; se mueve la parte del tablero de `grupo-inicio.ts`) y
  `core/servicios/dueno.service.ts` (`tablero(desde, hasta)` → `GET /api/dueno/tablero`). Ruta `tablero-sedes` en
  `/app` (solo carga si es dueño; si no, el servidor responde 404 y la pantalla lo dice).
- **Retirar la zona `/grupo`:** borrar `features/grupo/*`, `layout/grupo-shell/`, `core/sesion/grupo-sesion.service.ts`,
  `core/servicios/grupo.service.ts`, `grupoGuard` y las ramas `/api/grupo/` del interceptor. En `app.routes.ts`:
  `{ path: 'grupo/ingreso', redirectTo: 'ingreso', pathMatch: 'full' }` y `{ path: 'grupo', redirectTo: 'ingreso',
  pathMatch: 'full' }` (lo demás ya cae en `**`). El interceptor suma `/api/auth/sedes/elegir` a sus rutas públicas.
- Consola, `features/plataforma/empresa-formulario.{ts,html}`: la sección "Administrador" se llama **"Dueño de la
  empresa"** (etiquetas "Nombre del dueño", "Correo del dueño", "Contraseña del dueño"...); "Correo de la empresa"
  opcional (`Validators.email` sin `required`). Modo `sede`: sin campos de dueño, de grupo ni de super administrador;
  muestra "Entrarán con su cuenta: <correos de los dueños activos>" o, si no hay, el aviso "Esta empresa no tiene dueño
  activo: agrégalo primero en Grupos" y el botón Guardar deshabilitado. Se quitan `pideGrupo`, `pideSuperAdmin`,
  `superExistentes` y sus validadores.
- `features/plataforma/empresas.{ts,html}`: en "Grupo y sedes" la lista de dueños (nombre, correo, estado) y
  **"Restablecer clave del dueño"** por dueño (ventana con clave dos veces y "Reiniciar segundo factor"); el 409
  `SIN_DUENO` de agregar sede se muestra con `avisos.error`.
- `features/plataforma/grupos.ts`: "Dueños (super administradores)" → **"Dueños"**; "Restablecer clave" por dueño (la
  misma ventana); confirmación de "Quitar del grupo": "La sede pasará a un grupo propio y quedará sin dueño hasta que le
  agregues uno."; de "Unir empresa existente" desde otro grupo: "Sus dueños actuales perderán el acceso a ella y entrarán
  los de este grupo."
- `features/usuarios/usuarios.{ts,html}`: chip **"Dueño"** en vez de "Administrador" cuando `u.dueno`; en esa fila no
  salen Editar, Desactivar, Restablecer clave, Reiniciar segundo factor ni Permisos (el servidor igual responde 409).
  `core/formato/etiquetas.ts`: función `nombreRol(codigo, dueno)`.
- `features/perfil/perfil.{ts,html}`: rol "Dueño"; los textos de cambiar clave y segundo factor no cambian (el servidor
  decide la cuenta).
- **D72 en pantallas:** usar `sesion.esDueno()` en vez de `tieneRol(['ADMIN_SISTEMA'])` donde la regla es "el dueño
  decide lo suyo": `adjudicaciones/adjudicaciones.ts` l.40, `cotizaciones/analisis.ts` ≈l.59, `solicitudes/
  aprobaciones.ts` l.74, 76 y 91, `caja/caja.ts` l.136, `caja/autorizacion-pin.ts` l.58 y `caja/turno/
  movimiento-caja.ts` l.105. No tocar `caja.ts` l.79, `ventas.ts` l.108 ni `informes.ts` (permisos).

## 4. Lo que NO se toca
- Las migraciones V1 a V80; tablas y columnas (la V81 solo mueve datos).
- Los 126 permisos de `ADMIN_SISTEMA` y el catálogo de roles (no hay rol "Dueño").
- `traslado_grupo` y su pantalla (`/api/traslados-grupo`, `features/inventario/traslados-grupo.ts`).
- `DataInitializer` (sigue creando un administrador sin dueño en desarrollo si `ADMIN_PASSWORD` está definida).
- La consola de plataforma (`usuario_plataforma`, MFA fijo) y su ingreso.
- `SolicitudService` (enrutamiento al rol), `LimiteDescuentoService`, `PreciosService`, notificaciones por rol.
- Specs 035, 037, 060 y 064 (sus documentos los corrige quien corresponda; ver T17), la 055 salvo su fila del índice.

## 5. Pruebas

### Unitarias (JUnit 5 + Mockito)
- `DuenoAuthServiceTest` (nuevo; parte de `GrupoAuthServiceTest`): correo inexistente, clave mala, cuenta bloqueada,
  inactiva y grupo inactivo responden el mismo 401 y llaman a `passwordEncoder.matches` exactamente una vez; la clave
  mala suma al contador y bloquea al llegar al máximo; D68: con `mfaObligatorio=true` siempre desafío (con secreto la
  primera vez), con `false` y MFA inactivo "cuenta lista", con `false` y MFA activo desafío; `verificarMfa` (código
  bueno, malo, reusado, cuenta no disponible).
- `DuenoSedesServiceTest` (nuevo): `abrir` con una sede (llama `iniciarSesionDeGrupo` dentro de su empresa), varias
  (comprobante y lista, sin sesión), ninguna (403 con el mensaje de suscripción); `elegir` con comprobante vencido o
  alterado (401), versión de sesión distinta (401), sede ajena o suspendida (404); `misSedes` y `cambiar` con usuario no
  vinculado, cuenta inactiva, sede de otro grupo, vínculo inactivo, suscripción suspendida y la misma sede (404);
  `cambiar` bueno abre la nueva y cierra el refresh anterior.
- `DuenoCuentaServiceTest` (nuevo): cambiar clave (actual mala, repetida, débil, buena → hash nuevo, versión + 1 y
  `cortarSesiones` en cada sede); `fijarClave`; `configurarMfa`/`activarMfa` sobre la cuenta; `solicitarRecuperacion`
  (sin cuenta, inactiva, sin sede → no hace nada; con sede → `solicitarParaDueno` en esa empresa).
- `JwtUtilTest` o `JwtUtilGrupoTest`: comprobante de elección (válido, vencido con reloj, alterado; un token de
  empresa, de plataforma o un desafío no pasan como comprobante; el comprobante no pasa en `validar`);
  `esDesafioDueno`.
- `RecuperacionPasswordServiceTest`: `solicitarParaDueno` crea el token con el usuario interno y manda al correo de la
  cuenta; `restablecer` de un vinculado devuelve la cuenta, no toca su `hash_password` y exige la regla fuerte; el de un
  usuario normal sigue igual.
- `EmpresaPlataformaServiceTest`: alta crea grupo, empresa, sembrado, asignación y dueño en ese orden (`InOrder`);
  nombre de grupo repetido → con número; correo del dueño ocupado por un usuario o por otra cuenta de dueño → 409 sin
  escribir nada; correo de la empresa vacío se guarda `null`; falla al sembrar → deshace empresa y borra el grupo;
  falla al crear el dueño → no deshace y audita el paso.
- `EmpresaAltaServiceTest`: `sembrarEmpresa` no crea ningún usuario y sí General, pesos, caja y sede principal.
- `EmpresaCrearRequestTest`: `correoEmpresa` vacío es válido; mal escrito → violación.
- `SedeClientePlataformaServiceTest`: origen sin grupo → `SIN_DUENO` y no llama a `crearBase`; grupo sin dueño activo
  → `SIN_DUENO`; grupo inactivo → `GRUPO_INACTIVO`; bueno → crea la sede y llama `asignarEmpresa` (vincula a todos los
  activos); NIT fuera del grupo → `NIT_DUPLICADO`.
- `GrupoPlataformaServiceTest`: `nombreLibre`; `restablecerClave` (confirmación distinta 400, cuenta de otro grupo 404,
  bueno: hash, versión, MFA reiniciado si se pide, corte de sesiones por sede, auditoría sin la clave);
  `asignarEmpresa(e, null)` crea un grupo propio y desvincula a los dueños anteriores; `crearSuperAdmin` con un correo de
  usuario → 409 `CORREO_DUPLICADO` con el mensaje genérico; reactivar con correo tomado por un usuario → 409.
- `UsuarioServiceTest`: `buscar` y `obtener` marcan `dueno`; las seis rutas de modificación responden 409
  `USUARIO_DE_GRUPO` con el dueño y no escriben; `perfil` del dueño trae `dueno = true` y el MFA de la cuenta.
- D72: en `TurnoServiceTest`, `AutorizacionServiceTest`, `AprobacionSolicitudServiceTest`, `AdjudicacionServiceTest`,
  `OrdenDirectaServiceTest`, `FacturaServiceTest`, `PagoServiceTest`: un `ADMIN_SISTEMA` **sin** vínculo recibe el
  rechazo de segregación de cada regla; el dueño sigue con la excepción marcada en la auditoría.
  `AccesoEmpresaServiceTest`: `vencimientoParaDueno(e, false)` → `null`.

### Controlador (MockMvc)
- `AuthControllerTest`: `/login` con correo de dueño (una sede → sesión con `usuario.dueno = true`; varias →
  `eleccionSede` sin `token`); `/mfa` con desafío de dueño; `POST /sedes/elegir` sin token (público) y con cuerpo
  inválido (400); `GET /sedes` y `POST /sedes/{id}/entrar` sin token → 401; `/recuperar` del dueño responde el mismo
  mensaje; `/restablecer` de un token de dueño llama a `fijarClave`; `/me` trae `dueno`.
- `DuenoController` (en `GrupoControllerTest` renombrado a `DuenoControllerTest`): `GET /api/dueno/tablero` sin
  `TABLERO_VER` → 403; no dueño → 404; dueño → cifras.
- `PlataformaConsolaControllerTest`: `POST /grupos/{id}/super-admin/{u}/clave` (204, 400 de validación, 404); alta con
  `correoEmpresa` vacío (201); agregar sede con el cuerpo nuevo y `SIN_DUENO` (409).
- `RateLimitFilterTest`: `/api/auth/sedes/elegir` limitado; `/api/grupo/auth/login` ya no figura.
- `AuthFilter`: `/api/grupo/empresas` sin token → 401 (en la prueba de integración de fugas o en una de filtro).

### Fuga entre empresas (`AislamientoEmpresasTest`, MySQL real)
Cada prueba crea su usuario de plataforma, sus empresas, grupos y dueños (nada asume ids fijos ni el usuario de
plataforma 1) y los borra al final (ampliar `limpiarGrupos`).
1. `duenoNoEligeNiCambiaASedeDeOtroGrupo`: dueño X (grupo 1) con sesión: `POST /api/auth/sedes/{sedeDelGrupo2}/entrar`
   → 404; comprobante de X con esa sede en `/sedes/elegir` → 404.
2. `duenoNoEntraASedeConVinculoInactivo`: misma cuenta, sede del grupo con su usuario interno desactivado → no aparece
   en `GET /api/auth/sedes` y `entrar` → 404.
3. `administradorSinVinculoNoVeNiCambiaSedes`: `ADMIN_SISTEMA` sin vínculo → `GET /api/auth/sedes`,
   `POST /sedes/{id}/entrar` y `GET /api/dueno/tablero` → 404.
4. `comprobanteDeUnDuenoNoAbreSedeDeOtro`: comprobante de X con la sede de Y (otro grupo) → 404; y un comprobante
   alterado → 401.
5. `tableroDelDuenoSumaSoloSusSedesActivas`: ventas sembradas en la sede con vínculo, en una sede del grupo con vínculo
   inactivo y en otra empresa; el total es solo el de la primera.
6. `correoDeDuenoNoSirveParaUnUsuarioDeOtraEmpresa`: como admin de A, crear un usuario con el correo del dueño de B →
   409 `CORREO_DUPLICADO` y el mensaje no contiene "grupo", "dueño" ni el nombre de B; lo mismo al editar y en el
   registro público de proveedor.
7. `recuperarDelDuenoNoTocaOtraEmpresa`: `/recuperar` con el correo del dueño crea **una** fila en
   `recuperacion_password` con la empresa de su sede; ningún `hash_password` ni token de otra empresa cambia; el
   restablecer cambia la clave de la cuenta y la versión de sesión de sus usuarios internos, y no la de otros usuarios.
8. `marcaDuenoYExcepcionesSoloEnSuEmpresa`: `DuenoVinculos.usuariosDuenos(A)` no trae usuarios de B;
   `esDuenoActivo(usuarioDeB, A)` es falso.
- Ajustar las pruebas de grupo existentes que usan `/api/grupo/auth` o `/api/grupo/entrar`
  (`elSuperAdministradorEntraASusEmpresasSinVolverAIngresarYNadieVeLoDeOtroGrupo`, ≈l.7126) para entrar por
  `/api/auth/login`; y las de "Agregar sede" (≈l.6828 y l.6999) al cuerpo nuevo.

### Integración con MySQL real (perfil `test`)
- `UnSoloDuenoMigracionIntegracionTest` (nuevo, `common/tenant/`; ejecuta el procedimiento de la V81 por empresa, §1):
  1. Empresa sin grupo con dos `ADMIN_SISTEMA` activos (claves BCrypt conocidas): grupo propio con el nombre comercial;
     el de menor id queda dueño (fila en `usuario_grupo` con su hash, su MFA y su bloqueo; vínculo; su usuario con
     `correo_login` NULL, clave inservible, versión + 1 y refresh revocados); el otro sigue con `correo_login`.
     `POST /api/auth/login` con el correo y la clave de antes → 200, una sede, `usuario.dueno = true`; el otro
     administrador entra como siempre y `dueno = false`.
  2. Dos empresas con el mismo nombre comercial: el segundo grupo lleva " 2".
  3. Empresa en un grupo con super administrador: la V81 no la toca (sin grupo nuevo ni cuenta nueva).
  4. Empresa sin ningún `ADMIN_SISTEMA` activo: grupo propio, sin cuenta de dueño.
  5. Conflicto 1 (correo del administrador ya es de una cuenta de dueño) y conflicto 2 (correo de una cuenta de dueño
     lo usa un usuario de esa empresa): el `CALL` falla con un mensaje que empieza con `V81:` y nombra el correo, y la
     base queda igual (sin grupo nuevo, sin cuenta nueva, usuario intacto).
- `UnSoloDuenoIntegracionTest` (nuevo, `common/tenant/`, MockMvc y su propio usuario de plataforma):
  1. Alta por la consola → filas de `grupo_empresa`, `usuario_grupo`, `usuario_grupo_empresa`; el dueño entra por
     `/api/auth/login` directo a su única sede, con los mismos permisos de `ADMIN_SISTEMA` (`GET /api/perfil/permisos`
     trae exactamente los del rol en `rol_permiso`; ninguno menos).
  2. Agregar sede sin administrador → el dueño entra con el mismo correo y clave, recibe la elección y elige; "cambiar
     de sede" con su sesión abre la otra y el refresh anterior queda revocado; también con un JWT de más de 15 minutos
     renovado por `/refresh` (reloj o renovar y volver a cambiar).
  3. Perfil › cambiar clave del dueño: el JWT de las dos sedes deja de servir en la siguiente petición.
  4. Consola › restablecer clave del dueño con "reiniciar segundo factor": igual corte y el MFA queda en blanco.
  5. Desactivar al dueño en Grupos: sus sesiones de las dos sedes dejan de servir.
  6. Agregar sede a una empresa sin dueño → 409 `SIN_DUENO` y no se crea ninguna empresa.

### Frontend (Vitest)
- `ingreso.spec.ts`: con `eleccionSede` aparece "¿A qué sede entras?" con las sedes; elegir llama a
  `/api/auth/sedes/elegir` y navega; desafío MFA y después elección; 401 al elegir vuelve al primer paso.
- `sesion.service.spec.ts`: `esDueno`; `cambiarSede` manda el refresh y guarda la sesión nueva; ya no existe
  `desdeGrupo`.
- `shell.spec.ts`: "Cambiar de sede" solo para el dueño con más de una sede; "Dueño" en la barra; "Tablero de mis sedes".
- `tablero-sedes.spec.ts` (de `grupo-inicio.spec.ts`): pide `/api/dueno/tablero` y muestra las cifras del servidor.
- `guards.spec.ts`/`app.spec.ts`: sin `grupoGuard`; `/grupo/ingreso` y `/grupo` redirigen a `/ingreso`.
- `empresas.spec.ts`: alta con "Dueño de la empresa" y correo de la empresa opcional; sede sin campos de dueño ni super
  administrador; aviso y Guardar deshabilitado sin dueño activo; "Restablecer clave del dueño" manda el POST.
- `grupos.spec.ts`: "Dueños"; restablecer clave; textos de quitar y unir.
- `usuarios.spec.ts`: chip "Dueño" y sin botones en su fila; un administrador normal sigue con sus botones.
- Las pruebas de las pantallas de D72 (`aprobaciones`, `adjudicaciones`, `analisis`, `caja`, `autorizacion-pin`,
  `movimiento-caja`) usan `dueno` en el usuario de la sesión en vez del rol.
- Se borran `grupo-inicio.spec.ts` e `ingreso-grupo.spec.ts`.

## Puerta de verificación (la corre el hilo principal antes del commit)
```
cd backend && ./mvnw clean && ./mvnw -q verify
cd backend && sh mvnw -B -ntp -q org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc -Ddoclint=all -Dshow=private
   (sin ninguna línea "warning:" ni "error:")
cd frontend && npm run api:tipos && npm test && npx ng build
```
Más: las ocho pruebas de fuga nuevas en `AislamientoEmpresasTest` y la revisión en Docker (T18) solo con filas de la
base o peticiones en los registros.

## Riesgos
- **La V81 toca el ingreso de los administradores que pasan a dueño.** Se prueba contra una copia de la base de Docker
  antes de mezclar; se detiene ante un correo en conflicto; plan B: la consola restablece la clave del dueño.
- **Pruebas existentes** que asumían la empresa 1 sin grupo, que entraban por `/api/grupo/**` o que esperaban que un
  `ADMIN_SISTEMA` cualquiera se autoaprobara (D72): se ajustan en la tarea que cambia cada cosa, no se borran sin
  reemplazo.
- **D72 cambia el comportamiento** de Ferretería Demo (sus administradores pierden la autoaprobación): va en la nota del
  PR.
- **Correo único sin candado** (P2): riesgo residual bajo, detectable con la consulta de control.
- **Ciclos de beans:** `DuenoVinculos` solo depende de `JdbcTemplate`; `AuthService` no depende de los servicios de
  dueño (los orquesta `AuthController`). Si aparece un ciclo, se resuelve moviendo la orquestación al controlador, no con
  `@Lazy`.
- **Transacciones que cruzan sedes:** `DuenoSedesService`, `DuenoCuentaService`, `GrupoTableroService` y los pasos del
  alta no pueden ser `@Transactional` (con `open-in-view: false`, una transacción abierta se queda en la empresa con que
  nació y `EmpresaContexto.como` no la cambia).
