package com.proyecto.supply_core.pedido.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.util.ConsecutivoGenerator;
import com.proyecto.supply_core.common.util.Ordenamiento;
import com.proyecto.supply_core.compra.solicitud.repository.SolicitudCompraRepository;
import com.proyecto.supply_core.empresa.repository.SedeRepository;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.pedido.dto.GestionPedidoRequest;
import com.proyecto.supply_core.pedido.dto.LineaPedidoInternoRequest;
import com.proyecto.supply_core.pedido.dto.LineaPedidoInternoResponse;
import com.proyecto.supply_core.pedido.dto.PedidoInternoRequest;
import com.proyecto.supply_core.pedido.dto.PedidoInternoResponse;
import com.proyecto.supply_core.pedido.entity.PedidoInterno;
import com.proyecto.supply_core.pedido.entity.PedidoInternoLinea;
import com.proyecto.supply_core.pedido.enums.EstadoPedidoInterno;
import com.proyecto.supply_core.pedido.repository.PedidoInternoRepository;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Pedidos internos ("Necesito este producto"). Cualquier usuario interno pide; solo compras ve todos los pedidos y
 * responde. El proveedor nunca se entera: la decisión de cotizar, trasladar o comprar es de compras.
 */
@Service
public class PedidoInternoService {

    /** Campos por los que se puede ordenar el listado. */
    private static final Set<String> CAMPOS_ORDENABLES = Set.of("creadoEn", "estado");

    private final PedidoInternoRepository pedidoRepository;
    private final ProductoRepository productoRepository;
    private final SedeRepository sedeRepository;
    private final UsuarioRepository usuarioRepository;
    private final ConsecutivoGenerator consecutivos;
    private final NotificacionService notificacionService;
    private final AuditoriaService auditoriaService;
    private final SolicitudCompraRepository solicitudRepository;

    /**
     * @param pedidoRepository    pedidos
     * @param productoRepository  productos de la empresa
     * @param sedeRepository      sedes de la empresa
     * @param usuarioRepository   nombres de quien pide y de quien responde
     * @param consecutivos        numeración PED-000001
     * @param notificacionService avisos a compras y a quien pidió
     * @param auditoriaService    registro de pedidos y respuestas
     * @param solicitudRepository solicitudes ligadas a los pedidos (consecutivo)
     */
    public PedidoInternoService(PedidoInternoRepository pedidoRepository, ProductoRepository productoRepository,
            SedeRepository sedeRepository, UsuarioRepository usuarioRepository, ConsecutivoGenerator consecutivos,
            NotificacionService notificacionService, AuditoriaService auditoriaService,
            SolicitudCompraRepository solicitudRepository) {
        this.solicitudRepository = solicitudRepository;
        this.pedidoRepository = pedidoRepository;
        this.productoRepository = productoRepository;
        this.sedeRepository = sedeRepository;
        this.usuarioRepository = usuarioRepository;
        this.consecutivos = consecutivos;
        this.notificacionService = notificacionService;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Crea el pedido y avisa a compras (comprador y jefe de compras).
     *
     * @param req qué hace falta (una o varias líneas)
     * @return pedido PENDIENTE
     * @throws NoEncontradoException si algún producto o la sede no son de la empresa
     */
    @Transactional
    public PedidoInternoResponse crear(PedidoInternoRequest req) {
        UsuarioAutenticado sesion = SesionActual.usuario();
        PedidoInterno p = new PedidoInterno();
        int orden = 0;
        for (LineaPedidoInternoRequest l : req.lineas()) {
            PedidoInternoLinea linea = new PedidoInternoLinea();
            linea.setPedido(p);
            if (l.productoId() != null) {
                var producto = productoRepository.findById(l.productoId())
                        .orElseThrow(() -> new NoEncontradoException("Producto no encontrado"));
                if (producto.estaEliminado()) {
                    throw new NegocioException("PRODUCTO_ELIMINADO", "El producto " + producto.getCodigo()
                            + " está eliminado y no se puede pedir");
                }
                linea.setProducto(producto);
            }
            linea.setDescripcion(limpio(l.descripcion()));
            linea.setCantidad(l.cantidad());
            linea.setOrden(orden++);
            p.getLineas().add(linea);
        }
        if (req.sedeId() != null) {
            p.setSede(sedeRepository.findById(req.sedeId())
                    .orElseThrow(() -> new NoEncontradoException("Sede no encontrada")));
        }
        p.setConsecutivo(consecutivos.siguiente(ConsecutivoGenerator.PEDIDO_INTERNO));
        p.setUsuarioId(sesion.id());
        p.setNota(limpio(req.nota()));
        PedidoInterno guardado = pedidoRepository.save(p);

        String mensaje = sesion.nombre() + " necesita " + que(guardado)
                + (guardado.getSede() == null ? "" : " en " + guardado.getSede().getNombre())
                + (guardado.getNota() == null ? "" : ": " + guardado.getNota()) + " (" + guardado.getConsecutivo() + ")";
        notificacionService.notificarRol(Roles.COMPRADOR, EventoNotificacion.PEDIDO_INTERNO, mensaje);
        notificacionService.notificarRol(Roles.ADMIN_COMPRAS, EventoNotificacion.PEDIDO_INTERNO, mensaje);
        auditoriaService.exito(AccionAuditoria.PEDIDO_INTERNO_CREAR, EntidadAuditada.PEDIDO_INTERNO, guardado.getId(),
                guardado.getConsecutivo() + "; " + que(guardado));
        return respuesta(guardado, nombres(Set.of(guardado.getUsuarioId())), Map.of());
    }

    /**
     * Pedidos de la empresa. Compras, auditoría y el administrador ven todos (o solo los suyos si lo piden); los demás
     * ven solo los suyos.
     *
     * @param soloMios {@code true} para ver solo los propios
     * @param estado   filtro por estado, opcional
     * @param pageable página
     * @return página de pedidos
     */
    @Transactional(readOnly = true)
    public PageResponse<PedidoInternoResponse> listar(boolean soloMios, EstadoPedidoInterno estado, Pageable pageable) {
        UsuarioAutenticado sesion = SesionActual.usuario();
        boolean veTodo = sesion.tienePermiso(Permisos.PEDIDO_INTERNO_VER_TODOS);
        Long usuario = soloMios || !veTodo ? sesion.id() : null;
        Page<PedidoInterno> pagina = pedidoRepository.buscar(usuario, estado,
                Ordenamiento.validar(pageable, CAMPOS_ORDENABLES));
        Set<Long> ids = new HashSet<>();
        pagina.getContent().forEach(p -> {
            ids.add(p.getUsuarioId());
            if (p.getAtendidoPorUsuarioId() != null) {
                ids.add(p.getAtendidoPorUsuarioId());
            }
        });
        Map<Long, String> nombres = nombres(ids);
        Map<Long, String> solicitudes = consecutivosDeSolicitudes(pagina.getContent());
        return PageResponse.of(pagina, p -> respuesta(p, nombres, solicitudes));
    }

    /**
     * Compras toma, atiende o descarta un pedido y le avisa a quien lo pidió.
     *
     * @param id  pedido
     * @param req nuevo estado y respuesta
     * @return pedido actualizado
     * @throws NoEncontradoException si no es de la empresa
     * @throws NegocioException      si ya estaba cerrado, se pide volver a PENDIENTE o se descarta sin explicar
     */
    @Transactional
    public PedidoInternoResponse gestionar(Long id, GestionPedidoRequest req) {
        PedidoInterno p = pedidoRepository.findById(id)
                .orElseThrow(() -> new NoEncontradoException("Pedido no encontrado"));
        if (p.getEstado().cerrado()) {
            throw new NegocioException("PEDIDO_CERRADO", "El pedido " + p.getConsecutivo() + " ya está "
                    + p.getEstado().name().toLowerCase());
        }
        if (req.estado() == EstadoPedidoInterno.PENDIENTE) {
            throw new NegocioException("ESTADO_INVALIDO", "Un pedido no vuelve a pendiente");
        }
        String respuesta = limpio(req.respuesta());
        if (req.estado() == EstadoPedidoInterno.DESCARTADO && respuesta == null) {
            throw new NegocioException("RESPUESTA_REQUERIDA", "Explica por qué no se hará el pedido");
        }
        UsuarioAutenticado sesion = SesionActual.usuario();
        p.setEstado(req.estado());
        if (respuesta != null) {
            p.setRespuesta(respuesta);
        }
        p.setAtendidoPorUsuarioId(sesion.id());
        p.setAtendidoEn(LocalDateTime.now());
        String estado = switch (req.estado()) {
            case EN_GESTION -> "está en gestión";
            case ATENDIDO -> "fue atendido";
            default -> "no se hará";
        };
        if (!p.getUsuarioId().equals(sesion.id())) {
            notificacionService.notificar(p.getUsuarioId(), EventoNotificacion.PEDIDO_INTERNO_RESPONDIDO,
                    "Tu pedido " + p.getConsecutivo() + " (" + que(p) + ") " + estado
                            + (respuesta == null ? "" : ": " + respuesta));
        }
        auditoriaService.exito(AccionAuditoria.PEDIDO_INTERNO_GESTIONAR, EntidadAuditada.PEDIDO_INTERNO, id,
                p.getConsecutivo() + "; estado=" + req.estado());
        return respuesta(p, nombres(Set.copyOf(java.util.List.of(p.getUsuarioId(), sesion.id()))),
                consecutivosDeSolicitudes(java.util.List.of(p)));
    }

    /**
     * Resume qué hace falta: la primera línea y, si hay más, cuántas faltan.
     *
     * @param p pedido
     * @return "5 UND de CAB-012 - Cable", la descripción libre, o "5 UND de CAB-012 - Cable y 2 más"
     */
    static String que(PedidoInterno p) {
        List<PedidoInternoLinea> lineas = p.getLineas();
        if (lineas.isEmpty()) {
            return "(sin líneas)";
        }
        String primera = queLinea(lineas.get(0));
        return lineas.size() == 1 ? primera : primera + " y " + (lineas.size() - 1) + " más";
    }

    /**
     * @param l línea del pedido
     * @return "5 UND de CAB-012 - Cable" o la descripción libre (con su cantidad si la trae)
     */
    static String queLinea(PedidoInternoLinea l) {
        Producto pr = l.getProducto();
        String cantidad = l.getCantidad() == null ? ""
                : l.getCantidad().stripTrailingZeros().toPlainString()
                        + (pr == null ? "" : " " + pr.getUnidadMedida().getCodigo()) + " de ";
        return cantidad + (pr != null ? pr.getCodigo() + " - " + pr.getNombre() : l.getDescripcion());
    }

    /**
     * @param texto texto escrito
     * @return el texto sin espacios de más, o {@code null} si quedó vacío
     */
    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    /**
     * @param ids usuarios
     * @return nombre de cada usuario de la empresa
     */
    private Map<Long, String> nombres(Set<Long> ids) {
        Map<Long, String> nombres = new HashMap<>();
        usuarioRepository.findAllById(ids).forEach(u -> nombres.put(u.getId(), u.getNombreCompleto()));
        return nombres;
    }

    /**
     * Consecutivos de las solicitudes ligadas a los pedidos (spec 038).
     *
     * @param pedidos pedidos de la página
     * @return consecutivo de cada solicitud ligada, por id de solicitud
     */
    private Map<Long, String> consecutivosDeSolicitudes(java.util.Collection<PedidoInterno> pedidos) {
        Set<Long> ids = new HashSet<>();
        pedidos.forEach(p -> {
            if (p.getSolicitudCompraId() != null) {
                ids.add(p.getSolicitudCompraId());
            }
        });
        Map<Long, String> consecutivos = new HashMap<>();
        if (!ids.isEmpty()) {
            solicitudRepository.findAllById(ids).forEach(s -> consecutivos.put(s.getId(), s.getConsecutivo()));
        }
        return consecutivos;
    }

    /**
     * Cierra los pedidos ligados a la solicitud cuando su orden quedó recibida por completo (spec 038): los que estaban
     * EN_GESTION pasan a ATENDIDO con la respuesta de la recepción, atendidos por quien recibe, con aviso a quien
     * pidió y auditoría. Los pedidos en otro estado no se tocan.
     *
     * @param solicitudId      solicitud de la que salió la orden
     * @param consecutivoOrden consecutivo de la orden recibida
     */
    @Transactional
    public void cerrarPorRecepcion(Long solicitudId, String consecutivoOrden) {
        UsuarioAutenticado sesion = SesionActual.usuario();
        String texto = "Llegó con la recepción de la orden " + consecutivoOrden;
        for (PedidoInterno p : pedidoRepository.findBySolicitudCompraIdAndEstadoIn(solicitudId,
                java.util.List.of(EstadoPedidoInterno.EN_GESTION))) {
            p.setEstado(EstadoPedidoInterno.ATENDIDO);
            p.setRespuesta(texto);
            p.setAtendidoPorUsuarioId(sesion.id());
            p.setAtendidoEn(LocalDateTime.now());
            avisarAQuienPidio(p, sesion.id(), "Tu pedido " + p.getConsecutivo() + " (" + que(p) + ") fue atendido: " + texto);
            auditoriaService.exito(AccionAuditoria.PEDIDO_INTERNO_SOLICITUD, EntidadAuditada.PEDIDO_INTERNO, p.getId(),
                    p.getConsecutivo() + "; cierre por recepción de " + consecutivoOrden + "; solicitud=" + solicitudId);
        }
    }

    /**
     * Devuelve a PENDIENTE los pedidos abiertos ligados a una solicitud que se rechazó o canceló (spec 038): se
     * desligan, la respuesta cuenta qué pasó, se avisa a quien pidió y queda en auditoría.
     *
     * @param solicitudId         solicitud rechazada o cancelada
     * @param consecutivoSolicitud su consecutivo (SOL-000001)
     * @param razon               {@code rechazada} o {@code cancelada}
     * @param motivo              motivo de la decisión, o {@code null} si no hay
     */
    @Transactional
    public void liberarPorSolicitud(Long solicitudId, String consecutivoSolicitud, String razon, String motivo) {
        UsuarioAutenticado sesion = SesionActual.usuario();
        String limpio = limpio(motivo);
        String texto = "La solicitud " + consecutivoSolicitud + " fue " + razon + (limpio == null ? "" : ": " + limpio);
        if (texto.length() > 500) {
            texto = texto.substring(0, 497) + "...";
        }
        for (PedidoInterno p : pedidoRepository.findBySolicitudCompraIdAndEstadoIn(solicitudId,
                java.util.List.of(EstadoPedidoInterno.PENDIENTE, EstadoPedidoInterno.EN_GESTION))) {
            p.setEstado(EstadoPedidoInterno.PENDIENTE);
            p.setSolicitudCompraId(null);
            p.setRespuesta(texto);
            avisarAQuienPidio(p, sesion.id(), "Tu pedido " + p.getConsecutivo() + " (" + que(p)
                    + ") volvió a pendiente. " + texto);
            auditoriaService.exito(AccionAuditoria.PEDIDO_INTERNO_SOLICITUD, EntidadAuditada.PEDIDO_INTERNO, p.getId(),
                    p.getConsecutivo() + "; vuelve a PENDIENTE; solicitud " + consecutivoSolicitud + " " + razon);
        }
    }

    /**
     * Avisa a quien pidió el producto, salvo que sea la misma persona que actúa.
     *
     * @param p       pedido
     * @param actuaId quien hace la acción
     * @param mensaje texto del aviso
     */
    private void avisarAQuienPidio(PedidoInterno p, Long actuaId, String mensaje) {
        if (!p.getUsuarioId().equals(actuaId)) {
            notificacionService.notificar(p.getUsuarioId(), EventoNotificacion.PEDIDO_INTERNO_RESPONDIDO, mensaje);
        }
    }

    /**
     * @param p            pedido
     * @param nombres      nombres de usuarios
     * @param solicitudes  consecutivos de las solicitudes ligadas, por id
     * @return respuesta de la API
     */
    private static PedidoInternoResponse respuesta(PedidoInterno p, Map<Long, String> nombres,
            Map<Long, String> solicitudes) {
        List<LineaPedidoInternoResponse> lineas = p.getLineas().stream().map(l -> {
            Producto pr = l.getProducto();
            return new LineaPedidoInternoResponse(pr == null ? null : pr.getId(),
                    pr == null ? null : pr.getCodigo() + " - " + pr.getNombre(), l.getDescripcion(), l.getCantidad(),
                    pr == null ? null : pr.getUnidadMedida().getCodigo());
        }).toList();
        return new PedidoInternoResponse(p.getId(), p.getConsecutivo(), p.getUsuarioId(),
                nombres.getOrDefault(p.getUsuarioId(), "—"), lineas,
                p.getSede() == null ? null : p.getSede().getId(),
                p.getSede() == null ? null : p.getSede().getNombre(), p.getNota(), p.getEstado(), p.getRespuesta(),
                p.getAtendidoPorUsuarioId() == null ? null : nombres.get(p.getAtendidoPorUsuarioId()),
                p.getAtendidoEn(), p.getCreadoEn(), p.getSolicitudCompraId(),
                p.getSolicitudCompraId() == null ? null : solicitudes.get(p.getSolicitudCompraId()));
    }
}
