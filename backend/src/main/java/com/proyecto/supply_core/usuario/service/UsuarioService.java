package com.proyecto.supply_core.usuario.service;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.common.util.Ordenamiento;
import com.proyecto.supply_core.grupo.service.DuenoVinculos;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.service.MfaUsuarioService;
import com.proyecto.supply_core.security.service.SesionUsuarioService;
import com.proyecto.supply_core.usuario.dto.CambioPasswordRequest;
import com.proyecto.supply_core.usuario.dto.RestablecerPasswordRequest;
import com.proyecto.supply_core.usuario.dto.UsuarioRequest;
import com.proyecto.supply_core.usuario.dto.UsuarioResponse;
import com.proyecto.supply_core.usuario.dto.UsuarioUpdateRequest;
import com.proyecto.supply_core.usuario.entity.Rol;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.RolRepository;
import com.proyecto.supply_core.usuario.enums.TipoCredencial;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;
import com.proyecto.supply_core.usuario.validation.CodigosRol;
import com.proyecto.supply_core.usuario.validation.ReglasCredencial;

/**
 * Gestión de usuarios internos y del portal proveedor.
 * <p>Las validaciones de formato y de datos (correo único, roles existentes, regla PROVEEDOR)
 * viven en los requests ({@code usuario.validation}). Aquí quedan las reglas que dependen del
 * estado: nunca se borra (se desactiva), nadie se desactiva a sí mismo y siempre queda al menos
 * un ADMIN_SISTEMA activo.</p>
 */
@Service
public class UsuarioService {

    private static final Logger log = LoggerFactory.getLogger(UsuarioService.class);
    /** Campos por los que se puede ordenar el listado (nunca hashPassword). */
    private static final Set<String> CAMPOS_ORDENABLES =
            Set.of("nombreCompleto", "correo", "activo", "ultimoAcceso", "creadoEn");

    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;
    private final SesionUsuarioService sesiones;
    private final MfaUsuarioService mfa;
    private final CorreoGlobal correoGlobal;
    private final CentroCostoUsuario centroCostoUsuario;
    private final DuenoVinculos duenoVinculos;

    /**
     * @param usuarioRepository acceso a usuarios
     * @param rolRepository     acceso a roles
     * @param passwordEncoder   hash BCrypt
     * @param auditoriaService  registro de las acciones sensibles sobre usuarios
     * @param sesiones          corta las sesiones al cambiar la clave o desactivar la cuenta
     * @param mfa               segundo factor (reinicio por un administrador)
     * @param correoGlobal      correo único en todas las empresas (spec 037)
     * @param centroCostoUsuario centro de costo por defecto de quien puede solicitar (spec 063)
     * @param duenoVinculos     marca "Dueño" de los usuarios vinculados a una cuenta de dueño (spec 065)
     */
    public UsuarioService(UsuarioRepository usuarioRepository, RolRepository rolRepository,
            PasswordEncoder passwordEncoder, AuditoriaService auditoriaService, SesionUsuarioService sesiones,
            MfaUsuarioService mfa, CorreoGlobal correoGlobal, CentroCostoUsuario centroCostoUsuario,
            DuenoVinculos duenoVinculos) {
        this.duenoVinculos = duenoVinculos;
        this.centroCostoUsuario = centroCostoUsuario;
        this.correoGlobal = correoGlobal;
        this.sesiones = sesiones;
        this.mfa = mfa;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Lista usuarios con filtros opcionales.
     *
     * @param texto    coincidencia parcial en nombre o correo ({@code null} o vacío = todos)
     * @param activo   filtra por estado ({@code null} = ambos)
     * @param rol      código de rol ({@code null} = todos)
     * @param pageable página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de usuarios
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<UsuarioResponse> buscar(String texto, Boolean activo, String rol, Pageable pageable) {
        String filtroTexto = (texto == null || texto.isBlank()) ? null : texto.trim();
        String filtroRol = (rol == null || rol.isBlank()) ? null : CodigosRol.normalizar(rol);
        Pageable pagina = Ordenamiento.validar(pageable, CAMPOS_ORDENABLES);
        Set<Long> duenos = duenoVinculos.usuariosDuenos(EmpresaContexto.requerida()); // una consulta por página
        return PageResponse.of(usuarioRepository.buscar(filtroTexto, activo, filtroRol, pagina),
                u -> UsuarioResponse.of(u, duenos.contains(u.getId())));
    }

    /**
     * Obtiene un usuario.
     *
     * @param id id del usuario
     * @return usuario
     * @throws NoEncontradoException si no existe
     */
    @Transactional(readOnly = true)
    public UsuarioResponse obtener(Long id) {
        Usuario u = buscarEntidad(id);
        return UsuarioResponse.of(u, duenoVinculos.usuariosDuenos(EmpresaContexto.requerida()).contains(u.getId()));
    }

    /**
     * Crea un usuario en la empresa del administrador que lo registra.
     * <p>El request ya llega validado ({@code @Valid}). Si dos altas simultáneas usan el mismo
     * correo, el UNIQUE de la BD responde 409.</p>
     *
     * @param req datos del nuevo usuario
     * @return usuario creado
     */
    @Transactional
    public UsuarioResponse crear(UsuarioRequest req) {
        Usuario u = new Usuario();
        u.setEmpresaId(buscarEntidad(SesionActual.usuario().id()).getEmpresaId());
        u.setNombreCompleto(req.nombreCompleto().trim());
        u.setCorreo(normalizarCorreo(req.correo()));
        Set<Rol> rolesNuevos = resolverRoles(req.roles());
        u.setTipoCredencial(ReglasCredencial.validar(codigos(rolesNuevos), null, u.getEmpresaId(), req.password()));
        u.setHashPassword(passwordEncoder.encode(req.password()));
        u.setCentroCostoId(centroCostoUsuario.resolver(rolesNuevos, null, req.centroCostoId()));
        u.setProveedorId(req.proveedorId());
        u.setRoles(rolesNuevos);
        Usuario guardado = usuarioRepository.save(u);
        log.info("Usuario {} creado por {}", guardado.getId(), SesionActual.usuario().id());
        auditoriaService.exito(AccionAuditoria.USUARIO_CREAR, EntidadAuditada.USUARIO, guardado.getId(),
                describir(guardado));
        return UsuarioResponse.of(guardado);
    }

    /**
     * Actualiza datos y roles de un usuario.
     *
     * @param id  usuario a editar
     * @param req nuevos datos
     * @return usuario actualizado
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si el correo lo usa otro usuario o se quitaría el último admin activo
     */
    @Transactional
    public UsuarioResponse actualizar(Long id, UsuarioUpdateRequest req) {
        Usuario u = buscarEntidad(id);
        exigirNoEsDeGrupo(id);
        String correo = normalizarCorreo(req.correo());
        if (correoGlobal.enUso(correo, id)) {
            throw new NegocioException("CORREO_DUPLICADO", "Ese correo ya está registrado");
        }
        Set<Rol> roles = resolverRoles(req.roles());

        boolean pierdeAdmin = u.codigosRoles().contains(Roles.ADMIN_SISTEMA)
                && roles.stream().noneMatch(r -> Roles.ADMIN_SISTEMA.equals(r.getCodigo()));
        if (pierdeAdmin && u.isActivo()) {
            validarNoEsUltimoAdmin();
        }
        if (u.getTipoCredencial() == TipoCredencial.PIN && ReglasCredencial.administra(codigos(roles), id, u.getEmpresaId())) {
            throw new NegocioException("CLAVE_FUERTE_REQUERIDA", "Quien administra usuarios no puede entrar con PIN: "
                    + "restablezca su clave con una fuerte antes de darle ese rol");
        }

        String antes = describir(u);
        u.setNombreCompleto(req.nombreCompleto().trim());
        u.setCorreo(correo);
        u.setCentroCostoId(centroCostoUsuario.resolver(roles, id, req.centroCostoId()));
        u.setProveedorId(req.proveedorId());
        u.getRoles().clear();
        u.getRoles().addAll(roles);
        auditoriaService.exito(AccionAuditoria.USUARIO_EDITAR, EntidadAuditada.USUARIO, id,
                "antes: " + antes + " | después: " + describir(u));
        return UsuarioResponse.of(u);
    }

    /**
     * Reactiva un usuario.
     *
     * @param id usuario
     * @return usuario activo
     * @throws NoEncontradoException si no existe
     */
    @Transactional
    public UsuarioResponse activar(Long id) {
        Usuario u = buscarEntidad(id);
        exigirNoEsDeGrupo(id);
        u.setActivo(true);
        auditoriaService.exito(AccionAuditoria.USUARIO_ACTIVAR, EntidadAuditada.USUARIO, id, "correo=" + u.getCorreo());
        return UsuarioResponse.of(u);
    }

    /**
     * Desactiva un usuario (no se borra: su historial se conserva) y le corta todas las sesiones.
     *
     * @param id usuario
     * @return usuario inactivo
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si intenta desactivarse a sí mismo o es el último admin activo
     */
    @Transactional
    public UsuarioResponse desactivar(Long id) {
        if (id.equals(SesionActual.usuario().id())) {
            throw new NegocioException("AUTO_DESACTIVACION", "No puede desactivar su propio usuario");
        }
        Usuario u = buscarEntidad(id);
        exigirNoEsDeGrupo(id);
        if (u.isActivo() && u.codigosRoles().contains(Roles.ADMIN_SISTEMA)) {
            validarNoEsUltimoAdmin();
        }
        u.setActivo(false);
        sesiones.revocarSesiones(u);
        log.info("Usuario {} desactivado por {}", id, SesionActual.usuario().id());
        auditoriaService.exito(AccionAuditoria.USUARIO_DESACTIVAR, EntidadAuditada.USUARIO, id,
                "correo=" + u.getCorreo());
        return UsuarioResponse.of(u);
    }

    /**
     * Quita el segundo factor de un usuario que perdió su teléfono y le corta las sesiones.
     *
     * @param id usuario al que se le reinicia el MFA
     * @throws NegocioException      si intenta reiniciar el suyo propio
     * @throws NoEncontradoException si no existe
     */
    @Transactional
    public void reiniciarMfa(Long id) {
        exigirNoEsDeGrupo(id);
        mfa.reiniciar(id);
    }

    /**
     * El administrador asigna una clave o un PIN nuevo (p. ej. si el usuario lo olvidó; spec 022, D10). La regla depende
     * de los roles de la persona. Las sesiones abiertas del usuario se cortan y nunca se devuelve ni se audita la clave.
     *
     * @param id  usuario
     * @param req contraseña nueva ya validada
     * @throws NoEncontradoException si no existe
     */
    @Transactional
    public void restablecerPassword(Long id, RestablecerPasswordRequest req) {
        Usuario u = buscarEntidad(id);
        exigirNoEsDeGrupo(id);
        u.setTipoCredencial(ReglasCredencial.validar(u.codigosRoles(), u.getId(), u.getEmpresaId(), req.passwordNueva()));
        u.setHashPassword(passwordEncoder.encode(req.passwordNueva()));
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        sesiones.revocarSesiones(u);
        log.info("Credencial del usuario {} restablecida por {}", id, SesionActual.usuario().id());
        // nunca se audita la contraseña, solo el hecho y el tipo
        auditoriaService.exito(AccionAuditoria.USUARIO_RESTABLECER_PASSWORD, EntidadAuditada.USUARIO, id,
                "correo=" + u.getCorreo() + "; tipo=" + u.getTipoCredencial());
    }

    /**
     * El dueño del software restablece la clave de un administrador de la empresa (spec 060). Se llama dentro del
     * contexto de la empresa ({@code EmpresaContexto.como}), así que solo ve a los usuarios de esa empresa: el correo
     * de un administrador de otra empresa da 404, igual que uno que no existe o que no es administrador. La clave debe
     * ser fuerte (D10), se cortan las sesiones del usuario, se limpia el bloqueo por intentos y, si se pide, se
     * reinicia su segundo factor. La clave nunca se loguea ni se audita; la auditoría de la empresa queda sin usuario
     * y con el texto "por la plataforma".
     *
     * @param correo       correo del administrador
     * @param clave        clave nueva ya confirmada
     * @param reiniciarMfa si también se borra su segundo factor
     * @throws NoEncontradoException      si no hay un ADMIN_SISTEMA con ese correo en la empresa
     * @throws NegocioException           {@code USUARIO_DE_GRUPO} si es el usuario interno de un super administrador
     * @throws ParametroInvalidoException si la clave no cumple la regla fuerte
     */
    @Transactional
    public void restablecerPorPlataforma(String correo, String clave, boolean reiniciarMfa) {
        Usuario u = usuarioRepository.findByCorreoIgnoreCase(correo.trim())
                .filter(x -> x.codigosRoles().contains(Roles.ADMIN_SISTEMA))
                .orElseThrow(() -> new NoEncontradoException("Administrador", correo.trim()));
        exigirNoEsDeGrupo(u.getId());
        u.setTipoCredencial(ReglasCredencial.validar(u.codigosRoles(), u.getId(), u.getEmpresaId(), clave));
        u.setHashPassword(passwordEncoder.encode(clave));
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        sesiones.revocarSesiones(u);
        log.info("Credencial del administrador {} restablecida por la plataforma (mfaReiniciado={})", u.getId(),
                reiniciarMfa);
        auditoriaService.exito(AccionAuditoria.USUARIO_RESTABLECER_PASSWORD, EntidadAuditada.USUARIO, u.getId(),
                "correo=" + u.getCorreo() + "; tipo=" + u.getTipoCredencial() + "; por la plataforma");
        if (reiniciarMfa) {
            mfa.vaciar(u);
            auditoriaService.exito(AccionAuditoria.MFA_DESACTIVAR, EntidadAuditada.USUARIO, u.getId(),
                    "correo=" + u.getCorreo() + "; por la plataforma");
        }
    }

    /**
     * El usuario logueado cambia su propia contraseña. Se cierran todas sus sesiones (también la actual): debe
     * iniciar sesión de nuevo con la clave nueva.
     *
     * @param req contraseña actual y nueva
     * @throws NegocioException si entra con PIN (lo asigna el jefe), la actual no coincide o la nueva es igual a la actual
     */
    @Transactional
    public void cambiarPasswordPropia(CambioPasswordRequest req) {
        Usuario u = buscarEntidad(SesionActual.usuario().id());
        exigirNoEsDeGrupo(u.getId());
        if (u.getTipoCredencial() == TipoCredencial.PIN) {
            throw new NegocioException("PIN_ASIGNADO", "Su PIN lo asigna el administrador: pídale uno nuevo si lo olvidó");
        }
        if (!passwordEncoder.matches(req.passwordActual(), u.getHashPassword())) {
            throw new NegocioException("PASSWORD_ACTUAL", "La contraseña actual no es correcta");
        }
        if (req.passwordActual().equals(req.passwordNueva())) {
            throw new NegocioException("PASSWORD_REPETIDA", "La nueva contraseña debe ser distinta a la actual");
        }
        if (ReglasCredencial.administra(u.codigosRoles(), u.getId(), u.getEmpresaId())
                && !ReglasCredencial.esFuerte(req.passwordNueva())) {
            throw new ParametroInvalidoException(ReglasCredencial.MENSAJE_FUERTE);
        }
        u.setHashPassword(passwordEncoder.encode(req.passwordNueva()));
        sesiones.revocarSesiones(u);
        auditoriaService.exito(AccionAuditoria.PASSWORD_CAMBIAR, EntidadAuditada.USUARIO, u.getId(), null);
    }

    /**
     * Datos del usuario logueado.
     *
     * @return perfil propio
     */
    @Transactional(readOnly = true)
    public UsuarioResponse perfil() {
        UsuarioResponse perfil = obtener(SesionActual.usuario().id());
        if (!perfil.dueno()) {
            return perfil;
        }
        // el segundo factor del dueño vive en su cuenta, no en su usuario interno (spec 065)
        return duenoVinculos.cuentaDe(perfil.id(), EmpresaContexto.requerida())
                .map(cuenta -> perfil.conMfaActivo(duenoVinculos.mfaActivoDeCuenta(cuenta))).orElse(perfil);
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Busca la entidad con sus roles.
     *
     * @param id id del usuario
     * @return entidad
     * @throws NoEncontradoException si no existe
     */
    private Usuario buscarEntidad(Long id) {
        return usuarioRepository.findWithRolesById(id)
                .orElseThrow(() -> new NoEncontradoException("Usuario", id));
    }

    /**
     * El Dueño vinculado a un super administrador de grupo (spec 035) lo administra el grupo desde la plataforma: ni
     * credenciales, ni roles, ni estado, ni segundo factor se tocan desde la empresa.
     *
     * @param id usuario que se quiere modificar
     * @throws NegocioException {@code USUARIO_DE_GRUPO} si es el usuario vinculado de un super administrador
     */
    private void exigirNoEsDeGrupo(Long id) {
        if (usuarioRepository.contarVinculosDeGrupo(id) > 0) {
            throw new NegocioException("USUARIO_DE_GRUPO",
                    "Este usuario lo administra el grupo de empresas desde la plataforma");
        }
    }

    /**
     * @param roles roles
     * @return sus códigos
     */
    private static Set<String> codigos(Set<Rol> roles) {
        return roles.stream().map(Rol::getCodigo).collect(Collectors.toSet());
    }

    /**
     * Convierte códigos a entidades. {@code @RolesExistentes} ya garantizó que existen y son visibles para la empresa.
     *
     * @param codigos códigos de rol (cualquier mayúscula/espacio)
     * @return entidades de rol
     * @throws NegocioException si alguno no existe (solo si se llamó al Service sin {@code @Valid})
     */
    private Set<Rol> resolverRoles(Set<String> codigos) {
        Set<String> limpios = codigos.stream().map(CodigosRol::normalizar).collect(Collectors.toSet());
        Set<Rol> roles = new HashSet<>(rolRepository.findByCodigoIn(limpios));
        if (roles.size() != limpios.size()) {
            throw new NegocioException("ROL_INEXISTENTE", "Hay roles inexistentes en " + limpios);
        }
        return roles;
    }

    /**
     * Impide dejar el sistema sin administradores activos.
     *
     * @throws NegocioException si solo queda un ADMIN_SISTEMA activo
     */
    private void validarNoEsUltimoAdmin() {
        if (usuarioRepository.countByActivoTrueAndRoles_Codigo(Roles.ADMIN_SISTEMA) <= 1) {
            throw new NegocioException("ULTIMO_ADMIN", "Debe quedar al menos un administrador del sistema activo");
        }
    }

    /**
     * Resumen legible del usuario para la auditoría (sin contraseña).
     *
     * @param u usuario
     * @return texto con correo, roles, estado, centro de costo y proveedor
     */
    private static String describir(Usuario u) {
        return "correo=" + u.getCorreo() + ", roles=" + new TreeSet<>(u.codigosRoles())
                + ", activo=" + u.isActivo() + ", centroCostoId=" + u.getCentroCostoId()
                + ", proveedorId=" + u.getProveedorId();
    }

    /**
     * Normaliza el correo para guardarlo y compararlo siempre igual.
     *
     * @param correo correo recibido
     * @return correo sin espacios y en minúsculas
     */
    private static String normalizarCorreo(String correo) {
        return correo.trim().toLowerCase(Locale.ROOT);
    }
}
