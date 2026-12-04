package com.proyecto.supply_core.recepcion.service;

import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.proveedor.service.AvisoProveedorService;
import com.proyecto.supply_core.recepcion.dto.EntregaAtrasada;
import com.proyecto.supply_core.security.context.Roles;

/**
 * Entregas atrasadas (spec 057): órdenes vigentes que pasaron su fecha esperada sin recibirse completas. Se listan en
 * recepción y se avisan una sola vez por orden y fecha esperada (si la orden cambia de fecha, se vuelve a avisar).
 */
@Service
public class EntregasAtrasadasService {

    private static final Logger log = LoggerFactory.getLogger(EntregasAtrasadasService.class);

    /** Estados en que la orden todavía debe llegar. */
    private static final String PENDIENTE = "('EMITIDA','ACEPTADA_PROVEEDOR','EN_PREPARACION','DESPACHADA',"
            + "'RECIBIDA_PARCIAL')";

    private final JdbcTemplate jdbc;
    private final NotificacionService notificacionService;
    private final AvisoProveedorService avisoProveedorService;
    private final ProveedorRepository proveedorRepository;

    /**
     * @param jdbc                  consultas con {@code empresa_id} a mano
     * @param notificacionService   avisos internos
     * @param avisoProveedorService avisos al proveedor
     * @param proveedorRepository   proveedores
     */
    public EntregasAtrasadasService(JdbcTemplate jdbc, NotificacionService notificacionService,
            AvisoProveedorService avisoProveedorService, ProveedorRepository proveedorRepository) {
        this.jdbc = jdbc;
        this.notificacionService = notificacionService;
        this.avisoProveedorService = avisoProveedorService;
        this.proveedorRepository = proveedorRepository;
    }

    /**
     * @param hoy fecha de referencia
     * @return entregas atrasadas de la empresa, la más atrasada primero
     */
    @Transactional(readOnly = true)
    public List<EntregaAtrasada> listar(LocalDate hoy) {
        return jdbc.query("SELECT o.id, o.consecutivo, p.razon_social, o.estado, o.fecha_entrega_esperada "
                + "FROM orden_compra o JOIN proveedor p ON p.id = o.proveedor_id "
                + "WHERE o.empresa_id = ? AND o.estado IN " + PENDIENTE + " AND o.fecha_entrega_esperada < ? "
                + "ORDER BY o.fecha_entrega_esperada, o.consecutivo",
                (rs, n) -> {
                    LocalDate esperada = rs.getDate(5).toLocalDate();
                    return new EntregaAtrasada(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                            esperada, ChronoUnit.DAYS.between(esperada, hoy));
                }, EmpresaContexto.requerida(), Date.valueOf(hoy));
    }

    /**
     * Avisa las entregas atrasadas que no se han avisado para su fecha esperada: a quien emitió la orden, al rol de
     * compras y al proveedor.
     *
     * @param hoy fecha de referencia
     * @return cuántas órdenes se avisaron
     */
    @Transactional
    public int avisar(LocalDate hoy) {
        Long empresa = EmpresaContexto.requerida();
        record Pendiente(long id, String consecutivo, long proveedorId, Long usuarioId, LocalDate esperada) {
        }
        List<Pendiente> pendientes = jdbc.query("SELECT o.id, o.consecutivo, o.proveedor_id, o.usuario_id, "
                + "o.fecha_entrega_esperada FROM orden_compra o WHERE o.empresa_id = ? AND o.estado IN " + PENDIENTE
                + " AND o.fecha_entrega_esperada < ? "
                + "AND (o.atraso_avisado_para IS NULL OR o.atraso_avisado_para <> o.fecha_entrega_esperada)",
                (rs, n) -> new Pendiente(rs.getLong(1), rs.getString(2), rs.getLong(3),
                        (Long) rs.getObject(4, Long.class), rs.getDate(5).toLocalDate()),
                empresa, Date.valueOf(hoy));
        for (Pendiente p : pendientes) {
            long dias = ChronoUnit.DAYS.between(p.esperada(), hoy);
            String interno = "La orden " + p.consecutivo() + " debía llegar el " + p.esperada() + " y lleva " + dias
                    + " día(s) de atraso.";
            if (p.usuarioId() != null) {
                notificacionService.notificar(p.usuarioId(), EventoNotificacion.ENTREGA_ATRASADA, interno);
            }
            notificacionService.notificarRol(Roles.ADMIN_COMPRAS, EventoNotificacion.ENTREGA_ATRASADA, interno);
            proveedorRepository.findById(p.proveedorId()).ifPresentOrElse(
                    prov -> avisoProveedorService.avisar(prov, EventoNotificacion.ENTREGA_ATRASADA, null, p.id(),
                            "La orden de compra " + p.consecutivo() + " tenía entrega el " + p.esperada()
                                    + " y aún no la hemos recibido completa. Por favor confírmenos la nueva fecha."),
                    () -> log.warn("Orden {}: no se encontró el proveedor {}", p.consecutivo(), p.proveedorId()));
            jdbc.update("UPDATE orden_compra SET atraso_avisado_para = ? WHERE id = ? AND empresa_id = ?",
                    Date.valueOf(p.esperada()), p.id(), empresa);
        }
        return pendientes.size();
    }
}
