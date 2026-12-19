package com.proyecto.supply_core.grupo.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.AsignacionGrupoResponse;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.GrupoResponse;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.RestablecerDueno;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.SuperAdminCrearRequest;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.SuperAdminResponse;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupoEmpresa;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.TrasladoGrupoRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.service.DatosEmpresa;
import com.proyecto.supply_core.plataforma.service.PlataformaAuditoriaService;
import com.proyecto.supply_core.usuario.service.CorreoGlobal;
import com.proyecto.supply_core.security.context.PlataformaActual;

/**
 * Grupos de empresas en la consola de la plataforma (spec 035): crear grupos, asignar o quitar empresas y crear al
 * super administrador. La plataforma sigue sin leer datos de negocio: solo toca el grupo de cada empresa y, para
 * vincular al super administrador, crea o desactiva un usuario dentro de cada empresa con {@code EmpresaContexto.como}.
 * <p>No es transaccional por sí mismo (igual que el alta de empresas): cada paso abre su transacción en la empresa que
 * le toca, y si algo falla a mitad de camino se deshace lo ya hecho.</p>
 */
@Service
public class GrupoPlataformaService {

    private static final Logger log = LoggerFactory.getLogger(GrupoPlataformaService.class);
    /** Largo máximo del nombre de un grupo. */
    private static final int TOPE_NOMBRE = 150;
    /** Hasta qué número se prueba el sufijo del nombre repetido. */
    private static final int TOPE_SUFIJO = 1000;

    private final GrupoEmpresaRepository grupoRepository;
    private final UsuarioGrupoRepository usuarioGrupoRepository;
    private final UsuarioGrupoEmpresaRepository vinculoRepository;
    private final EmpresaRepository empresaRepository;
    private final TrasladoGrupoRepository trasladoRepository;
    private final GrupoVinculoService vinculoService;
    private final PasswordEncoder passwordEncoder;
    private final PlataformaAuditoriaService auditoria;
    private final CorreoGlobal correoGlobal;

    /**
     * @param grupoRepository        grupos
     * @param usuarioGrupoRepository super administradores
     * @param vinculoRepository      vínculos con las empresas
     * @param empresaRepository      empresas
     * @param trasladoRepository     traslados entre empresas (no se saca del grupo a una con traslados en tránsito)
     * @param vinculoService         usuarios vinculados dentro de cada empresa
     * @param passwordEncoder        hash BCrypt de la clave del super administrador
     * @param auditoria              auditoría global
     * @param correoGlobal           correo único entre usuarios y dueños (spec 065)
     */
    public GrupoPlataformaService(GrupoEmpresaRepository grupoRepository, UsuarioGrupoRepository usuarioGrupoRepository,
            UsuarioGrupoEmpresaRepository vinculoRepository, EmpresaRepository empresaRepository,
            TrasladoGrupoRepository trasladoRepository,
            GrupoVinculoService vinculoService, PasswordEncoder passwordEncoder,
            PlataformaAuditoriaService auditoria, CorreoGlobal correoGlobal) {
        this.correoGlobal = correoGlobal;
        this.grupoRepository = grupoRepository;
        this.usuarioGrupoRepository = usuarioGrupoRepository;
        this.vinculoRepository = vinculoRepository;
        this.empresaRepository = empresaRepository;
        this.trasladoRepository = trasladoRepository;
        this.vinculoService = vinculoService;
        this.passwordEncoder = passwordEncoder;
        this.auditoria = auditoria;
    }

    /**
     * Lista los grupos con sus empresas y sus super administradores.
     *
     * @return grupos, el más nuevo primero
     */
    @Transactional(readOnly = true)
    public List<GrupoResponse> listar() {
        Map<Long, List<Empresa>> empresas = empresaRepository.findAll().stream().filter(e -> e.getGrupoId() != null)
                .collect(Collectors.groupingBy(Empresa::getGrupoId));
        Map<Long, List<UsuarioGrupo>> admins = usuarioGrupoRepository.findAll().stream()
                .collect(Collectors.groupingBy(UsuarioGrupo::getGrupoId));
        Set<Long> conTraslados = new HashSet<>(trasladoRepository.gruposConTraslados());
        return grupoRepository.findAll().stream().sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .map(g -> GrupoResponse.of(g, empresas.getOrDefault(g.getId(), List.of()),
                        admins.getOrDefault(g.getId(), List.of()), conTraslados.contains(g.getId())))
                .toList();
    }

    /**
     * Crea un grupo vacío.
     *
     * @param nombre nombre del grupo
     * @return grupo creado
     * @throws NegocioException {@code GRUPO_DUPLICADO} si ya hay uno con ese nombre
     */
    public GrupoResponse crear(String nombre) {
        String limpio = nombre.trim().replaceAll("\\s+", " ");
        if (grupoRepository.existsByNombreIgnoreCase(limpio)) {
            throw new NegocioException("GRUPO_DUPLICADO", "Ya existe un grupo llamado " + limpio);
        }
        GrupoEmpresa g = new GrupoEmpresa();
        g.setNombre(limpio);
        GrupoEmpresa guardado = grupoRepository.save(g);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_CREAR, null, true,
                "grupo=" + guardado.getId() + "; nombre=" + limpio);
        return GrupoResponse.of(guardado, List.of(), List.of(), false);
    }

    /**
     * Primer nombre libre a partir de una base: la base limpia y recortada a 150 caracteres o, si ya existe un grupo así
     * (sin distinguir mayúsculas), la base con " 2", " 3"... (spec 065, D70).
     *
     * @param base nombre deseado (por ejemplo, el nombre comercial de la empresa)
     * @return nombre que ningún grupo usa todavía
     * @throws NegocioException {@code GRUPO_DUPLICADO} si pasan de mil los grupos con esa base
     */
    public String nombreLibre(String base) {
        String limpio = base.trim().replaceAll("\\s+", " ");
        if (limpio.length() > TOPE_NOMBRE) {
            limpio = limpio.substring(0, TOPE_NOMBRE).trim();
        }
        String candidato = limpio;
        for (int n = 2; n <= TOPE_SUFIJO; n++) {
            if (!grupoRepository.existsByNombreIgnoreCase(candidato)) {
                return candidato;
            }
            String sufijo = " " + n;
            String raiz = limpio.length() + sufijo.length() > TOPE_NOMBRE
                    ? limpio.substring(0, TOPE_NOMBRE - sufijo.length()).trim() : limpio;
            candidato = raiz + sufijo;
        }
        throw new NegocioException("GRUPO_DUPLICADO", "Ya hay demasiados grupos llamados " + limpio);
    }

    /**
     * Crea el grupo propio de una empresa con el primer nombre libre a partir de su nombre comercial. Si dos altas
     * simultáneas eligen el mismo nombre y la restricción única de la base salta, reintenta una vez con un nombre nuevo.
     *
     * @param base nombre comercial de la empresa
     * @return el grupo creado (sin empresas ni dueños todavía)
     * @throws NegocioException {@code GRUPO_DUPLICADO} si no se encuentra un nombre libre
     */
    public GrupoEmpresa crearParaEmpresa(String base) {
        for (int intento = 1;; intento++) {
            GrupoEmpresa g = new GrupoEmpresa();
            g.setNombre(nombreLibre(base));
            try {
                GrupoEmpresa guardado = grupoRepository.saveAndFlush(g);
                auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_CREAR, null, true,
                        "grupo=" + guardado.getId() + "; nombre=" + guardado.getNombre() + "; propio de una empresa");
                return guardado;
            } catch (DataIntegrityViolationException e) {
                if (intento >= 2) {
                    throw new NegocioException("GRUPO_DUPLICADO", "Ya existe un grupo llamado " + g.getNombre());
                }
            }
        }
    }

    /**
     * Cambia el nombre de un grupo y lo deja en la auditoría de la plataforma (antes y después).
     *
     * @param id     grupo
     * @param nombre nombre nuevo (se limpian los espacios de sobra)
     * @return el grupo con su nombre nuevo, con sus empresas, dueños y si tiene traslados (igual que en la lista)
     * @throws NoEncontradoException si el grupo no existe
     * @throws NegocioException      {@code GRUPO_DUPLICADO} si otro grupo ya se llama así (sin distinguir mayúsculas), también
     *                               cuando lo detecta la restricción única de la base
     */
    @Transactional
    public GrupoResponse renombrar(Long id, String nombre) {
        GrupoEmpresa grupo = grupoRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Grupo", id));
        String limpio = nombre.trim().replaceAll("\\s+", " ");
        if (grupoRepository.existsByNombreIgnoreCaseAndIdNot(limpio, id)) {
            throw new NegocioException("GRUPO_DUPLICADO", "Ya existe un grupo llamado " + limpio);
        }
        String antes = grupo.getNombre();
        grupo.setNombre(limpio);
        try {
            grupoRepository.save(grupo);
            grupoRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new NegocioException("GRUPO_DUPLICADO", "Ya existe un grupo llamado " + limpio);
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_RENOMBRAR, null, true,
                "grupo=" + id + "; nombre=" + antes + " -> " + limpio);
        return GrupoResponse.of(grupo, empresaRepository.findByGrupoIdOrderByIdAsc(id),
                usuarioGrupoRepository.findByGrupoIdOrderByIdAsc(id), trasladoRepository.existsByGrupoId(id));
    }

    /**
     * Elimina un grupo solo si está vacío: sin empresas, sin super administradores (activos o no) y sin traslados.
     *
     * @param id grupo
     * @throws NoEncontradoException si el grupo no existe
     * @throws NegocioException      {@code GRUPO_CON_DATOS} si tiene empresas, dueños o traslados (el mensaje dice cuál),
     *                               también cuando lo detecta una llave foránea de la base
     */
    @Transactional
    public void eliminar(Long id) {
        GrupoEmpresa grupo = grupoRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Grupo", id));
        if (!empresaRepository.findByGrupoIdOrderByIdAsc(id).isEmpty()) {
            throw new NegocioException("GRUPO_CON_DATOS", "El grupo " + grupo.getNombre()
                    + " todavía tiene empresas: sáquelas del grupo antes de eliminarlo");
        }
        if (!usuarioGrupoRepository.findByGrupoIdOrderByIdAsc(id).isEmpty()) {
            throw new NegocioException("GRUPO_CON_DATOS", "El grupo " + grupo.getNombre()
                    + " tiene dueños (super administradores), aunque estén desactivados");
        }
        if (trasladoRepository.existsByGrupoId(id)) {
            throw new NegocioException("GRUPO_CON_DATOS", "El grupo " + grupo.getNombre()
                    + " tiene traslados registrados y no se puede eliminar");
        }
        try {
            grupoRepository.delete(grupo);
            grupoRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new NegocioException("GRUPO_CON_DATOS", "El grupo " + grupo.getNombre()
                    + " tiene datos asociados y no se puede eliminar");
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_ELIMINAR, null, true,
                "grupo=" + id + "; nombre=" + grupo.getNombre());
    }

    /**
     * Asigna una empresa a un grupo, la cambia de grupo o la saca de él (con {@code null} pasa a un grupo propio nuevo, sin
     * dueños: una empresa nunca queda sin grupo, D74). Al entrar a un grupo, cada super administrador
     * activo queda vinculado con un usuario Dueño dentro de la empresa; al salir (o cambiar), esos usuarios se
     * desactivan y sus sesiones se cortan. Repetir la asignación al mismo grupo repara los vínculos que falten.
     *
     * @param empresaId empresa
     * @param grupoSolicitado grupo nuevo; {@code null} la saca de su grupo y la pasa a uno propio
     * @return la empresa y su grupo actual (con {@code null}, el grupo propio recién creado)
     * @throws NoEncontradoException si la empresa o el grupo no existen
     * @throws NegocioException      {@code TRASLADOS_EN_TRANSITO} si sale de su grupo con traslados en tránsito;
     *                               {@code CORREO_EN_USO_EMPRESA} si algún correo de super administrador ya lo usa otro
     *                               usuario de la empresa (no se cambia nada)
     */
    public AsignacionGrupoResponse asignarEmpresa(Long empresaId, Long grupoSolicitado) {
        Empresa empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() -> new NoEncontradoException("Empresa", empresaId));
        GrupoEmpresa nuevo = grupoSolicitado == null ? null : grupoRepository.findById(grupoSolicitado)
                .orElseThrow(() -> new NoEncontradoException("Grupo", grupoSolicitado));
        Long grupoId = grupoSolicitado;
        if (nuevo != null && !nuevo.isActivo()) {
            throw new NegocioException("GRUPO_INACTIVO", "El grupo " + nuevo.getNombre() + " está inactivo");
        }
        Long anterior = empresa.getGrupoId();
        if (anterior != null && !anterior.equals(grupoId) && trasladoRepository.hayEnTransito(empresaId)) {
            throw new NegocioException("TRASLADOS_EN_TRANSITO", "La empresa tiene traslados en tránsito como origen o destino: "
                    + "recíbalos o anúlelos antes de sacarla del grupo o pasarla a otro");
        }
        if (nuevo == null) {
            // "Quitar del grupo" (D74): la empresa nunca queda sin grupo; pasa a uno propio nuevo y sin dueños todavía
            nuevo = crearParaEmpresa(empresa.getNombreComercial());
            grupoId = nuevo.getId();
        }
        List<UsuarioGrupo> entrantes = usuarioGrupoRepository
                .findByGrupoIdOrderByIdAsc(nuevo.getId()).stream().filter(UsuarioGrupo::isActivo).toList();
        // todo o nada: primero se comprueba que ningún correo choque dentro de la empresa
        if (nuevo != null) {
            entrantes.forEach(u -> EmpresaContexto.como(empresaId,
                    () -> vinculoService.exigirCorreoLibre(u.getId(), empresaId, u.getCorreo())));
        }
        if (anterior != null && !anterior.equals(grupoId)) {
            usuarioGrupoRepository.findByGrupoIdOrderByIdAsc(anterior)
                    .forEach(u -> EmpresaContexto.como(empresaId, () -> vinculoService.desvincular(u.getId(), empresaId)));
        }
        empresa.setGrupoId(grupoId);
        empresaRepository.save(empresa);
        entrantes.forEach(u -> EmpresaContexto.como(empresaId,
                () -> vinculoService.vincular(u.getId(), empresaId, u.getNombre(), u.getCorreo())));
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_ASIGNAR_EMPRESA, empresaId, true,
                "grupoAnterior=" + anterior + "; grupoNuevo=" + grupoId);
        return new AsignacionGrupoResponse(empresaId, grupoId);
    }

    /**
     * Crea al super administrador de un grupo y lo vincula, con un usuario Dueño, dentro de cada empresa del grupo. Su
     * clave es la que escribe quien administra la plataforma; el segundo factor se configura en su primer ingreso. Si
     * algo falla a mitad de camino se deja desactivado y sin vínculos activos.
     *
     * @param grupoId grupo
     * @param req     nombre, correo y clave, con su confirmación
     * @return super administrador creado
     * @throws NoEncontradoException si el grupo no existe
     * @throws ParametroInvalidoException 400 {@code CONFIRMACION_NO_COINCIDE} si el correo o la clave escritos otra vez
     *                                    no coinciden (no se crea nada)
     * @throws NegocioException      {@code CORREO_DUPLICADO} si el correo ya está registrado como usuario o como dueño
     */
    public SuperAdminResponse crearSuperAdmin(Long grupoId, SuperAdminCrearRequest req) {
        GrupoEmpresa grupo = grupoRepository.findById(grupoId).orElseThrow(() -> new NoEncontradoException("Grupo", grupoId));
        DatosEmpresa.exigirConfirmacion(req.correo(), req.confirmarCorreo(), "confirmarCorreo", true);
        DatosEmpresa.exigirConfirmacion(req.password(), req.confirmarPassword(), "confirmarPassword", false);
        if (!grupo.isActivo()) {
            throw new NegocioException("GRUPO_INACTIVO", "El grupo " + grupo.getNombre() + " está inactivo");
        }
        return crearDueno(grupoId, req.nombre(), req.correo(), req.password());
    }

    /**
     * Crea la cuenta de dueño de un grupo y la vincula, con un usuario interno, dentro de cada empresa del grupo. Sin las
     * confirmaciones ni el mínimo del formulario (eso lo exige quien llama): lo reutilizan "Agregar dueño" y el alta de
     * empresa. El correo debe estar libre en todo el sistema ({@code usuario.correo_login} y {@code usuario_grupo.correo},
     * P2). Si vincular falla a mitad de camino, la cuenta queda desactivada y sin vínculos activos y se relanza el error.
     *
     * @param grupoId grupo (activo)
     * @param nombre  nombre de la persona
     * @param correo  correo de ingreso
     * @param clave   clave en claro (se guarda con hash; nunca se audita)
     * @return la cuenta creada
     * @throws NoEncontradoException si el grupo no existe
     * @throws NegocioException      {@code GRUPO_INACTIVO} si el grupo está inactivo; {@code CORREO_DUPLICADO} si el correo ya
     *                               está registrado como usuario o como dueño
     */
    public SuperAdminResponse crearDueno(Long grupoId, String nombre, String correo, String clave) {
        GrupoEmpresa grupo = grupoRepository.findById(grupoId).orElseThrow(() -> new NoEncontradoException("Grupo", grupoId));
        if (!grupo.isActivo()) {
            throw new NegocioException("GRUPO_INACTIVO", "El grupo " + grupo.getNombre() + " está inactivo");
        }
        String limpio = correo.trim().toLowerCase(Locale.ROOT);
        if (correoGlobal.enUso(limpio, null)) {
            throw new NegocioException("CORREO_DUPLICADO", "Ese correo ya está registrado");
        }
        List<Empresa> empresas = empresaRepository.findByGrupoIdOrderByIdAsc(grupoId);
        UsuarioGrupo u = new UsuarioGrupo();
        u.setGrupoId(grupoId);
        u.setNombre(nombre.trim());
        u.setCorreo(limpio);
        u.setHashPassword(passwordEncoder.encode(clave));
        UsuarioGrupo guardado = usuarioGrupoRepository.saveAndFlush(u);
        try {
            empresas.forEach(e -> EmpresaContexto.como(e.getId(),
                    () -> vinculoService.vincular(guardado.getId(), e.getId(), guardado.getNombre(), limpio)));
        } catch (RuntimeException ex) {
            log.error("Falló la creación del super administrador {} del grupo {}; se desactiva: {}", guardado.getId(),
                    grupoId, ex.getMessage(), ex);
            desactivar(guardado, empresas);
            auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_SUPER_ADMIN_CREAR, null, false,
                    "grupo=" + grupoId + "; correo=" + limpio + "; motivo=" + ex.getMessage());
            throw ex;
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_SUPER_ADMIN_CREAR, null, true,
                "grupo=" + grupoId + "; usuarioGrupo=" + guardado.getId() + "; correo=" + limpio + "; empresas="
                        + empresas.stream().map(Empresa::getId).toList());
        return SuperAdminResponse.of(guardado);
    }

    /**
     * Activa o desactiva a un super administrador. Al desactivarlo se cortan sus sesiones de grupo (sube su versión de
     * sesión) y se desactivan sus usuarios Dueño dentro de cada empresa, con sus sesiones. Al activarlo se vuelven a
     * activar o crear esos usuarios en las empresas actuales del grupo.
     *
     * @param grupoId grupo al que debe pertenecer
     * @param id      super administrador
     * @param activo  estado nuevo
     * @return super administrador con su estado actual
     * @throws NoEncontradoException si no existe o no es de ese grupo
     */
    public SuperAdminResponse cambiarEstado(Long grupoId, Long id, boolean activo) {
        UsuarioGrupo u = usuarioGrupoRepository.findById(id).filter(x -> x.getGrupoId().equals(grupoId))
                .orElseThrow(() -> new NoEncontradoException("Super administrador", id));
        List<Empresa> empresas = empresaRepository.findByGrupoIdOrderByIdAsc(grupoId);
        if (activo) {
            if (correoGlobal.enUsoPorUsuario(u.getCorreo())) {
                // desde que se creó la cuenta, alguien registró un usuario con ese correo: no se pueden entrar dos veces
                throw new NegocioException("CORREO_DUPLICADO", "Ese correo ya está registrado");
            }
            u.setActivo(true);
            u.setIntentosFallidos(0);
            u.setBloqueadoHasta(null);
            usuarioGrupoRepository.save(u);
            empresas.forEach(e -> EmpresaContexto.como(e.getId(),
                    () -> vinculoService.vincular(u.getId(), e.getId(), u.getNombre(), u.getCorreo())));
        } else {
            desactivar(u, empresas);
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_SUPER_ADMIN_ESTADO, null, true,
                "grupo=" + grupoId + "; usuarioGrupo=" + id + "; activo=" + activo);
        return SuperAdminResponse.of(u);
    }

    /**
     * Reinicia el segundo factor de un super administrador (perdió el teléfono): borra el secreto, de modo que en su
     * siguiente ingreso vuelve a configurarlo, y sube su versión de sesión para cortar las que tenga abiertas, tanto las
     * del grupo como las de empresa abiertas por el dueño al entrar o cambiar de sede (sin desactivar a sus usuarios vinculados).
     *
     * @param grupoId grupo al que debe pertenecer
     * @param id      super administrador
     * @return super administrador con su estado actual
     * @throws NoEncontradoException si no existe o no es de ese grupo
     */
    public SuperAdminResponse reiniciarMfa(Long grupoId, Long id) {
        UsuarioGrupo u = usuarioGrupoRepository.findById(id).filter(x -> x.getGrupoId().equals(grupoId))
                .orElseThrow(() -> new NoEncontradoException("Super administrador", id));
        u.setMfaSecreto(null);
        u.setMfaActivo(false);
        u.setMfaUltimoPaso(null);
        u.setVersionSesion(u.getVersionSesion() + 1);
        usuarioGrupoRepository.save(u);
        // también las sesiones de empresa abiertas por el dueño al entrar o cambiar de sede (sin desactivar al usuario vinculado)
        vinculoRepository.findByUsuarioGrupoId(u.getId()).stream().map(UsuarioGrupoEmpresa::getEmpresaId)
                .forEach(eid -> EmpresaContexto.como(eid, () -> vinculoService.cortarSesiones(u.getId(), eid)));
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_SUPER_ADMIN_REINICIAR_MFA, null, true,
                "grupo=" + grupoId + "; usuarioGrupo=" + id + "; correo=" + u.getCorreo());
        return SuperAdminResponse.of(u);
    }

    /**
     * Restablece la clave de un dueño desde la consola (spec 065, punto 19): guarda el hash, sube la versión de sesión,
     * levanta intentos y bloqueo y corta las sesiones de todas sus sedes. Con {@code reiniciarMfa} también borra su
     * segundo factor para que lo configure de nuevo en el siguiente ingreso. Nunca audita ni devuelve la clave.
     *
     * @param grupoId grupo al que debe pertenecer la cuenta
     * @param id      cuenta de dueño
     * @param req     clave nueva escrita dos veces y si se reinicia el segundo factor
     * @return la cuenta con su estado actual
     * @throws NoEncontradoException si no existe o no es de ese grupo
     * @throws ParametroInvalidoException 400 {@code CONFIRMACION_NO_COINCIDE} si las dos claves no coinciden
     */
    public SuperAdminResponse restablecerClave(Long grupoId, Long id, RestablecerDueno req) {
        UsuarioGrupo u = usuarioGrupoRepository.findById(id).filter(x -> x.getGrupoId().equals(grupoId))
                .orElseThrow(() -> new NoEncontradoException("Super administrador", id));
        DatosEmpresa.exigirConfirmacion(req.passwordNueva(), req.passwordConfirmacion(), "passwordConfirmacion", false);
        u.setHashPassword(passwordEncoder.encode(req.passwordNueva()));
        u.setVersionSesion(u.getVersionSesion() + 1);
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        if (req.reiniciarMfa()) {
            u.setMfaSecreto(null);
            u.setMfaActivo(false);
            u.setMfaUltimoPaso(null);
        }
        usuarioGrupoRepository.save(u);
        vinculoRepository.findByUsuarioGrupoId(u.getId()).stream().map(UsuarioGrupoEmpresa::getEmpresaId)
                .forEach(eid -> EmpresaContexto.como(eid, () -> vinculoService.cortarSesiones(u.getId(), eid)));
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.GRUPO_DUENO_CLAVE, null, true,
                "grupo=" + grupoId + "; usuarioGrupo=" + id + "; correo=" + u.getCorreo() + "; mfaReiniciado="
                        + req.reiniciarMfa());
        return SuperAdminResponse.of(u);
    }

    /**
     * Desactiva al super administrador, sube su versión de sesión y desactiva sus usuarios dentro de las empresas (todas
     * las que tengan vínculo, aunque ya no sean del grupo).
     *
     * @param u        super administrador
     * @param empresas empresas actuales del grupo
     */
    private void desactivar(UsuarioGrupo u, List<Empresa> empresas) {
        u.setActivo(false);
        u.setVersionSesion(u.getVersionSesion() + 1);
        usuarioGrupoRepository.save(u);
        List<Long> ids = new ArrayList<>(empresas.stream().map(Empresa::getId).toList());
        vinculoRepository.findByUsuarioGrupoId(u.getId()).stream().map(UsuarioGrupoEmpresa::getEmpresaId)
                .filter(id -> !ids.contains(id)).forEach(ids::add);
        ids.forEach(id -> EmpresaContexto.como(id, () -> vinculoService.desvincular(u.getId(), id)));
    }
}
