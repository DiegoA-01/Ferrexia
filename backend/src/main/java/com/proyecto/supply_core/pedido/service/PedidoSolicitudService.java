package com.proyecto.supply_core.pedido.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudRequest;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudResponse;
import com.proyecto.supply_core.compra.solicitud.service.SolicitudService;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.pedido.entity.PedidoInterno;
import com.proyecto.supply_core.pedido.enums.EstadoPedidoInterno;
import com.proyecto.supply_core.pedido.repository.PedidoInternoRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Crear la solicitud de compra desde un pedido interno (spec 038). Vive aparte de {@link PedidoInternoService} porque
 * {@code SolicitudService} llama a ese servicio al cancelar o rechazar y una dependencia en los dos sentidos no arranca.
 */
@Service
public class PedidoSolicitudService {

    private final PedidoInternoRepository pedidoRepository;
    private final SolicitudService solicitudService;
    private final NotificacionService notificacionService;
    private final AuditoriaService auditoriaService;

    /**
     * @param pedidoRepository    pedidos
     * @param solicitudService    creación de la solicitud (validaciones y consecutivo de siempre)
     * @param notificacionService aviso a quien pidió
     * @param auditoriaService    registro de la acción
     */
    public PedidoSolicitudService(PedidoInternoRepository pedidoRepository, SolicitudService solicitudService,
            NotificacionService notificacionService, AuditoriaService auditoriaService) {
        this.pedidoRepository = pedidoRepository;
        this.solicitudService = solicitudService;
        this.notificacionService = notificacionService;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Crea una solicitud en BORRADOR a nombre de quien pulsa (con su centro de costo), liga el pedido a ella y lo pasa
     * a EN_GESTION si estaba PENDIENTE. Todo en una sola transacción: si la solicitud no se puede crear, el pedido no
     * cambia. Avisa a quien pidió (si no es quien actúa) y deja la auditoría.
     *
     * @param pedidoId pedido de la empresa
     * @param req      solicitud con las validaciones de siempre
     * @return solicitud creada
     * @throws NoEncontradoException si el pedido no es de la empresa
     * @throws NegocioException      {@code PEDIDO_CERRADO} si ya está atendido o descartado, {@code PEDIDO_CON_SOLICITUD}
     *                               si ya tiene una solicitud, o el error de siempre al crear la solicitud
     */
    @Transactional
    public SolicitudResponse crearSolicitud(Long pedidoId, SolicitudRequest req) {
        PedidoInterno p = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new NoEncontradoException("Pedido no encontrado"));
        if (p.getEstado().cerrado()) {
            throw new NegocioException("PEDIDO_CERRADO", "El pedido " + p.getConsecutivo() + " ya está "
                    + p.getEstado().name().toLowerCase());
        }
        if (p.getSolicitudCompraId() != null) {
            throw new NegocioException("PEDIDO_CON_SOLICITUD",
                    "El pedido " + p.getConsecutivo() + " ya tiene una solicitud de compra");
        }
        UsuarioAutenticado sesion = SesionActual.usuario();
        SolicitudResponse solicitud = solicitudService.crear(req);
        p.setSolicitudCompraId(solicitud.id());
        if (p.getEstado() == EstadoPedidoInterno.PENDIENTE) {
            p.setEstado(EstadoPedidoInterno.EN_GESTION);
        }
        p.setAtendidoPorUsuarioId(sesion.id());
        p.setAtendidoEn(LocalDateTime.now());
        if (!p.getUsuarioId().equals(sesion.id())) {
            notificacionService.notificar(p.getUsuarioId(), EventoNotificacion.PEDIDO_INTERNO_RESPONDIDO,
                    "Compras creó la solicitud " + solicitud.consecutivo() + " para tu pedido " + p.getConsecutivo()
                            + " (" + PedidoInternoService.que(p) + ")");
        }
        auditoriaService.exito(AccionAuditoria.PEDIDO_INTERNO_SOLICITUD, EntidadAuditada.PEDIDO_INTERNO, p.getId(),
                p.getConsecutivo() + "; solicitud=" + solicitud.consecutivo());
        return solicitud;
    }
}
