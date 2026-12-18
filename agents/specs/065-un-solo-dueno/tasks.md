# Tasks 065

Detalle de cada paso en `plan.md` (las secciones se citan como §). Una task a la vez; se marca `[x]` solo con sus pruebas
en verde. Rama de construcción `feature/un-solo-dueno`, sacada de `develop` **después** de mezclar la 064.

**Reglas de oro que aplican a toda la spec:**
- Empresa del JWT: cada sesión es de una sola empresa (`emp`); las consultas que cruzan sedes parten de la sesión o de
  la cuenta de dueño ya autenticada, nunca de un id del request sin comprobar el vínculo. SQL a mano con `empresa_id`
  (o con el vínculo) y su prueba de fuga en `AislamientoEmpresasTest`.
- Endpoints nuevos: `@RequierePermiso` o la justificación P1 del plan (rutas de sesión en `/api/auth/**`); el tablero
  lleva `TABLERO_VER`. Los que se tocan conservan el suyo.
- Solo se crea la V81 (solo datos); no se edita ninguna `V*`; `./mvnw clean` después de crearla.
- Nunca se loguea ni se audita una clave, un token ni un secreto de MFA. Claves solo en variables de entorno.
- Los servicios que recorren sedes con `EmpresaContexto.como` **no** son `@Transactional` (plan, Riesgos).
- Javadoc en todo método, record, constructor y campo nuevo (doclint del CI); sin dependencias nuevas; la UI no decide
  permisos ni calcula cifras.

**No se toca:** las migraciones V1 a V80; los permisos del rol `ADMIN_SISTEMA` y el catálogo de roles; `traslado_grupo`
y su pantalla; `DataInitializer`; la consola de plataforma y su ingreso; `SolicitudService` (enrutamiento),
`LimiteDescuentoService`, `PreciosService` y las notificaciones por rol; las specs 035, 037, 055, 060 y 064 (salvo lo
que dice T17); pantallas fuera de Ingreso, barra (shell), Perfil, Usuarios, consola (Empresas y Grupos) y las seis de
D72.

## Antes de programar
- [x] T0a (2026-12-18): La persona toma D68 a D74, todas (a), y aprueba la spec.
- [ ] T0b: La 064 está mezclada en `develop`; se saca `feature/un-solo-dueno` de `develop` actualizado; la V81 sigue
      libre en el README (si no, renumerar a la siguiente y corregir la reserva).

## Construcción
- [ ] T1: **V81.** `V81__un_solo_dueno.sql` con el SQL exacto del plan §1. `./mvnw clean`. Nueva
      `common/tenant/UnSoloDuenoMigracionIntegracionTest` con los cinco casos de §5 (lee el procedimiento del archivo y lo
      llama por empresa de prueba; cada caso siembra y borra lo suyo). Correr `./mvnw -q verify` completo y ajustar las
      pruebas que asumían la empresa 1 sin grupo.
      Archivos: la migración, la prueba nueva, pruebas existentes que fallen por el grupo de la empresa 1.
      Cierra: `contextLoads` y `UnSoloDuenoMigracionIntegracionTest` en verde (los casos de ingreso con la clave de antes
      se completan en T4: dejarlos marcados con un `// T4` y activarlos allí).
- [ ] T2: **Correo único y vínculos.** `CorreoGlobal.enUso` mira las dos tablas y `enUsoPorUsuario` (§2.1);
      `grupo/service/DuenoVinculos` (§2.1). Fugas 6 y 8 de §5 en `AislamientoEmpresasTest`.
      Cierra: `CorreoUnicoValidator`/`UsuarioServiceTest` ajustados, fugas 6 y 8 en verde.
- [ ] T3: **JWT y DTOs de sesión.** `JwtUtil` (comprobante `dsel`, `esDesafioDueno`; todavía **sin** quitar el token de
      grupo), `EleccionSede`, `LoginResponse.eleccionSede` + `conEleccion`, `EleccionSedeResponse`, `SedeDuenoResponse`,
      `ElegirSedeRequest`, `UsuarioSesionResponse.dueno` + `of(u, dueno)` (§2.2).
      Cierra: pruebas del comprobante en `JwtUtilTest`/`JwtUtilGrupoTest`; todo compila.
- [ ] T4: **Ingreso del dueño.** `DuenoAuthService` y `DuenoSedesService` (§2.3); `AuthService.emitirSesion` con
      `dueno`; `AuthController` (`/login`, `/mfa`, `/sedes/elegir`, `GET /sedes`, `POST /sedes/{id}/entrar`, `/me`);
      `AuthFilter` y `RateLimitFilter` con `/api/auth/sedes/elegir`. Activar los casos `// T4` de la prueba de la V81.
      Cierra: `DuenoAuthServiceTest`, `DuenoSedesServiceTest`, `AuthControllerTest`, `RateLimitFilterTest`.
- [ ] T5: **Retirar `/api/grupo` (D73) y tablero del dueño.** Borrar lo que lista §2.4 y sus pruebas; `AuthFilter`,
      `RolInterceptor`, `RateLimitFilter` y `JwtUtil` sin token de grupo; `GrupoTableroService` con `misSedes`;
      `DuenoController` `GET /api/dueno/tablero` con `TABLERO_VER`.
      Cierra: `DuenoControllerTest`, `GrupoTableroServiceTest` ajustado; `/api/grupo/empresas` sin token → 401.
- [ ] T6: **Cuenta del dueño.** `DuenoCuentaService` (clave propia, `fijarClave`, MFA, recuperación);
      `RecuperacionPasswordService.solicitarParaDueno` y `restablecer` que devuelve la cuenta; ramas en `AuthController`
      (`/recuperar`, `/restablecer`, `/mfa/configurar`, `/mfa/activar`) y `PerfilController`; `UsuarioService.perfil`
      del dueño (§2.5).
      Cierra: `DuenoCuentaServiceTest`, `RecuperacionPasswordServiceTest`, `AuthControllerTest`, `UsuarioServiceTest`.
- [ ] T7: **Consola: grupos y clave del dueño.** `GrupoPlataformaService` (`nombreLibre`, `crearParaEmpresa`,
      `crearDueno`, `crearSuperAdmin` con correo global, reactivar con `enUsoPorUsuario`, `asignarEmpresa(e, null)` →
      grupo propio, `restablecerClave`), `AccionPlataforma.GRUPO_DUENO_CLAVE`, `RestablecerDueno`, ruta
      `POST /grupos/{id}/super-admin/{usuario}/clave` (§2.6).
      Cierra: `GrupoPlataformaServiceTest`, `PlataformaConsolaControllerTest`.
- [ ] T8: **Alta con dueño.** `EmpresaCrearRequest`/`EditarEmpresa` con correo de la empresa opcional,
      `EmpresaAltaService.sembrarEmpresa` y `crearEmpresa` sin correo obligatorio, `EmpresaPlataformaService.crear` en el
      orden de §2.6 con `crearBase`, `EmpresaDetalleResponse.GrupoDeEmpresa.duenos`.
      Cierra: `EmpresaPlataformaServiceTest`, `EmpresaAltaServiceTest`, `EmpresaCrearRequestTest`.
- [ ] T9: **Agregar sede sin administrador.** `SedeNueva` (+ `aAlta`), `SedeAgregadaResponse`,
      `SedeClientePlataformaService.agregar` con `SIN_DUENO`; `PlataformaEmpresaController.agregarSede` (§2.6).
      Cierra: `SedeClientePlataformaServiceTest`, `PlataformaConsolaControllerTest`.
- [ ] T10: **Usuarios: marca "Dueño" y protección.** `UsuarioResponse.dueno`, `buscar`/`obtener` con
      `usuariosDuenos`; pruebas 409 `USUARIO_DE_GRUPO` en las seis rutas (§2.7).
      Cierra: `UsuarioServiceTest` (y `UsuarioPermisoService` si hace falta).
- [ ] T11: **D72 en el backend.** `duenoVinculos.sesionEsDueno()` en los siete servicios y
      `vencimientoParaDueno(empresaId, esDueno)` + `EmpresaController` (§2.8).
      Cierra: las siete pruebas de servicio con el caso "administrador sin vínculo" y `AccesoEmpresaServiceTest`.
- [ ] T12: **Fugas.** Pruebas 1, 2, 3, 4, 5 y 7 de §5 en `AislamientoEmpresasTest`; ampliar `limpiarGrupos`; ajustar
      las pruebas de grupo existentes (≈l.6828, 6999, 7126) al ingreso por `/api/auth/login` y al cuerpo nuevo de la
      sede.
      Cierra: `AislamientoEmpresasTest` completo en verde.
- [ ] T13: **Integración de punta a punta.** `common/tenant/UnSoloDuenoIntegracionTest` con los seis casos de §5 (su
      propio usuario de plataforma; no asume ids).
      Cierra: la prueba en verde con `./mvnw -q verify`.
- [ ] T14: **Front: sesión, ingreso y barra.** `npm run api:tipos`; `SesionService` (`esDueno`, `sedes`, `elegirSede`,
      `cambiarSede`, sin `desdeGrupo`); paso "¿A qué sede entras?" en Ingreso; "Cambiar de sede", rol "Dueño" y
      "Tablero de mis sedes" en la barra; `features/dueno/tablero-sedes.ts` + `dueno.service.ts`; retirar la zona
      `/grupo` y sus archivos; redirecciones de `/grupo/ingreso` y `/grupo` (§3).
      Cierra: `ingreso.spec.ts`, `sesion.service.spec.ts`, `shell.spec.ts`, `tablero-sedes.spec.ts`, `guards.spec.ts`/
      `app.spec.ts`; `npm test` y `npx ng build`.
- [ ] T15: **Front: consola.** `empresa-formulario` ("Dueño de la empresa", correo de la empresa opcional, modo sede sin
      dueño ni super administrador, aviso sin dueño activo), `empresas` (dueños y "Restablecer clave del dueño",
      `SIN_DUENO`), `grupos` ("Dueños", restablecer clave, textos de quitar y unir) (§3).
      Cierra: `empresas.spec.ts`, `grupos.spec.ts`; `npm test` y `npx ng build`.
- [ ] T16: **Front: Usuarios, Perfil y D72.** Chip "Dueño" sin botones en su fila, `nombreRol`, Perfil; `esDueno()` en
      las seis pantallas de D72 (§3).
      Cierra: `usuarios.spec.ts` y las pruebas de esas pantallas; `npm test` y `npx ng build`.

## Documentación (la hace el arquitecto o el hilo principal al cerrar; `CLAUDE.md` lo revisa la persona)
- [ ] T17: `CLAUDE.md`: regla 9 (tres niveles: plataforma; **dueño** del negocio —cuenta de dueño vinculada a sus
      sedes— y administradores de la empresa, los dos con `ADMIN_SISTEMA`; usuarios con rol) y la decisión vigente de
      Sedes D54 ("el dueño entra a todas por `/ingreso` con su cuenta de dueño; ya no hay `/grupo/ingreso`; toda empresa
      nace con su grupo"); más una línea de la 065 en "Decisiones vigentes" (dueño = `usuario_grupo` vinculado; correo
      único entre usuarios y dueños lo exige Java; excepciones de "el Dueño" solo para el dueño, D72).
      `agents/product.md` (≈l.13): separar "Dueño del negocio" de "Administrador de la empresa". `agents/specs/
      README.md`: fila de la 065 (estado) y fila de la **055** ("toma la **V82 o la siguiente libre**"; la V81 es de la
      065). `PROGRESS.md`: sección vigente (D72 y el ingreso único) y la trampa de la V81 detenida (`DELETE FROM
      flyway_schema_history ... success = 0`). Las specs 035, 037, 060 y 064: solo si la persona lo pide, una nota al
      comienzo "Cambiado por la 065 (puntos ...)".

## Cierre
- [ ] T18: **Revisado en Docker con evidencia** (necesita la sesión de la persona para la consola y el ingreso).
      1. Antes de mezclar: consulta previa y prueba de la V81 sobre una **copia** (`copia_v81`, plan §1):
         ```sql
         SELECT e.id, e.nombre_comercial, e.grupo_id FROM empresa e ORDER BY e.id;
         SELECT u.empresa_id, u.id, u.correo, u.activo FROM usuario u JOIN usuario_rol ur ON ur.usuario_id = u.id
           JOIN rol r ON r.id = ur.rol_id AND r.codigo = 'ADMIN_SISTEMA' ORDER BY u.empresa_id, u.id;
         SELECT id, grupo_id, correo, activo FROM usuario_grupo;
         SELECT g.correo FROM usuario_grupo g JOIN usuario u ON u.correo_login = LOWER(g.correo);   -- debe venir vacía
         ```
         Confirmar con la persona quién queda de dueño en cada empresa (Ferretería Demo: el administrador de menor id;
         Andati y andati norte: su super administrador; Empresa Demo id 1: sin dueño).
      2. `docker compose up -d --build` **sin** `down -v` → `flyway_schema_history` con la 81 en éxito; filas de
         `grupo_empresa`, `usuario_grupo` y `usuario_grupo_empresa` iguales a lo esperado.
      3. Con la persona: el dueño de Ferretería Demo entra por `/ingreso` con su clave de siempre (una sede, directo);
         el de Andati elige sede y cambia de sede desde la barra; una empresa nueva por la consola con "Dueño de la
         empresa" y correo de la empresa vacío; "Agregar sede" sin administrador y el dueño entra a ella; un
         administrador de Ferretería Demo ya no se autoaprueba (D72). Evidencia: filas en la base y las peticiones
         `/api/auth/login`, `/api/auth/sedes/elegir` y `/api/auth/sedes/{id}/entrar` en los registros del backend.
      4. Marcar los criterios de aceptación de `spec.md` y el estado del índice.

## Puerta de verificación (la corre el hilo principal antes de cada commit; no basta el reporte)
```
cd backend && ./mvnw clean && ./mvnw -q verify
cd backend && sh mvnw -B -ntp -q org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc -Ddoclint=all -Dshow=private
   -> ninguna línea "warning:" ni "error:"
cd frontend && npm run api:tipos && npm test && npx ng build
```
Más: las ocho pruebas de fuga de §5 (T2 y T12) y T18 solo con filas de la base o peticiones en los registros.
