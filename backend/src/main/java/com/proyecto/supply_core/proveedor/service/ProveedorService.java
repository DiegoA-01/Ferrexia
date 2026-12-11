package com.proyecto.supply_core.proveedor.service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.service.DocumentosAbiertosService;
import com.proyecto.supply_core.common.util.Ordenamiento;
import com.proyecto.supply_core.catalogo.dto.CategoriaResponse;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.proveedor.dto.ActualizarProveedorRequest;
import com.proyecto.supply_core.proveedor.dto.MotivoRequest;
import com.proyecto.supply_core.proveedor.dto.ProveedorResponse;
import com.proyecto.supply_core.proveedor.dto.RegistroProveedorRequest;
import com.proyecto.supply_core.proveedor.dto.RegistroProveedorResponse;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.RolRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Autorregistro y aprobación de proveedores.
 * <p>Flujo: el proveedor se registra (PENDIENTE, usuario inactivo) → ADMIN_COMPRAS lo habilita
 * (usuarios activos) o lo rechaza con motivo. Un habilitado se puede suspender y volver a habilitar.
 * Cada cambio queda en la auditoría.</p>
 */
@Service
public class ProveedorService {

    private static final Logger log = LoggerFactory.getLogger(ProveedorService.class);
    /** Mensaje que ve el proveedor al terminar el registro. */
    static final String MENSAJE_REGISTRO =
            "Registro recibido. Podrá iniciar sesión cuando el área de compras apruebe su solicitud.";
    /** Campos por los que se puede ordenar el listado. */
    private static final Set<String> CAMPOS_ORDENABLES = Set.of("razonSocial", "nit", "estado", "creadoEn", "scoreActual");

    private final ProveedorRepository proveedorRepository;
    private final CategoriaProductoRepository categoriaRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;
    private final NotificacionService notificacionService;
    /** Revisa documentos abiertos antes de eliminar (spec 046); {@code null} en pruebas que no lo usan. */
    private final DocumentosAbiertosService documentosAbiertos;
    /** Corta las sesiones al eliminar (spec 046); {@code null} en pruebas que no lo usan. */
    private final com.proyecto.supply_core.security.service.SesionUsuarioService sesiones;

    /**
     * @param proveedorRepository acceso a proveedores
     * @param categoriaRepository acceso a categorías
     * @param usuarioRepository   acceso a usuarios (el usuario del portal)
     * @param rolRepository       acceso a roles (rol PROVEEDOR)
     * @param passwordEncoder     hash BCrypt
     * @param auditoriaService    registro de acciones sensibles
     * @param notificacionService aviso a ADMIN_COMPRAS de proveedores pendientes
     */
    public ProveedorService(ProveedorRepository proveedorRepository, CategoriaProductoRepository categoriaRepository,
            UsuarioRepository usuarioRepository, RolRepository rolRepository, PasswordEncoder passwordEncoder,
            AuditoriaService auditoriaService, NotificacionService notificacionService) {
        this(proveedorRepository, categoriaRepository, usuarioRepository, rolRepository, passwordEncoder,
                auditoriaService, notificacionService, null, null);
    }

    /**
     * @param proveedorRepository acceso a proveedores
     * @param categoriaRepository acceso a categorías
     * @param usuarioRepository   acceso a usuarios (el usuario del portal)
     * @param rolRepository       acceso a roles (rol PROVEEDOR)
     * @param passwordEncoder     hash BCrypt
     * @param auditoriaService    registro de acciones sensibles
     * @param notificacionService aviso a ADMIN_COMPRAS de proveedores pendientes
     * @param documentosAbiertos  documentos en curso que impiden eliminar un proveedor (spec 046)
     * @param sesiones            corta las sesiones de los usuarios del portal al eliminar al proveedor
     */
    @org.springframework.beans.factory.annotation.Autowired
    public ProveedorService(ProveedorRepository proveedorRepository, CategoriaProductoRepository categoriaRepository,
            UsuarioRepository usuarioRepository, RolRepository rolRepository, PasswordEncoder passwordEncoder,
            AuditoriaService auditoriaService, NotificacionService notificacionService,
            DocumentosAbiertosService documentosAbiertos,
            com.proyecto.supply_core.security.service.SesionUsuarioService sesiones) {
        this.sesiones = sesiones;
        this.documentosAbiertos = documentosAbiertos;
        this.proveedorRepository = proveedorRepository;
        this.categoriaRepository = categoriaRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditoriaService = auditoriaService;
        this.notificacionService = notificacionService;
    }

    /**
     * Alta interna y corta de un proveedor (spec 026): solo el nombre es obligatorio. Queda HABILITADO, revisado por
     * quien lo crea y sin usuario del portal (cotiza por otros medios o se le crea el acceso después). Si llegan
     * categorías se guardan de una vez, para que ya salga invitado a las RFQ de esas categorías.
     *
     * @param req nombre y, si se tienen, NIT, correo, teléfono y categorías
     * @return proveedor creado
     * @throws NegocioException {@code NIT_DUPLICADO} si otro proveedor de la empresa ya tiene ese NIT, o
     *                          {@code CATEGORIA_INVALIDA} si alguna categoría no existe o está inactiva
     */
    @Transactional
    public ProveedorResponse crearInterno(com.proyecto.supply_core.proveedor.dto.ProveedorNuevoRequest req) {
        String nit = textoOpcional(req.nit());
        if (nit != null && proveedorRepository.existsByNitIgnoreCase(nit)) {
            throw new NegocioException("NIT_DUPLICADO", "Ya existe un proveedor con el NIT " + nit);
        }
        Proveedor p = new Proveedor();
        p.setRazonSocial(req.razonSocial().trim());
        p.setNit(nit);
        p.setCorreoContacto(req.correo() == null || req.correo().isBlank() ? null : normalizarCorreo(req.correo()));
        p.setTelefono(textoOpcional(req.telefono()));
        if (req.categoriaIds() != null && !req.categoriaIds().isEmpty()) {
            p.setCategorias(resolverCategorias(req.categoriaIds()));
        }
        p.setEstado(EstadoProveedor.HABILITADO);
        p.setRevisadoPorUsuarioId(SesionActual.usuario().id());
        p.setRevisadoEn(LocalDateTime.now());
        Proveedor guardado = proveedorRepository.save(p);
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_REGISTRAR, EntidadAuditada.PROVEEDOR, guardado.getId(),
                "alta interna (spec 026): razonSocial=" + guardado.getRazonSocial() + "; nit=" + guardado.getNit()
                        + "; categorias=" + req.categoriaIds());
        return ProveedorResponse.of(guardado);
    }

    /**
     * Registra un proveedor desde el portal (ruta pública).
     * <p>El request ya llega validado: NIT y correo únicos, categorías activas, contraseña segura.
     * Si dos registros simultáneos usan el mismo NIT o correo, el UNIQUE de la BD responde 409.</p>
     *
     * @param req datos del proveedor y de su usuario del portal
     * @return id del proveedor y mensaje para mostrar
     */
    @Transactional
    public RegistroProveedorResponse registrar(RegistroProveedorRequest req) {
        Proveedor p = new Proveedor();
        p.setRazonSocial(req.razonSocial().trim());
        p.setNit(req.nit().trim());
        p.setCorreoContacto(normalizarCorreo(req.correo()));
        p.setTelefono(textoOpcional(req.telefono()));
        p.setDireccion(textoOpcional(req.direccion()));
        p.setCategorias(resolverCategorias(req.categoriaIds()));
        p.setEstado(EstadoProveedor.PENDIENTE);
        Proveedor guardado = proveedorRepository.save(p);

        Usuario u = new Usuario();
        u.setProveedorId(guardado.getId());
        u.setNombreCompleto(req.nombreContacto().trim());
        u.setCorreo(normalizarCorreo(req.correo()));
        u.setHashPassword(passwordEncoder.encode(req.password()));
        u.setActivo(false); // se activa al habilitar el proveedor
        u.getRoles().add(rolRepository.findByCodigo(Roles.PROVEEDOR)
                .orElseThrow(() -> new IllegalStateException("Falta el rol PROVEEDOR (V2)")));
        Usuario usuario = usuarioRepository.save(u);

        auditoriaService.exitoDe(usuario.getId(), AccionAuditoria.PROVEEDOR_REGISTRAR, EntidadAuditada.PROVEEDOR,
                guardado.getId(), "nit=" + guardado.getNit() + ", razonSocial=" + guardado.getRazonSocial());
        log.info("Proveedor {} registrado (NIT {}), pendiente de aprobación", guardado.getId(), guardado.getNit());
        notificacionService.notificarRol(Roles.ADMIN_COMPRAS, EventoNotificacion.PROVEEDOR_PENDIENTE,
                "Nuevo proveedor pendiente de aprobación: " + guardado.getRazonSocial() + " (NIT " + guardado.getNit() + ")");
        return new RegistroProveedorResponse(guardado.getId(), guardado.getEstado(), MENSAJE_REGISTRO);
    }

    /**
     * Categorías activas para el formulario de registro.
     *
     * @return categorías ordenadas por nombre
     */
    @Transactional(readOnly = true)
    public List<CategoriaResponse> categoriasDisponibles() {
        return categoriaRepository.findByActivoTrueOrderByNombreAsc().stream().map(CategoriaResponse::of).toList();
    }

    /**
     * Lista proveedores con filtros opcionales.
     *
     * @param texto    coincidencia en razón social o NIT
     * @param estado      estado
     * @param categoriaId categoría que puede cotizar
     * @param pageable    página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de proveedores
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<ProveedorResponse> buscar(String texto, EstadoProveedor estado, Long categoriaId,
            Pageable pageable) {
        return buscar(texto, estado, categoriaId, false, pageable);
    }

    /**
     * Lista proveedores con filtros opcionales; los eliminados (spec 046) quedan fuera salvo que se pidan.
     *
     * @param texto       coincidencia en razón social o NIT
     * @param estado      estado
     * @param categoriaId categoría que puede cotizar
     * @param eliminados  {@code true} lista solo los eliminados; {@code false} o vacío, solo los vigentes
     * @param pageable    página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de proveedores
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<ProveedorResponse> buscar(String texto, EstadoProveedor estado, Long categoriaId,
            Boolean eliminados, Pageable pageable) {
        String filtro = (texto == null || texto.isBlank()) ? null : texto.trim();
        return PageResponse.of(proveedorRepository.buscar(filtro, estado, categoriaId, Boolean.TRUE.equals(eliminados),
                Ordenamiento.validar(pageable, CAMPOS_ORDENABLES)), ProveedorResponse::of);
    }

    /**
     * Proveedores HABILITADOS de una categoría (para invitarlos a una RFQ en el paso 11).
     *
     * @param categoriaId categoría
     * @return proveedores ordenados por razón social (vacío si no hay)
     */
    @Transactional(readOnly = true)
    public List<Proveedor> habilitadosDeCategoria(Long categoriaId) {
        return proveedorRepository.findHabilitadosPorCategoria(categoriaId);
    }

    /**
     * ADMIN_COMPRAS edita contacto y categorías de cualquier proveedor.
     *
     * @param id  id del proveedor
     * @param req datos nuevos (ya validados)
     * @return proveedor actualizado
     * @throws NoEncontradoException si no existe
     */
    @Transactional
    public ProveedorResponse actualizar(Long id, ActualizarProveedorRequest req) {
        return aplicarCambios(buscarEntidad(id), req);
    }

    /**
     * El proveedor edita su propio contacto y categorías desde el portal.
     *
     * @param req datos nuevos (ya validados)
     * @return su proveedor actualizado
     * @throws AccesoDenegadoException si el usuario no pertenece a un proveedor
     */
    @Transactional
    public ProveedorResponse actualizarMio(ActualizarProveedorRequest req) {
        UsuarioAutenticado u = SesionActual.usuario();
        if (!u.esProveedor()) {
            throw new AccesoDenegadoException("Su usuario no pertenece a un proveedor");
        }
        return aplicarCambios(buscarEntidad(u.proveedorId()), req).sinDatosInternos();
    }

    /**
     * Detalle de un proveedor.
     *
     * @param id id del proveedor
     * @return proveedor
     * @throws NoEncontradoException si no existe
     */
    @Transactional(readOnly = true)
    public ProveedorResponse obtener(Long id) {
        return ProveedorResponse.of(buscarEntidad(id));
    }

    /**
     * Datos del proveedor del usuario logueado (portal).
     *
     * @return su propio proveedor
     * @throws AccesoDenegadoException si el usuario no pertenece a un proveedor
     */
    @Transactional(readOnly = true)
    public ProveedorResponse miProveedor() {
        UsuarioAutenticado u = SesionActual.usuario();
        if (!u.esProveedor()) {
            throw new AccesoDenegadoException("Su usuario no pertenece a un proveedor");
        }
        return obtener(u.proveedorId()).sinDatosInternos();
    }

    /**
     * Habilita un proveedor PENDIENTE o SUSPENDIDO y activa sus usuarios del portal.
     *
     * @param id id del proveedor
     * @return proveedor habilitado
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si el estado actual no permite habilitarlo
     */
    @Transactional
    public ProveedorResponse habilitar(Long id) {
        Proveedor p = cambiarEstado(id, EstadoProveedor.HABILITADO, null);
        usuarioRepository.findByProveedorId(id).forEach(u -> u.setActivo(true));
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_HABILITAR, EntidadAuditada.PROVEEDOR, id, "nit=" + p.getNit());
        return ProveedorResponse.of(p);
    }

    /**
     * Rechaza un proveedor PENDIENTE; sus usuarios siguen inactivos.
     *
     * @param id  id del proveedor
     * @param req motivo obligatorio
     * @return proveedor rechazado
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si no está PENDIENTE
     */
    @Transactional
    public ProveedorResponse rechazar(Long id, MotivoRequest req) {
        Proveedor p = cambiarEstado(id, EstadoProveedor.RECHAZADO, req.motivo().trim());
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_RECHAZAR, EntidadAuditada.PROVEEDOR, id,
                "nit=" + p.getNit() + "; motivo=" + p.getMotivoEstado());
        return ProveedorResponse.of(p);
    }

    /**
     * Suspende un proveedor HABILITADO y desactiva sus usuarios del portal.
     *
     * @param id  id del proveedor
     * @param req motivo obligatorio
     * @return proveedor suspendido
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si no está HABILITADO
     */
    @Transactional
    public ProveedorResponse suspender(Long id, MotivoRequest req) {
        Proveedor p = cambiarEstado(id, EstadoProveedor.SUSPENDIDO, req.motivo().trim());
        usuarioRepository.findByProveedorId(id).forEach(u -> u.setActivo(false));
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_SUSPENDER, EntidadAuditada.PROVEEDOR, id,
                "nit=" + p.getNit() + "; motivo=" + p.getMotivoEstado());
        return ProveedorResponse.of(p);
    }

    /**
     * Elimina un proveedor de forma lógica (D28): no se puede invitar ni comprarle, desaparece de listas y su
     * historial (órdenes, facturas, evaluaciones) se conserva. Sus usuarios del portal quedan inactivos, sin sesiones, y el estado no
     * cambia.
     *
     * @param id id del proveedor
     * @return proveedor eliminado
     * @throws NoEncontradoException si no existe en la empresa
     * @throws NegocioException      {@code PROVEEDOR_YA_ELIMINADO} o {@code PROVEEDOR_CON_DOCUMENTOS_ABIERTOS} (órdenes
     *                               por recibir, RFQ, solicitudes, contratos o facturas por pagar)
     */
    @Transactional
    public ProveedorResponse eliminar(Long id) {
        Proveedor p = buscarEntidad(id);
        if (p.estaEliminado()) {
            throw new NegocioException("PROVEEDOR_YA_ELIMINADO", "El proveedor " + p.getRazonSocial() + " ya está eliminado");
        }
        List<String> abiertos = documentosAbiertos.deProveedor(id);
        if (!abiertos.isEmpty()) {
            throw new NegocioException("PROVEEDOR_CON_DOCUMENTOS_ABIERTOS", "No se puede eliminar al proveedor "
                    + p.getRazonSocial() + ": tiene documentos abiertos (" + DocumentosAbiertosService.resumir(abiertos)
                    + ")");
        }
        p.setEliminadoEn(LocalDateTime.now().withNano(0));
        p.setEliminadoPor(usuarioRepository.getReferenceById(SesionActual.usuario().id()));
        usuarioRepository.findByProveedorId(id).forEach(u -> {
            u.setActivo(false);
            if (sesiones != null) {
                sesiones.revocarSesiones(u);
            }
        });
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_ELIMINAR, EntidadAuditada.PROVEEDOR, id,
                "nit=" + p.getNit() + ", razonSocial=" + p.getRazonSocial() + ", estado=" + p.getEstado());
        return ProveedorResponse.of(p);
    }

    /**
     * Restaura un proveedor eliminado. Si está HABILITADO, sus usuarios del portal vuelven a estar activos.
     *
     * @param id id del proveedor
     * @return proveedor restaurado
     * @throws NoEncontradoException si no existe en la empresa
     * @throws NegocioException      {@code PROVEEDOR_NO_ELIMINADO} o {@code NIT_EN_USO} si otro proveedor vigente ya
     *                               tomó su NIT
     */
    @Transactional
    public ProveedorResponse restaurar(Long id) {
        Proveedor p = buscarEntidad(id);
        if (!p.estaEliminado()) {
            throw new NegocioException("PROVEEDOR_NO_ELIMINADO", "El proveedor " + p.getRazonSocial() + " no está eliminado");
        }
        if (p.getNit() != null && proveedorRepository.existsByNitIgnoreCaseAndIdNot(p.getNit(), id)) {
            throw new NegocioException("NIT_EN_USO", "No se puede restaurar: otro proveedor ya usa el NIT " + p.getNit());
        }
        p.setEliminadoEn(null);
        p.setEliminadoPor(null);
        if (p.getEstado() == EstadoProveedor.HABILITADO) {
            usuarioRepository.findByProveedorId(id).forEach(u -> u.setActivo(true));
        }
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_RESTAURAR, EntidadAuditada.PROVEEDOR, id,
                "nit=" + p.getNit() + ", razonSocial=" + p.getRazonSocial() + ", estado=" + p.getEstado());
        return ProveedorResponse.of(p);
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Un proveedor eliminado no se edita ni cambia de estado: se restaura.
     *
     * @param p proveedor
     * @throws NegocioException {@code PROVEEDOR_ELIMINADO} si está eliminado
     */
    private static void exigirNoEliminado(Proveedor p) {
        if (p.estaEliminado()) {
            throw new NegocioException("PROVEEDOR_ELIMINADO", "El proveedor " + p.getRazonSocial()
                    + " está eliminado: restáuralo para volver a usarlo");
        }
    }

    /**
     * Copia los datos editables y audita qué cambió (razón social y NIT no se tocan).
     *
     * @param p   proveedor con categorías cargadas
     * @param req datos nuevos
     * @return proveedor actualizado
     */
    private ProveedorResponse aplicarCambios(Proveedor p, ActualizarProveedorRequest req) {
        exigirNoEliminado(p);
        p.setCorreoContacto(req.correoContacto() == null || req.correoContacto().isBlank()
                ? null : normalizarCorreo(req.correoContacto()));
        p.setTelefono(textoOpcional(req.telefono()));
        p.setDireccion(textoOpcional(req.direccion()));
        p.getCategorias().clear();
        p.getCategorias().addAll(resolverCategorias(req.categoriaIds()));
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_EDITAR, EntidadAuditada.PROVEEDOR, p.getId(),
                "nit=" + p.getNit() + "; categorias=" + req.categoriaIds());
        return ProveedorResponse.of(p);
    }

    /**
     * Aplica una transición de estado validándola y registra quién y cuándo revisó.
     *
     * @param id      id del proveedor
     * @param destino nuevo estado
     * @param motivo  motivo (obligatorio para RECHAZADO y SUSPENDIDO; {@code null} al habilitar)
     * @return proveedor actualizado
     * @throws NegocioException si la transición no es válida
     */
    private Proveedor cambiarEstado(Long id, EstadoProveedor destino, String motivo) {
        Proveedor p = buscarEntidad(id);
        exigirNoEliminado(p);
        if (!p.getEstado().puedePasarA(destino)) {
            throw new NegocioException("TRANSICION_INVALIDA",
                    "Un proveedor " + p.getEstado() + " no puede pasar a " + destino);
        }
        p.setEstado(destino);
        p.setMotivoEstado(motivo);
        p.setRevisadoPorUsuarioId(SesionActual.usuario().id());
        p.setRevisadoEn(LocalDateTime.now());
        return p;
    }

    /**
     * Busca la entidad con sus categorías.
     *
     * @param id id del proveedor
     * @return entidad
     * @throws NoEncontradoException si no existe
     */
    private Proveedor buscarEntidad(Long id) {
        return proveedorRepository.findWithCategoriasById(id)
                .orElseThrow(() -> new NoEncontradoException("Proveedor", id));
    }

    /**
     * Convierte ids a entidades. {@code @CategoriasActivas} ya garantizó que existen y están activas.
     *
     * @param ids ids de categoría
     * @return categorías
     * @throws NegocioException si alguna no sirve (solo si se llamó al Service sin {@code @Valid})
     */
    private Set<CategoriaProducto> resolverCategorias(Set<Long> ids) {
        Set<CategoriaProducto> categorias = new HashSet<>(categoriaRepository.findByIdInAndActivoTrue(ids));
        if (categorias.size() != ids.size()) {
            throw new NegocioException("CATEGORIA_INVALIDA", "Hay categorías inexistentes o inactivas en " + ids);
        }
        return categorias;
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

    /**
     * Convierte texto vacío en {@code null} para no guardar cadenas en blanco.
     *
     * @param texto texto recibido
     * @return texto sin espacios extremos o {@code null}
     */
    private static String textoOpcional(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
