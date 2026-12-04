package com.proyecto.supply_core.pago.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.pago.dto.CalendarioPagosResponse;
import com.proyecto.supply_core.pago.service.CalculadoraCalendarioPagos.Factura;

/**
 * Calendario de pagos a proveedores (spec 057). Lee facturas y pagos con {@code empresa_id} a mano; el plazo sale de
 * las condiciones de la cotización adjudicada (las órdenes por contrato usan el plazo por defecto).
 */
@Service
public class CalendarioPagosService {

    private final JdbcTemplate jdbc;

    /**
     * @param jdbc consultas de solo lectura
     */
    public CalendarioPagosService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param proveedorId solo este proveedor, opcional
     * @param hoy         fecha de referencia para marcar las vencidas
     * @return facturas con saldo agrupadas por semana de vencimiento
     */
    @Transactional(readOnly = true)
    public CalendarioPagosResponse calendario(Long proveedorId, LocalDate hoy) {
        Long empresa = EmpresaContexto.requerida();
        List<Object> args = new ArrayList<>(List.of(empresa));
        String filtro = "";
        if (proveedorId != null) {
            filtro = " AND fa.proveedor_id = ?";
            args.add(proveedorId);
        }
        List<Factura> facturas = jdbc.query("SELECT fa.numero, o.consecutivo, p.razon_social, fa.fecha_factura, "
                + "fa.total, c.condiciones_comerciales "
                + "FROM factura_proveedor fa JOIN orden_compra o ON o.id = fa.orden_compra_id "
                + "JOIN proveedor p ON p.id = fa.proveedor_id "
                + "LEFT JOIN adjudicacion a ON a.id = o.adjudicacion_id "
                + "LEFT JOIN cotizacion c ON c.id = a.cotizacion_seleccionada_id "
                + "WHERE fa.empresa_id = ? AND fa.estado <> 'ANULADA'" + filtro,
                (rs, n) -> new Factura(rs.getString(1), rs.getString(2), rs.getString(3), rs.getDate(4).toLocalDate(),
                        rs.getBigDecimal(5), CalculadoraCalendarioPagos.plazoDias(rs.getString(6))),
                args.toArray());
        if (facturas.isEmpty()) {
            return CalculadoraCalendarioPagos.calendario(List.of(), Map.of(), hoy);
        }
        Map<String, BigDecimal> pagado = new HashMap<>();
        jdbc.query("SELECT o.consecutivo, SUM(pg.valor) FROM pago pg JOIN orden_compra o ON o.id = pg.orden_compra_id "
                + "WHERE pg.empresa_id = ? AND pg.estado = 'REGISTRADO' GROUP BY o.consecutivo",
                rs -> {
                    pagado.put(rs.getString(1), rs.getBigDecimal(2));
                }, empresa);
        return CalculadoraCalendarioPagos.calendario(facturas, pagado, hoy);
    }
}
