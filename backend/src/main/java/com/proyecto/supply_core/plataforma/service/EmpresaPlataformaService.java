package com.proyecto.supply_core.plataforma.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.GrupoPlataformaService;
import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests;
import com.proyecto.supply_core.plataforma.dto.EmpresaCrearRequest;
import com.proyecto.supply_core.plataforma.dto.EmpresaDetalleResponse;
import com.proyecto.supply_core.plataforma.dto.EmpresaPlataformaResponse;
import com.proyecto.supply_core.plataforma.entity.EmpresaModulo;
import com.proyecto.supply_core.plataforma.entity.Modulo;
import com.proyecto.supply_core.plataforma.entity.Plan;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.EmpresaModuloRepository;
import com.proyecto.supply_core.plataforma.repository.ModuloRepository;
import com.proyecto.supply_core.plataforma.repository.PlanRepository;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.repository.RefreshTokenRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;
import com.proyecto.supply_core.usuario.service.CorreoGlobal;
import com.proyecto.supply_core.usuario.service.UsuarioService;

/**
 * Lo que el dueño de la plataforma hace con las empresas clientes: darlas de alta con su administrador, cambiarles el
 * plan, darles o quitarles módulos aparte del plan y cambiar el estado de su suscripción.
 * <p>Trabaja solo con empresa, suscripción, plan y módulos: nunca lee ni escribe datos de negocio de una empresa
 * (el único dato de empresa que crea es su administrador inicial, y lo hace dentro del contexto de esa empresa). Cada
 * acción queda en la auditoría global y limpia lo que el interceptor recuerda de la empresa.</p>
 * <p>Estados: la plataforma puede pasar una suscripción a ACTIVA, MOROSA, SUSPENDIDA o CANCELADA siguiendo
 * {@link EstadoSuscripcion#puedePasarA}; MOROSA, SUSPENDIDA y CANCELADA piden motivo. Al suspender o cancelar se
 * revocan las sesiones renovables de la empresa.</p>
 */
@Service
public class EmpresaPlataformaService {

    private static final Logger log = LoggerFactory.getLogger(EmpresaPlataformaService.class);
    private static final Set<EstadoSuscripcion> ESTADOS_QUE_PIDEN_MOTIVO = Set.of(EstadoSuscripcion.MOROSA,
            EstadoSuscripcion.SUSPENDIDA, EstadoSuscripcion.CANCELADA);

    private final EmpresaRepository empresaRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PlanRepository planRepository;
    private final ModuloRepository moduloRepository;
    private final EmpresaModuloRepository empresaModuloRepository;
    private final EmpresaAltaService altaService;
    private final AccesoEmpresaService accesoEmpresa;
    private final PlataformaAuditoriaService auditoria;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UsuarioRepository usuarioRepository;
    private final CorreoGlobal correoGlobal;
    private final GrupoEmpresaRepository grupoRepository;
    private final UsuarioGrupoRepository usuarioGrupoRepository;
    private final UsuarioService usuarioService;
    private final GrupoPlataformaService grupoService;
    private final Clock reloj;

    /**
     * @param empresaRepository       empresas
     * @param suscripcionRepository   suscripciones
     * @param planRepository          planes
     * @param moduloRepository        catálogo de módulos
     * @param empresaModuloRepository excepciones de módulo
     * @param altaService             pasos transaccionales del alta
     * @param accesoEmpresa           memoria de acceso que se limpia al cambiar algo
     * @param auditoria               auditoría global
     * @param refreshTokenRepository  sesiones renovables que se revocan al suspender
     * @param usuarioRepository       solo para mostrar quién administra cada empresa (nombre y correo)
     * @param correoGlobal            revisa que el correo del administrador no lo use otra empresa (spec 037)
     * @param grupoRepository         grupos (el detalle muestra el grupo y sus sedes, spec 060)
     * @param usuarioGrupoRepository  super administradores del grupo
     * @param usuarioService         restablece la clave del administrador dentro de su empresa (spec 060)
     * @param grupoService           grupo propio y cuenta del dueño de cada alta (spec 065)
     */
    @Autowired
    public EmpresaPlataformaService(EmpresaRepository empresaRepository, SuscripcionRepository suscripcionRepository,
            PlanRepository planRepository, ModuloRepository moduloRepository,
            EmpresaModuloRepository empresaModuloRepository, EmpresaAltaService altaService,
            AccesoEmpresaService accesoEmpresa, PlataformaAuditoriaService auditoria,
            RefreshTokenRepository refreshTokenRepository, UsuarioRepository usuarioRepository,
            CorreoGlobal correoGlobal, GrupoEmpresaRepository grupoRepository,
            UsuarioGrupoRepository usuarioGrupoRepository, UsuarioService usuarioService,
            GrupoPlataformaService grupoService) {
        this(empresaRepository, suscripcionRepository, planRepository, moduloRepository, empresaModuloRepository,
                altaService, accesoEmpresa, auditoria, refreshTokenRepository, usuarioRepository, correoGlobal,
                grupoRepository, usuarioGrupoRepository, usuarioService, grupoService, Clock.systemDefaultZone());
    }

    /**
     * Igual que el constructor público, con el reloj a la vista para las pruebas.
     *
     * @param empresaRepository       empresas
     * @param suscripcionRepository   suscripciones
     * @param planRepository          planes
     * @param moduloRepository        catálogo de módulos
     * @param empresaModuloRepository excepciones de módulo
     * @param altaService             pasos transaccionales del alta
     * @param accesoEmpresa           memoria de acceso que se limpia al cambiar algo
     * @param auditoria               auditoría global
     * @param refreshTokenRepository  sesiones renovables que se revocan al suspender
     * @param usuarioRepository       quién administra cada empresa
     * @param correoGlobal            correo único en todo el sistema
     * @param grupoRepository         grupos
     * @param usuarioGrupoRepository  super administradores del grupo
     * @param usuarioService         restablecer la clave de un administrador
     * @param grupoService           grupo propio y cuenta del dueño de cada alta (spec 065)
     * @param reloj                   reloj para "hoy" (inicio del periodo)
     */
    EmpresaPlataformaService(EmpresaRepository empresaRepository, SuscripcionRepository suscripcionRepository,
            PlanRepository planRepository, ModuloRepository moduloRepository,
            EmpresaModuloRepository empresaModuloRepository, EmpresaAltaService altaService,
            AccesoEmpresaService accesoEmpresa, PlataformaAuditoriaService auditoria,
            RefreshTokenRepository refreshTokenRepository, UsuarioRepository usuarioRepository,
            CorreoGlobal correoGlobal, GrupoEmpresaRepository grupoRepository,
            UsuarioGrupoRepository usuarioGrupoRepository, UsuarioService usuarioService,
            GrupoPlataformaService grupoService, Clock reloj) {
        this.grupoService = grupoService;
        this.usuarioService = usuarioService;
        this.grupoRepository = grupoRepository;
        this.usuarioGrupoRepository = usuarioGrupoRepository;
        this.reloj = reloj;
        this.correoGlobal = correoGlobal;
        this.usuarioRepository = usuarioRepository;
        this.empresaRepository = empresaRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.planRepository = planRepository;
        this.moduloRepository = moduloRepository;
        this.empresaModuloRepository = empresaModuloRepository;
        this.altaService = altaService;
        this.accesoEmpresa = accesoEmpresa;
        this.auditoria = auditoria;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    /**
     * Lista las empresas con su plan y estado, la más nueva primero.
     *
     * @return empresas
     */
    @Transactional(readOnly = true)
    public List<EmpresaPlataformaResponse> listar() {
        Map<Long, Empresa> empresas = empresaRepository.findAll().stream()
                .collect(Collectors.toMap(Empresa::getId, Function.identity()));
        return suscripcionRepository.findAllByOrderByEmpresaIdDesc().stream()
                .filter(s -> empresas.containsKey(s.getEmpresaId()))
                .map(s -> EmpresaPlataformaResponse.of(empresas.get(s.getEmpresaId()), s, LocalDate.now(reloj))).toList();
    }

    /**
     * Detalle de una empresa con la situación de cada módulo.
     *
     * @param id empresa
     * @return empresa y módulos
     * @throws NoEncontradoException si no existe o no tiene suscripción
     */
    @Transactional(readOnly = true)
    public EmpresaDetalleResponse obtener(Long id) {
        return detalle(empresa(id), suscripcion(id));
    }

    /**
     * Con qué empresas puede repetirse el NIT de un alta (spec 060, D54): la empresa de origen y las de su grupo.
     *
     * @param grupoId  grupo del cliente ({@code null} si todavía no tiene)
     * @param origenId empresa de origen de la sede nueva
     */
    public record NitCompartido(Long grupoId, Long origenId) {
    }

    /**
     * Da de alta una empresa cliente con su dueño (spec 065): crea el grupo propio de la empresa, la empresa con su
     * suscripción y su sede principal, y la cuenta del dueño vinculada a ella. Todo se valida antes de escribir. Si falla
     * antes de que la empresa quede en su grupo se deshace todo (empresa, suscripción, módulos y grupo vacío); si falla
     * después (cuenta del dueño o vínculo) la empresa queda en su grupo y la pantalla Grupos la repara.
     *
     * @param req datos del alta ({@code admin*} son los del dueño)
     * @return empresa creada con su situación de módulos
     * @throws ParametroInvalidoException 400 si el correo o la clave de confirmación no coinciden, el subdominio es
     *                                    reservado o el inicio del periodo queda fuera de rango
     * @throws NegocioException           si el NIT, el subdominio, el código o el correo ya existen, el plan no existe o
     *                                    no está activo, o el estado inicial no es PRUEBA ni ACTIVA
     */
    public EmpresaDetalleResponse crear(EmpresaCrearRequest req) {
        DatosEmpresa.exigirConfirmacion(req.adminCorreo(), req.adminCorreoConfirmacion(), "adminCorreo", true);
        DatosEmpresa.exigirConfirmacion(req.adminPassword(), req.adminPasswordConfirmacion(), "adminPassword", false);
        Base base = validarBase(req, null);
        if (correoGlobal.enUso(req.adminCorreo(), null)) {
            throw new NegocioException("CORREO_DUPLICADO", "Ese correo ya está registrado");
        }
        GrupoEmpresa grupo = grupoService.crearParaEmpresa(req.nombreComercial());
        Empresa empresa;
        try {
            empresa = construirBase(req, base);
        } catch (RuntimeException e) {
            borrarGrupoVacio(grupo.getId());
            throw e;
        }
        String correoDueno = req.adminCorreo().trim().toLowerCase(java.util.Locale.ROOT);
        try {
            grupoService.asignarEmpresa(empresa.getId(), grupo.getId());
            grupoService.crearDueno(grupo.getId(), req.adminNombre(), req.adminCorreo(), req.adminPassword());
        } catch (RuntimeException e) {
            log.error("El alta de la empresa {} quedó sin dueño: {}; se repara desde Grupos", empresa.getId(),
                    e.getMessage(), e);
            auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_CREAR, empresa.getId(), true,
                    descripcionDelAlta(base, empresa, "grupo=" + grupo.getId() + "; dueno=" + correoDueno
                            + "; falló: dueño; reparar en Grupos"));
            throw e;
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_CREAR, empresa.getId(), true,
                descripcionDelAlta(base, empresa, "grupo=" + grupo.getId() + "; dueno=" + correoDueno));
        return obtener(empresa.getId());
    }

    /**
     * Alta de la empresa de una sede nueva (spec 060, spec 065): la empresa con su suscripción y su sede principal, sin
     * dueño ni grupo (de eso se encarga quien agrega la sede). El NIT puede repetirse con el de las empresas del grupo.
     * Todo se valida antes de escribir.
     *
     * @param req alta interna de la sede (sin campos de administrador)
     * @param nit con qué empresas puede repetirse el NIT
     * @return empresa creada con su situación de módulos
     * @throws ParametroInvalidoException 400 si el subdominio es reservado o el inicio queda fuera de rango
     * @throws NegocioException           409 {@code NIT_DUPLICADO}, {@code SUBDOMINIO_DUPLICADO}, {@code CODIGO_DUPLICADO},
     *                                    plan o estado inválidos
     */
    public EmpresaDetalleResponse crearSede(EmpresaCrearRequest req, NitCompartido nit) {
        Base base = validarBase(req, nit);
        Empresa empresa = construirBase(req, base);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_CREAR, empresa.getId(), true,
                descripcionDelAlta(base, empresa, "sede sin dueño propio"));
        return obtener(empresa.getId());
    }

    /**
     * Lo ya validado de un alta, listo para escribir.
     *
     * @param plan      plan guardado como dato
     * @param apagados  módulos que no se habilitan
     * @param estado    estado inicial de la suscripción
     * @param subdominio subdominio normalizado ({@code null} = sin subdominio)
     * @param inicio    inicio del periodo
     * @param dias      días de prueba ({@code null} si empieza ACTIVA)
     * @param nit       NIT sin espacios
     */
    private record Base(Plan plan, Set<String> apagados, EstadoSuscripcion estado, String subdominio, LocalDate inicio,
            Integer dias, String nit) {
    }

    /**
     * Valida todo lo que no depende del dueño antes de escribir nada: plan, módulos, estado, subdominio, inicio y NIT.
     *
     * @param req datos del alta
     * @param nit con qué empresas puede repetirse el NIT; {@code null} = con ninguna (alta normal)
     * @return lo validado
     */
    private Base validarBase(EmpresaCrearRequest req, NitCompartido nit) {
        Plan plan = planDelAlta(req.planCodigo());
        Set<String> apagados = apagados(req.modulos());
        EstadoSuscripcion estado = req.estadoInicial() == null ? EstadoSuscripcion.PRUEBA : req.estadoInicial();
        if (estado != EstadoSuscripcion.PRUEBA && estado != EstadoSuscripcion.ACTIVA) {
            throw new NegocioException("ESTADO_INICIAL_INVALIDO", "Una empresa nueva empieza en PRUEBA o ACTIVA");
        }
        String subdominio = DatosEmpresa.normalizarSubdominio(req.subdominio());
        DatosEmpresa.exigirSubdominioPermitido(subdominio);
        if (subdominio != null && empresaRepository.existsBySubdominio(subdominio)) {
            throw new NegocioException("SUBDOMINIO_DUPLICADO", "El subdominio " + subdominio + " ya está en uso");
        }
        LocalDate hoy = LocalDate.now(reloj);
        LocalDate inicio = req.inicioPeriodo() == null ? hoy : req.inicioPeriodo();
        DatosEmpresa.exigirInicioRazonable(inicio, hoy);
        Integer dias = estado == EstadoSuscripcion.PRUEBA
                ? (req.diasPrueba() == null ? DIAS_PRUEBA_POR_DEFECTO : req.diasPrueba()) : null;
        String nitLimpio = req.nit().trim();
        List<Empresa> conEseNit = EmpresaContexto.sinEmpresa(() -> empresaRepository.findByNitIgnoreCase(nitLimpio));
        boolean permitido = nit == null ? DatosEmpresa.nitPermitido(conEseNit, null, null)
                : DatosEmpresa.nitPermitido(conEseNit, nit.grupoId(), nit.origenId());
        if (!permitido) {
            throw new NegocioException("NIT_DUPLICADO", nit == null ? "Ya existe una empresa con el NIT " + nitLimpio
                    : "Otra empresa fuera del grupo ya usa el NIT " + nitLimpio);
        }
        return new Base(plan, apagados, estado, subdominio, inicio, dias, nitLimpio);
    }

    /**
     * Crea la empresa con su suscripción, apaga los módulos no elegidos y siembra lo básico (sin ningún usuario). Si algo
     * falla después de crear la empresa, deshace lo hecho (módulos, empresa y suscripción), audita el fallo y relanza.
     *
     * @param req  datos del alta
     * @param base lo ya validado
     * @return empresa creada, todavía sin grupo
     */
    private Empresa construirBase(EmpresaCrearRequest req, Base base) {
        Empresa empresa;
        try {
            empresa = crearConCodigo(req, base.plan(), base.estado(), base.subdominio(), base.inicio(), base.dias());
        } catch (DataIntegrityViolationException e) {
            if (base.subdominio() != null && empresaRepository.existsBySubdominio(base.subdominio())) {
                throw new NegocioException("SUBDOMINIO_DUPLICADO", "El subdominio " + base.subdominio() + " ya está en uso");
            }
            throw e;
        }
        try {
            apagar(empresa.getId(), base.apagados());
            EmpresaContexto.como(empresa.getId(), () -> altaService.sembrarEmpresa(req.direccionPrincipal()));
        } catch (RuntimeException e) {
            log.error("Falló el alta de la empresa {}: {}; se deshace", empresa.getId(), e.getMessage(), e);
            empresaModuloRepository.findByEmpresaId(empresa.getId()).forEach(empresaModuloRepository::delete);
            altaService.deshacer(empresa.getId());
            auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_CREAR, null, false,
                    "nit=" + base.nit() + "; motivo=" + e.getMessage());
            throw e;
        }
        return empresa;
    }

    /**
     * Borra el grupo vacío que se creó para un alta que falló antes de dejar la empresa en él. Si no se puede, lo deja
     * dicho en el log y no tapa el error original.
     *
     * @param grupoId grupo recién creado
     */
    private void borrarGrupoVacio(Long grupoId) {
        try {
            grupoService.eliminar(grupoId);
        } catch (RuntimeException e) {
            log.error("No se pudo borrar el grupo vacío {} de un alta fallida: {}", grupoId, e.getMessage(), e);
        }
    }

    /**
     * Texto de auditoría de un alta.
     *
     * @param base    lo validado
     * @param empresa empresa creada
     * @param extra   datos propios de este camino (grupo, dueño)
     * @return detalle sin claves
     */
    private static String descripcionDelAlta(Base base, Empresa empresa, String extra) {
        return "nit=" + base.nit() + "; codigo=" + empresa.getCodigoPublico() + "; estado=" + base.estado() + "; apagados="
                + new java.util.TreeSet<>(base.apagados()) + "; " + extra + "; subdominio=" + base.subdominio()
                + "; inicio=" + base.inicio() + "; diasPrueba=" + base.dias();
    }

    /** Días de prueba cuando el alta no dice cuántos. */
    static final int DIAS_PRUEBA_POR_DEFECTO = 15;

    /** Plan que se guarda cuando el alta no dice ninguno (spec 024: el plan ya no decide los módulos). */
    static final String PLAN_POR_DEFECTO = "EMPRESARIAL";

    /**
     * @param planCodigo plan escrito en el alta ({@code null} o vacío = {@value #PLAN_POR_DEFECTO})
     * @return plan activo que se guarda como dato
     * @throws NegocioException si el plan escrito no existe o no está activo
     */
    private Plan planDelAlta(String planCodigo) {
        if (planCodigo == null || planCodigo.isBlank()) {
            return planRepository.findByCodigoIgnoreCase(PLAN_POR_DEFECTO).filter(Plan::isActivo)
                    .or(() -> planRepository.findAllByOrderByCodigoAsc().stream().filter(Plan::isActivo).findFirst())
                    .orElseThrow(() -> new IllegalStateException("No hay ningún plan activo para guardar en la suscripción"));
        }
        return planRepository.findByCodigoIgnoreCase(planCodigo.trim()).filter(Plan::isActivo)
                .orElseThrow(() -> new NegocioException("PLAN_INVALIDO",
                        "El plan " + planCodigo + " no existe o no está activo"));
    }

    /**
     * @param habilitados módulos que se eligieron en el alta ({@code null} = todos)
     * @return los módulos del catálogo que quedan apagados
     * @throws NegocioException si se eligió un módulo que no existe o ninguno
     */
    private Set<String> apagados(List<String> habilitados) {
        Set<String> catalogo = moduloRepository.findAllByOrderByCodigoAsc().stream().map(Modulo::getCodigo)
                .collect(Collectors.toCollection(java.util.TreeSet::new));
        if (habilitados == null) {
            return Set.of();
        }
        Set<String> elegidos = habilitados.stream().filter(m -> m != null && !m.isBlank())
                .map(m -> m.trim().toUpperCase()).collect(Collectors.toSet());
        for (String m : elegidos) {
            if (!catalogo.contains(m)) {
                throw new NegocioException("MODULO_INEXISTENTE", "El módulo " + m + " no existe");
            }
        }
        if (elegidos.isEmpty()) {
            throw new NegocioException("SIN_MODULOS", "Habilite al menos un módulo para la empresa");
        }
        catalogo.removeAll(elegidos);
        return catalogo;
    }

    /**
     * @param empresaId empresa nueva
     * @param apagados  módulos que no se le habilitan
     */
    private void apagar(Long empresaId, Set<String> apagados) {
        for (String m : apagados) {
            EmpresaModulo fila = new EmpresaModulo();
            fila.setEmpresaId(empresaId);
            fila.setModuloCodigo(m);
            fila.setHabilitado(false);
            empresaModuloRepository.save(fila);
        }
        if (!apagados.isEmpty()) {
            empresaModuloRepository.flush();
        }
    }

    /**
     * Crea la empresa con su código de ingreso (spec 020). Si el dueño de la plataforma escribió uno, se respeta y debe
     * estar libre. Si no, se genera desde la razón social ({@link GeneradorCodigoEmpresa}) y, si ya existe, se le
     * agrega {@code -2}, {@code -3}… Si dos altas llegan a la vez con el mismo código generado, el índice único de la
     * base rechaza la segunda y se intenta una vez más con el siguiente libre.
     *
     * @param req    datos del alta
     * @param plan   plan asignado
     * @param estado estado inicial
     * @param subdominio subdominio normalizado
     * @param inicio inicio del periodo
     * @param dias días de prueba (solo PRUEBA)
     * @return empresa creada
     * @throws NegocioException si el código escrito ya existe o no se encuentra uno libre
     */
    private Empresa crearConCodigo(EmpresaCrearRequest req, Plan plan, EstadoSuscripcion estado, String subdominio,
            LocalDate inicio, Integer dias) {
        boolean escrito = req.codigoPublico() != null && !req.codigoPublico().isBlank();
        if (escrito) {
            String codigo = EmpresaAltaService.normalizarCodigo(req.codigoPublico());
            if (codigoOcupado(codigo)) {
                throw new NegocioException("CODIGO_DUPLICADO", "Ya existe una empresa con el código " + codigo);
            }
            return altaService.crearEmpresa(req, codigo, plan, estado, subdominio, inicio, dias);
        }
        try {
            return altaService.crearEmpresa(req, codigoLibre(req.razonSocial()), plan, estado, subdominio, inicio,
                    dias);
        } catch (DataIntegrityViolationException e) {
            log.warn("El código generado para {} se ocupó al mismo tiempo; se intenta con el siguiente", req.razonSocial());
            return altaService.crearEmpresa(req, codigoLibre(req.razonSocial()), plan, estado, subdominio, inicio,
                    dias);
        }
    }

    /**
     * @param razonSocial nombre legal de la empresa nueva
     * @return el primer código libre: el base o el base con {@code -2}, {@code -3}…
     * @throws NegocioException si no hay uno libre entre los primeros {@value #INTENTOS_CODIGO}
     */
    private String codigoLibre(String razonSocial) {
        String base = GeneradorCodigoEmpresa.base(razonSocial);
        for (int n = 1; n <= INTENTOS_CODIGO; n++) {
            String candidato = n == 1 ? base : GeneradorCodigoEmpresa.conNumero(base, n);
            if (!codigoOcupado(candidato)) {
                return candidato;
            }
        }
        throw new NegocioException("CODIGO_DUPLICADO", "No se encontró un código libre para " + razonSocial
                + ": escríbalo a mano");
    }

    /**
     * @param codigo código de ingreso
     * @return {@code true} si otra empresa ya lo usa (sin distinguir mayúsculas)
     */
    private boolean codigoOcupado(String codigo) {
        return EmpresaContexto.sinEmpresa(() -> empresaRepository.idPorCodigoPublico(codigo)).isPresent();
    }

    /** Cuántos códigos con número se prueban antes de pedir que se escriba a mano. */
    private static final int INTENTOS_CODIGO = 50;

    /**
     * Cambia el plan de una empresa.
     *
     * @param id         empresa
     * @param planCodigo plan nuevo
     * @return empresa con su situación de módulos
     * @throws NegocioException      si el plan no existe o no está activo
     * @throws NoEncontradoException si la empresa no existe
     */
    @Transactional
    public EmpresaDetalleResponse cambiarPlan(Long id, String planCodigo) {
        Suscripcion s = suscripcionBloqueada(id);
        Plan plan = planRepository.findByCodigoIgnoreCase(planCodigo.trim()).filter(Plan::isActivo)
                .orElseThrow(() -> new NegocioException("PLAN_INVALIDO",
                        "El plan " + planCodigo + " no existe o no está activo"));
        String antes = s.getPlan().getCodigo();
        s.setPlan(plan);
        s.setActualizadaEn(LocalDateTime.now());
        accesoEmpresa.invalidar(id);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_CAMBIAR_PLAN, id, true,
                "plan " + antes + " -> " + plan.getCodigo());
        return detalle(empresa(id), s);
    }

    /**
     * Prende o apaga un módulo de una empresa (spec 024: sin planes, solo se guardan los apagados).
     *
     * @param id           empresa
     * @param moduloCodigo módulo
     * @param habilitado   {@code false} lo apaga; {@code true} o {@code null} lo prende
     * @return empresa con su situación de módulos
     * @throws NegocioException      si el módulo no existe
     * @throws NoEncontradoException si la empresa no existe
     */
    @Transactional
    public EmpresaDetalleResponse excepcionDeModulo(Long id, String moduloCodigo, Boolean habilitado) {
        Suscripcion s = suscripcionBloqueada(id);
        String codigo = moduloCodigo.trim().toUpperCase();
        if (!moduloRepository.existsById(codigo)) {
            throw new NegocioException("MODULO_INEXISTENTE", "El módulo " + moduloCodigo + " no existe");
        }
        var existente = empresaModuloRepository.findByEmpresaIdAndModuloCodigo(id, codigo);
        boolean apagar = Boolean.FALSE.equals(habilitado);
        if (!apagar) {
            existente.ifPresent(empresaModuloRepository::delete);
        } else if (existente.isPresent()) {
            existente.get().setHabilitado(false);
        } else {
            EmpresaModulo nueva = new EmpresaModulo();
            nueva.setEmpresaId(id);
            nueva.setModuloCodigo(codigo);
            nueva.setHabilitado(false);
            empresaModuloRepository.save(nueva);
        }
        empresaModuloRepository.flush();
        accesoEmpresa.invalidar(id);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_MODULO, id, true,
                "modulo=" + codigo + "; " + (apagar ? "apagado" : "habilitado"));
        return detalle(empresa(id), s);
    }

    /**
     * Cambia el estado de la suscripción (suspender, reactivar, marcar morosa o cancelar).
     *
     * @param id     empresa
     * @param estado estado nuevo
     * @param motivo motivo (obligatorio para MOROSA, SUSPENDIDA y CANCELADA)
     * @return empresa con su situación de módulos
     * @throws ParametroInvalidoException si falta el motivo
     * @throws NegocioException           si la transición no está permitida, o 409 {@code SUSCRIPCION_VENCIDA} al
     *                                    reactivar una vencida sin pago ni vencimiento nuevo
     * @throws NoEncontradoException      si la empresa no existe
     */
    @Transactional
    public EmpresaDetalleResponse cambiarEstado(Long id, EstadoSuscripcion estado, String motivo) {
        Suscripcion s = suscripcionBloqueada(id);
        String texto = motivo == null || motivo.isBlank() ? null : motivo.trim();
        if (ESTADOS_QUE_PIDEN_MOTIVO.contains(estado) && texto == null) {
            throw new ParametroInvalidoException("motivo: es obligatorio para pasar a " + estado);
        }
        if (!s.getEstado().puedePasarA(estado)) {
            throw new NegocioException("TRANSICION_INVALIDA",
                    "Una suscripción " + s.getEstado() + " no puede pasar a " + estado);
        }
        if (estado == EstadoSuscripcion.ACTIVA && s.getVenceEn() != null && !s.getVenceEn().isAfter(LocalDate.now(reloj))) {
            throw new NegocioException("SUSCRIPCION_VENCIDA",
                    "La suscripción está vencida: registre un pago o fije un vencimiento antes de reactivarla");
        }
        EstadoSuscripcion antes = s.getEstado();
        s.setEstado(estado);
        s.setMotivoEstado(texto);
        s.setSuspensionAutomatica(false);
        s.setActualizadaEn(LocalDateTime.now());
        if (!estado.permiteAcceso()) {
            refreshTokenRepository.revocarDeEmpresa(id, LocalDateTime.now());
        }
        accesoEmpresa.invalidar(id);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_ESTADO, id, true,
                antes + " -> " + estado + (texto == null ? "" : "; motivo=" + texto));
        return detalle(empresa(id), s);
    }

    /**
     * Edita los datos de una empresa (spec 060). El NIT solo puede repetirse con empresas del mismo grupo; el
     * subdominio es único y no puede ser reservado. La auditoría global guarda solo lo que cambió, con el antes y el
     * después. No cambia el acceso ni corta sesiones.
     *
     * @param id  empresa
     * @param req datos nuevos
     * @return empresa con su situación de módulos
     * @throws NoEncontradoException      si la empresa no existe
     * @throws ParametroInvalidoException 400 {@code SUBDOMINIO_RESERVADO}
     * @throws NegocioException           409 {@code NIT_DUPLICADO} o {@code SUBDOMINIO_DUPLICADO}
     */
    @Transactional
    public EmpresaDetalleResponse editar(Long id, EmpresaCambiosRequests.EditarEmpresa req) {
        Suscripcion s = suscripcionBloqueada(id);
        Empresa e = empresa(id);
        String nit = req.nit().trim();
        if (!nit.equalsIgnoreCase(e.getNit())) {
            List<Empresa> conEseNit = EmpresaContexto.sinEmpresa(() -> empresaRepository.findByNitIgnoreCase(nit));
            if (!DatosEmpresa.nitPermitido(conEseNit, e.getGrupoId(), id)) {
                throw new NegocioException("NIT_DUPLICADO", "Otra empresa fuera del grupo ya usa el NIT " + nit);
            }
        }
        String subdominio = DatosEmpresa.normalizarSubdominio(req.subdominio());
        DatosEmpresa.exigirSubdominioPermitido(subdominio);
        if (subdominio != null && empresaRepository.existsBySubdominioAndIdNot(subdominio, id)) {
            throw new NegocioException("SUBDOMINIO_DUPLICADO", "El subdominio " + subdominio + " ya está en uso");
        }
        String emergencia = req.correoEmergencia() == null || req.correoEmergencia().isBlank() ? null
                : req.correoEmergencia().trim();
        List<String> cambios = new java.util.ArrayList<>();
        cambio(cambios, "nombreComercial", e.getNombreComercial(), req.nombreComercial().trim());
        cambio(cambios, "razonSocial", e.getRazonSocial(), req.razonSocial().trim());
        cambio(cambios, "nit", e.getNit(), nit);
        String correoEmpresa = req.correoEmpresa() == null || req.correoEmpresa().isBlank() ? null : req.correoEmpresa().trim();
        cambio(cambios, "correoEmpresa", e.getCorreoEmpresa(), correoEmpresa);
        cambio(cambios, "telefonoAdmin", e.getTelefonoAdmin(), req.telefonoAdmin().trim());
        cambio(cambios, "correoEmergencia", e.getCorreoEmergencia(), emergencia);
        cambio(cambios, "subdominio", e.getSubdominio(), subdominio);
        cambio(cambios, "direccionPrincipal", e.getDireccionPrincipal(), req.direccionPrincipal().trim());
        e.setNombreComercial(req.nombreComercial().trim());
        e.setRazonSocial(req.razonSocial().trim());
        e.setNit(nit);
        e.setCorreoEmpresa(correoEmpresa);
        e.setTelefonoAdmin(req.telefonoAdmin().trim());
        e.setCorreoEmergencia(emergencia);
        e.setSubdominio(subdominio);
        e.setDireccionPrincipal(req.direccionPrincipal().trim());
        try {
            empresaRepository.saveAndFlush(e);
        } catch (DataIntegrityViolationException ex) {
            if (subdominio != null && empresaRepository.existsBySubdominioAndIdNot(subdominio, id)) {
                throw new NegocioException("SUBDOMINIO_DUPLICADO", "El subdominio " + subdominio + " ya está en uso");
            }
            throw ex;
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_EDITAR, id, true,
                cambios.isEmpty() ? "sin cambios" : String.join("; ", cambios));
        return detalle(e, s);
    }

    /**
     * Agrega a la lista un cambio "campo: antes -> después" si el valor es distinto.
     *
     * @param cambios lista que se va armando
     * @param campo   nombre del campo
     * @param antes   valor actual
     * @param despues valor nuevo
     */
    private static void cambio(List<String> cambios, String campo, String antes, String despues) {
        if (!java.util.Objects.equals(antes, despues)) {
            cambios.add(campo + ": " + antes + " -> " + despues);
        }
    }

    /**
     * Ajusta los días o el inicio de la prueba mientras la empresa está en PRUEBA (spec 060). Java recalcula el día en
     * que termina (inicio + días).
     *
     * @param id  empresa
     * @param req inicio y días nuevos
     * @return empresa con su situación de módulos
     * @throws NoEncontradoException      si la empresa no existe
     * @throws NegocioException           409 {@code NO_ESTA_EN_PRUEBA} si la suscripción no está en PRUEBA
     * @throws ParametroInvalidoException 400 {@code INICIO_FUERA_DE_RANGO}
     */
    @Transactional
    public EmpresaDetalleResponse ajustarPrueba(Long id, EmpresaCambiosRequests.AjustarPrueba req) {
        Suscripcion s = suscripcionBloqueada(id);
        if (s.getEstado() != EstadoSuscripcion.PRUEBA) {
            throw new NegocioException("NO_ESTA_EN_PRUEBA", "Solo se ajusta la prueba de una empresa en PRUEBA");
        }
        DatosEmpresa.exigirInicioRazonable(req.inicioPeriodo(), LocalDate.now(reloj));
        String antes = "inicio=" + s.getInicioPeriodo() + ", dias=" + s.getDiasPrueba() + ", vence=" + s.getVenceEn();
        s.setInicioPeriodo(req.inicioPeriodo());
        s.setDiasPrueba(req.diasPrueba());
        s.setVenceEn(DatosEmpresa.finPrueba(req.inicioPeriodo(), req.diasPrueba()));
        s.setActualizadaEn(LocalDateTime.now());
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_PRUEBA, id, true,
                antes + " -> inicio=" + s.getInicioPeriodo() + ", dias=" + s.getDiasPrueba() + ", vence="
                        + s.getVenceEn());
        return detalle(empresa(id), s);
    }

    /**
     * Restablece la contraseña de un administrador de la empresa (spec 060). La clave nueva se escribe dos veces y
     * debe ser fuerte; se cortan las sesiones del administrador y, si se pide, se reinicia su segundo factor. Nada de
     * esto muestra la clave: la auditoría global solo guarda el correo y si se reinició el MFA.
     *
     * @param id  empresa
     * @param req correo del administrador, clave nueva y su confirmación
     * @throws NoEncontradoException      404 si la empresa no existe o el correo no es de un administrador de ella
     * @throws ParametroInvalidoException 400 {@code CONFIRMACION_NO_COINCIDE} o clave no fuerte
     * @throws NegocioException           409 {@code USUARIO_DE_GRUPO} si es el usuario interno de un super
     *                                    administrador
     */
    public void restablecerAdmin(Long id, EmpresaCambiosRequests.RestablecerAdmin req) {
        empresa(id);
        DatosEmpresa.exigirConfirmacion(req.passwordNueva(), req.passwordConfirmacion(), "passwordNueva", false);
        String correo = req.correo().trim().toLowerCase(java.util.Locale.ROOT);
        try {
            EmpresaContexto.como(id,
                    () -> usuarioService.restablecerPorPlataforma(correo, req.passwordNueva(), req.reiniciarMfa()));
        } catch (RuntimeException e) {
            auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_ADMIN_CLAVE, id, false,
                    "admin=" + correo + "; motivo=" + e.getClass().getSimpleName());
            throw e;
        }
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.EMPRESA_ADMIN_CLAVE, id, true,
                "admin=" + correo + "; mfaReiniciado=" + req.reiniciarMfa());
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Busca la empresa.
     *
     * @param id empresa
     * @return empresa
     * @throws NoEncontradoException si no existe
     */
    private Empresa empresa(Long id) {
        return empresaRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Empresa", id));
    }

    /**
     * Busca la suscripción de la empresa.
     *
     * @param id empresa
     * @return suscripción
     * @throws NoEncontradoException si no existe
     */
    private Suscripcion suscripcion(Long id) {
        empresa(id);
        return suscripcionRepository.findByEmpresaId(id)
                .orElseThrow(() -> new NoEncontradoException("Suscripción de la empresa", id));
    }

    /**
     * Busca la suscripción de la empresa y la bloquea para escribir (así un pago recibido o el proceso diario
     * concurrentes no se pisan). Las lecturas usan {@link #suscripcion(Long)}.
     *
     * @param id empresa
     * @return suscripción bloqueada
     * @throws NoEncontradoException si no existe
     */
    private Suscripcion suscripcionBloqueada(Long id) {
        empresa(id);
        return suscripcionRepository.bloquearPorEmpresa(id)
                .orElseThrow(() -> new NoEncontradoException("Suscripción de la empresa", id));
    }

    /**
     * Arma el detalle con la situación de cada módulo del catálogo.
     *
     * @param e empresa
     * @param s suscripción
     * @return detalle
     */
    private EmpresaDetalleResponse detalle(Empresa e, Suscripcion s) {
        // Spec 024: sin planes. Cada módulo está habilitado salvo que la plataforma lo haya apagado.
        Set<String> apagados = empresaModuloRepository.findByEmpresaId(e.getId()).stream()
                .filter(x -> !x.isHabilitado()).map(EmpresaModulo::getModuloCodigo).collect(Collectors.toSet());
        List<EmpresaDetalleResponse.ModuloEmpresa> modulos = moduloRepository.findAllByOrderByCodigoAsc().stream()
                .map((Modulo m) -> {
                    boolean apagado = apagados.contains(m.getCodigo());
                    return new EmpresaDetalleResponse.ModuloEmpresa(m.getCodigo(), m.getNombre(), true,
                            apagado ? Boolean.FALSE : null, !apagado);
                }).toList();
        List<EmpresaDetalleResponse.Administrador> administradores = usuarioRepository.administradorDe(e.getId()).stream()
                .map(a -> new EmpresaDetalleResponse.Administrador(a.getNombre(), a.getCorreo())).toList();
        return new EmpresaDetalleResponse(EmpresaPlataformaResponse.of(e, s, LocalDate.now(reloj)), modulos,
                administradores.isEmpty() ? null : administradores.get(0), administradores, grupoDe(e));
    }

    /**
     * Grupo de la empresa con sus sedes (las empresas del grupo) y sus dueños (activos o no).
     * Son tablas de la plataforma (spec 035): no se leen datos de negocio.
     *
     * @param e empresa
     * @return grupo con sus sedes, o {@code null} si la empresa no tiene grupo
     */
    private EmpresaDetalleResponse.GrupoDeEmpresa grupoDe(Empresa e) {
        if (e.getGrupoId() == null) {
            return null;
        }
        GrupoEmpresa grupo = grupoRepository.findById(e.getGrupoId()).orElse(null);
        if (grupo == null) {
            return null;
        }
        List<EmpresaDetalleResponse.SedeDelGrupo> sedes = empresaRepository.findByGrupoIdOrderByIdAsc(grupo.getId()).stream()
                .map(x -> new EmpresaDetalleResponse.SedeDelGrupo(x.getId(), x.getNombreComercial(), x.getNit(),
                        suscripcionRepository.findByEmpresaId(x.getId()).map(Suscripcion::getEstado).orElse(null)))
                .toList();
        List<EmpresaDetalleResponse.DuenoResumen> duenos = usuarioGrupoRepository.findByGrupoIdOrderByIdAsc(grupo.getId())
                .stream().map(d -> new EmpresaDetalleResponse.DuenoResumen(d.getId(), d.getNombre(), d.getCorreo(), d.isActivo()))
                .toList();
        return new EmpresaDetalleResponse.GrupoDeEmpresa(grupo.getId(), grupo.getNombre(), duenos, sedes);
    }
}
