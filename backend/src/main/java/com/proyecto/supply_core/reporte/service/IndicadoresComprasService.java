package com.proyecto.supply_core.reporte.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.reporte.dto.IndicadorComprasFila;
import com.proyecto.supply_core.reporte.dto.IndicadorDetalleFila;
import com.proyecto.supply_core.reporte.dto.IndicadoresComprasResponse;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras.Semaforo;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.FacturaPagada;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.GastoOrden;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.LineaAhorro;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.OrdenRecibida;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.Resultado;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.SolicitudOrden;

/**
 * Indicadores de compras de un mes (spec 057). Lee con SQL de solo lectura y {@code empresa_id} a mano (como
 * {@code DocumentosAbiertosService}) y deja el cálculo a {@link CalculadoraIndicadoresCompras}.
 *
 * <p>Filtros opcionales: sede (la de la bodega destino de la orden) y proveedor. La fecha de emisión de una orden es la
 * de su versión 1, aunque después haya cambiado de versión.
 */
@Service
public class IndicadoresComprasService {

    /** Órdenes que no cuentan como compra hecha. */
    private static final String ORDEN_NO_VALIDA = "('CANCELADA','REEMPLAZADA','RECHAZADA_PROVEEDOR')";
    /** Fecha de emisión de la orden: la de su primera versión. */
    private static final String EMITIDA = "(SELECT MIN(x.creado_en) FROM orden_compra x "
            + "WHERE x.empresa_id = o.empresa_id AND x.consecutivo = o.consecutivo)";

    private final JdbcTemplate jdbc;
    private final MetaComprasService metaService;

    /**
     * @param jdbc        consultas de solo lectura
     * @param metaService metas vigentes
     */
    public IndicadoresComprasService(JdbcTemplate jdbc, MetaComprasService metaService) {
        this.jdbc = jdbc;
        this.metaService = metaService;
    }

    /**
     * Los cinco indicadores del mes, con el mes anterior, la meta y el semáforo.
     *
     * @param mes         mes a calcular
     * @param sedeId      solo órdenes con destino en esta sede, opcional
     * @param proveedorId solo este proveedor, opcional
     * @return indicadores en orden fijo
     */
    @Transactional(readOnly = true)
    public IndicadoresComprasResponse indicadores(YearMonth mes, Long sedeId, Long proveedorId) {
        List<IndicadorComprasFila> filas = new ArrayList<>();
        for (IndicadorCompras i : IndicadorCompras.values()) {
            BigDecimal meta = metaService.valorVigente(i);
            Resultado actual = calcular(i, mes, sedeId, proveedorId, meta);
            Resultado anterior = calcular(i, mes.minusMonths(1), sedeId, proveedorId, meta);
            Semaforo s = i.semaforo(actual.valor(), meta);
            filas.add(new IndicadorComprasFila(i.name(), i.nombre(), i.unidad(), i.mayorEsMejor(), actual.valor(),
                    actual.secundario(), actual.casos(), anterior.valor(), meta, s == null ? null : s.name()));
        }
        return new IndicadoresComprasResponse(mes.toString(), filas);
    }

    /**
     * Las órdenes, líneas o facturas que explican un indicador.
     *
     * @param indicador   indicador
     * @param mes         mes
     * @param sedeId      sede, opcional
     * @param proveedorId proveedor, opcional
     * @return detalle; primero lo que no ayuda a la meta
     */
    @Transactional(readOnly = true)
    public List<IndicadorDetalleFila> detalle(IndicadorCompras indicador, YearMonth mes, Long sedeId,
            Long proveedorId) {
        return calcular(indicador, mes, sedeId, proveedorId, metaService.valorVigente(indicador)).detalle();
    }

    /**
     * Valor de un indicador en un mes para toda la empresa (lo usa el aviso mensual).
     *
     * @param indicador indicador
     * @param mes       mes
     * @return resultado
     */
    @Transactional(readOnly = true)
    public Resultado calcular(IndicadorCompras indicador, YearMonth mes) {
        return calcular(indicador, mes, null, null, metaService.valorVigente(indicador));
    }

    private Resultado calcular(IndicadorCompras i, YearMonth mes, Long sedeId, Long proveedorId, BigDecimal meta) {
        Filtro f = new Filtro(EmpresaContexto.requerida(), mes, sedeId, proveedorId);
        return switch (i) {
            case OTIF -> CalculadoraIndicadoresCompras.otif(ordenesRecibidas(f));
            case DIAS_SOLICITUD_ORDEN -> CalculadoraIndicadoresCompras.diasSolicitudOrden(solicitudes(f), meta);
            case AHORRO -> CalculadoraIndicadoresCompras.ahorro(lineasAhorro(f));
            case COMPRAS_CONTRATO -> CalculadoraIndicadoresCompras.comprasConContrato(gastos(f));
            case DIAS_PAGO -> CalculadoraIndicadoresCompras.diasPago(facturasPagadas(f), meta);
        };
    }

    /** Órdenes que terminaron de recibirse en el mes (su última recepción cae en él). */
    private List<OrdenRecibida> ordenesRecibidas(Filtro f) {
        List<Object> args = new ArrayList<>(List.of(f.empresa()));
        String sql = "SELECT o.consecutivo, p.razon_social, o.fecha_entrega_esperada, MAX(r.recibido_en) AS ultima, "
                + "NOT EXISTS (SELECT 1 FROM orden_compra_linea l WHERE l.orden_compra_id = o.id AND l.cantidad > "
                + "  (SELECT COALESCE(SUM(rl.cantidad_aceptada), 0) FROM recepcion_linea rl "
                + "   WHERE rl.orden_compra_linea_id = l.id)) AS completa "
                + "FROM orden_compra o JOIN proveedor p ON p.id = o.proveedor_id "
                + "JOIN recepcion r ON r.orden_compra_id = o.id "
                + "WHERE o.empresa_id = ? AND o.estado IN ('RECIBIDA_TOTAL','CERRADA')" + f.sql(args)
                + " GROUP BY o.id, o.consecutivo, p.razon_social, o.fecha_entrega_esperada "
                + "HAVING MAX(r.recibido_en) >= ? AND MAX(r.recibido_en) < ?";
        args.add(f.desde());
        args.add(f.hasta());
        return jdbc.query(sql, (rs, n) -> new OrdenRecibida(rs.getString(1), rs.getString(2),
                rs.getDate(3).toLocalDate(), rs.getTimestamp(4).toLocalDateTime().toLocalDate(), rs.getBoolean(5)),
                args.toArray());
    }

    /** Órdenes emitidas en el mes con la solicitud de la que salieron (directa o por la RFQ). */
    private List<SolicitudOrden> solicitudes(Filtro f) {
        List<Object> args = new ArrayList<>(List.of(f.empresa(), f.desde(), f.hasta()));
        String sql = "SELECT s.consecutivo, o.consecutivo, p.razon_social, s.creado_en, o.creado_en "
                + "FROM orden_compra o JOIN proveedor p ON p.id = o.proveedor_id "
                + "LEFT JOIN adjudicacion a ON a.id = o.adjudicacion_id LEFT JOIN rfq q ON q.id = a.rfq_id "
                + "JOIN solicitud_compra s ON s.id = COALESCE(o.solicitud_id, q.solicitud_compra_id) "
                + "WHERE o.empresa_id = ? AND o.version = 1 AND o.creado_en >= ? AND o.creado_en < ? "
                + "AND NOT EXISTS (SELECT 1 FROM orden_compra x WHERE x.empresa_id = o.empresa_id "
                + "  AND x.consecutivo = o.consecutivo AND x.estado IN ('CANCELADA','RECHAZADA_PROVEEDOR'))"
                + f.sql(args);
        return jdbc.query(sql, (rs, n) -> new SolicitudOrden(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getTimestamp(4).toLocalDateTime().toLocalDate(), rs.getTimestamp(5).toLocalDateTime().toLocalDate()),
                args.toArray());
    }

    /** Líneas de órdenes emitidas en el mes desde una RFQ, con las ofertas de su línea y el último precio pagado. */
    private List<LineaAhorro> lineasAhorro(Filtro f) {
        List<Object> args = new ArrayList<>(List.of(f.empresa(), f.desde(), f.hasta()));
        String sql = "SELECT o.consecutivo, p.razon_social, CONCAT(pr.codigo, ' · ', pr.nombre), l.cantidad, "
                + "cl.precio_unitario_normalizado, cl.rfq_linea_id, "
                + "(SELECT l2.precio_unitario FROM orden_compra_linea l2 JOIN orden_compra o2 ON o2.id = l2.orden_compra_id "
                + "  WHERE o2.empresa_id = o.empresa_id AND l2.producto_id = l.producto_id "
                + "  AND o2.consecutivo <> o.consecutivo AND o2.creado_en < " + EMITIDA
                + "  AND o2.estado NOT IN " + ORDEN_NO_VALIDA + " ORDER BY o2.creado_en DESC, o2.id DESC LIMIT 1) "
                + "FROM orden_compra o JOIN proveedor p ON p.id = o.proveedor_id "
                + "JOIN orden_compra_linea l ON l.orden_compra_id = o.id "
                + "JOIN cotizacion_linea cl ON cl.id = l.cotizacion_linea_id "
                + "JOIN producto pr ON pr.id = l.producto_id "
                + "WHERE o.empresa_id = ? AND o.estado NOT IN " + ORDEN_NO_VALIDA
                + " AND " + EMITIDA + " >= ? AND " + EMITIDA + " < ? AND cl.precio_unitario_normalizado IS NOT NULL"
                + f.sql(args);
        record Fila(String orden, String proveedor, String producto, BigDecimal cantidad, BigDecimal adjudicado,
                long rfqLinea, BigDecimal ultimo) {
        }
        List<Fila> filas = jdbc.query(sql, (rs, n) -> new Fila(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getLong(6), rs.getBigDecimal(7)), args.toArray());
        if (filas.isEmpty()) {
            return List.of();
        }
        List<Long> lineas = filas.stream().map(Fila::rfqLinea).distinct().toList();
        String en = String.join(",", lineas.stream().map(x -> "?").toList());
        List<Object> args2 = new ArrayList<>(List.of(f.empresa()));
        args2.addAll(lineas);
        Map<Long, List<BigDecimal>> ofertas = new HashMap<>();
        jdbc.query("SELECT cl.rfq_linea_id, cl.precio_unitario_normalizado FROM cotizacion_linea cl "
                + "JOIN cotizacion c ON c.id = cl.cotizacion_id WHERE c.empresa_id = ? "
                + "AND c.estado IN ('ENVIADA','EN_ANALISIS','SELECCIONADA','NO_SELECCIONADA') "
                + "AND cl.precio_unitario_normalizado IS NOT NULL AND cl.rfq_linea_id IN (" + en + ")",
                rs -> {
                    ofertas.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(rs.getBigDecimal(2));
                }, args2.toArray());
        return filas.stream().map(x -> new LineaAhorro(x.orden(), x.proveedor(), x.producto(), x.cantidad(),
                x.adjudicado(), ofertas.getOrDefault(x.rfqLinea(), List.of()), x.ultimo())).toList();
    }

    /** Órdenes vigentes emitidas en el mes, con su subtotal y si salieron de un contrato. */
    private List<GastoOrden> gastos(Filtro f) {
        List<Object> args = new ArrayList<>(List.of(f.empresa(), f.desde(), f.hasta()));
        String sql = "SELECT o.consecutivo, p.razon_social, o.contrato_id IS NOT NULL, o.subtotal "
                + "FROM orden_compra o JOIN proveedor p ON p.id = o.proveedor_id "
                + "WHERE o.empresa_id = ? AND o.estado NOT IN " + ORDEN_NO_VALIDA
                + " AND " + EMITIDA + " >= ? AND " + EMITIDA + " < ?" + f.sql(args);
        return jdbc.query(sql, (rs, n) -> new GastoOrden(rs.getString(1), rs.getString(2), rs.getBoolean(3),
                rs.getBigDecimal(4)), args.toArray());
    }

    /** Facturas cuyo pago final se registró en el mes. */
    private List<FacturaPagada> facturasPagadas(Filtro f) {
        List<Object> args = new ArrayList<>(List.of(f.empresa()));
        String sql = "SELECT fa.numero, o.consecutivo, p.razon_social, fa.fecha_factura, MIN(DATE(pg.fecha_pago)) "
                + "FROM factura_proveedor fa JOIN orden_compra o ON o.id = fa.orden_compra_id "
                + "JOIN proveedor p ON p.id = fa.proveedor_id "
                + "JOIN pago pg ON pg.orden_compra_id = fa.orden_compra_id AND pg.tipo = 'PAGO_FINAL' "
                + "  AND pg.estado = 'REGISTRADO' "
                + "WHERE fa.empresa_id = ? AND fa.estado <> 'ANULADA'" + f.sql(args)
                + " GROUP BY fa.id, fa.numero, o.consecutivo, p.razon_social, fa.fecha_factura "
                + "HAVING MIN(DATE(pg.fecha_pago)) >= ? AND MIN(DATE(pg.fecha_pago)) < ?";
        args.add(Date.valueOf(f.mes().atDay(1)));
        args.add(Date.valueOf(f.mes().plusMonths(1).atDay(1)));
        return jdbc.query(sql, (rs, n) -> new FacturaPagada(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getDate(4).toLocalDate(), rs.getDate(5).toLocalDate()), args.toArray());
    }

    /**
     * Empresa, mes y filtros opcionales de una consulta.
     *
     * @param empresa     empresa del contexto
     * @param mes         mes
     * @param sedeId      sede de la bodega destino, opcional
     * @param proveedorId proveedor, opcional
     */
    private record Filtro(Long empresa, YearMonth mes, Long sedeId, Long proveedorId) {

        /** @return inicio del mes (incluido) */
        java.sql.Timestamp desde() {
            return java.sql.Timestamp.valueOf(mes.atDay(1).atStartOfDay());
        }

        /** @return inicio del mes siguiente (excluido) */
        java.sql.Timestamp hasta() {
            return java.sql.Timestamp.valueOf(mes.plusMonths(1).atDay(1).atStartOfDay());
        }

        /**
         * Condiciones de sede y proveedor sobre la orden {@code o}; agrega sus valores a {@code args}.
         *
         * @param args valores de la consulta, en orden
         * @return texto que empieza con " AND" o vacío
         */
        String sql(List<Object> args) {
            StringBuilder s = new StringBuilder();
            if (proveedorId != null) {
                s.append(" AND o.proveedor_id = ?");
                args.add(proveedorId);
            }
            if (sedeId != null) {
                s.append(" AND EXISTS (SELECT 1 FROM bodega b WHERE b.id = o.bodega_destino_id AND b.sede_id = ?)");
                args.add(sedeId);
            }
            return s.toString();
        }
    }
}
