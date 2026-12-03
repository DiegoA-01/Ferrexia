package com.proyecto.supply_core.common.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;

/**
 * Revisa qué documentos abiertos (todavía en curso) usan un producto o un proveedor, para decidir si se puede
 * eliminar (spec 046). Una consulta por tipo de documento, de solo lectura, con {@code empresa_id} a mano (sale de
 * {@link EmpresaContexto}, nunca del request). Devuelve textos listos para mostrar, como {@code "Orden OC-0001"}.
 */
@Service
public class DocumentosAbiertosService {

    /** Cuántos documentos se nombran en el mensaje antes de decir "y N más". */
    static final int MAXIMO_EN_MENSAJE = 5;

    private static final String SOLICITUD_EN_CURSO = "('BORRADOR','PENDIENTE_APROBACION','DEVUELTA','APROBADA','EN_RFQ')";
    private static final String RFQ_EN_CURSO = "('BORRADOR','ABIERTA')";
    private static final String ORDEN_POR_RECIBIR =
            "('EMITIDA','ACEPTADA_PROVEEDOR','EN_PREPARACION','DESPACHADA','RECIBIDA_PARCIAL')";

    private final JdbcTemplate jdbc;

    /**
     * @param jdbc consultas de solo lectura
     */
    public DocumentosAbiertosService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Documentos abiertos que incluyen alguno de los productos: solicitudes, RFQ, órdenes, pedidos de venta, pedidos
     * internos, despachos, traslados entre empresas y contratos activos con precio para ellos.
     *
     * @param productoIds productos a revisar (el producto y, si es agrupador, sus variantes)
     * @return textos de los documentos abiertos; vacío si no hay ninguno
     */
    @Transactional(readOnly = true)
    public List<String> deProductos(Collection<Long> productoIds) {
        List<String> abiertos = new ArrayList<>();
        if (productoIds == null || productoIds.isEmpty()) {
            return abiertos;
        }
        Long empresa = EmpresaContexto.requerida();
        String en = marcas(productoIds.size());
        agregar(abiertos, "Solicitud ", "SELECT DISTINCT s.consecutivo FROM solicitud_compra s "
                + "JOIN solicitud_compra_linea l ON l.solicitud_compra_id = s.id WHERE s.empresa_id = ? "
                + "AND s.estado IN " + SOLICITUD_EN_CURSO + " AND l.producto_id IN (" + en + ") ORDER BY 1",
                empresa, productoIds);
        agregar(abiertos, "RFQ ", "SELECT DISTINCT r.consecutivo FROM rfq r JOIN rfq_linea l ON l.rfq_id = r.id "
                + "WHERE r.empresa_id = ? AND r.estado IN " + RFQ_EN_CURSO + " AND l.producto_id IN (" + en
                + ") ORDER BY 1", empresa, productoIds);
        agregar(abiertos, "Orden ", "SELECT DISTINCT o.consecutivo FROM orden_compra o "
                + "JOIN orden_compra_linea l ON l.orden_compra_id = o.id WHERE o.empresa_id = ? "
                + "AND o.estado IN " + ORDEN_POR_RECIBIR + " AND l.producto_id IN (" + en + ") ORDER BY 1",
                empresa, productoIds);
        agregar(abiertos, "Pedido de venta ", "SELECT DISTINCT p.consecutivo FROM pedido_venta p "
                + "JOIN pedido_venta_linea l ON l.pedido_venta_id = p.id WHERE p.empresa_id = ? "
                + "AND p.estado = 'PENDIENTE_COBRO' AND l.producto_id IN (" + en + ") ORDER BY 1",
                empresa, productoIds);
        agregar(abiertos, "Pedido interno ", "SELECT DISTINCT p.consecutivo FROM pedido_interno p "
                + "JOIN pedido_interno_linea l ON l.pedido_interno_id = p.id WHERE p.empresa_id = ? "
                + "AND p.estado IN ('PENDIENTE','EN_GESTION') AND l.producto_id IN (" + en + ") ORDER BY 1",
                empresa, productoIds);
        agregar(abiertos, "Despacho ", "SELECT DISTINCT d.consecutivo FROM despacho d "
                + "JOIN despacho_linea l ON l.despacho_id = d.id WHERE d.empresa_id = ? "
                + "AND d.estado = 'BORRADOR' AND l.producto_id IN (" + en + ") ORDER BY 1", empresa, productoIds);
        agregar(abiertos, "Contrato ", "SELECT DISTINCT c.numero FROM contrato_proveedor c "
                + "JOIN contrato_precio cp ON cp.contrato_id = c.id WHERE c.empresa_id = ? "
                + "AND c.estado = 'ACTIVO' AND cp.producto_id IN (" + en + ") ORDER BY 1", empresa, productoIds);
        // traslado_grupo toca dos empresas: la nuestra puede ser la de origen (producto origen) o la de destino
        List<Object> args = new ArrayList<>();
        args.add(empresa);
        args.addAll(productoIds);
        args.add(empresa);
        args.addAll(productoIds);
        jdbc.queryForList("SELECT DISTINCT t.consecutivo FROM traslado_grupo t "
                + "JOIN traslado_grupo_linea l ON l.traslado_id = t.id WHERE t.estado = 'EN_TRANSITO' "
                + "AND ((t.empresa_origen_id = ? AND l.producto_origen_id IN (" + en + ")) "
                + "OR (t.empresa_destino_id = ? AND l.producto_destino_id IN (" + en + "))) ORDER BY 1",
                String.class, args.toArray()).forEach(c -> abiertos.add("Traslado " + c));
        return abiertos;
    }

    /**
     * Documentos abiertos de un proveedor: órdenes por recibir, RFQ en curso donde está invitado, solicitudes en curso
     * que lo eligieron, cotizaciones enviadas o en análisis de una RFQ no cancelada, adjudicaciones pendientes o
     * aprobadas que aún no tienen orden vigente, contratos activos y facturas por pagar (no anuladas, de una orden
     * sin pago final registrado).
     *
     * @param proveedorId proveedor a revisar
     * @return textos de los documentos abiertos; vacío si no hay ninguno
     */
    @Transactional(readOnly = true)
    public List<String> deProveedor(Long proveedorId) {
        List<String> abiertos = new ArrayList<>();
        Long empresa = EmpresaContexto.requerida();
        agregarUno(abiertos, "Orden ", "SELECT o.consecutivo FROM orden_compra o WHERE o.empresa_id = ? "
                + "AND o.proveedor_id = ? AND o.estado IN " + ORDEN_POR_RECIBIR + " ORDER BY 1", empresa, proveedorId);
        agregarUno(abiertos, "RFQ ", "SELECT r.consecutivo FROM rfq r JOIN rfq_proveedor rp ON rp.rfq_id = r.id "
                + "WHERE r.empresa_id = ? AND rp.proveedor_id = ? AND r.estado IN " + RFQ_EN_CURSO + " ORDER BY 1",
                empresa, proveedorId);
        agregarUno(abiertos, "Solicitud ", "SELECT DISTINCT s.consecutivo FROM solicitud_compra s "
                + "JOIN solicitud_proveedor sp ON sp.solicitud_id = s.id WHERE s.empresa_id = ? "
                + "AND sp.proveedor_id = ? AND s.estado IN " + SOLICITUD_EN_CURSO + " ORDER BY 1",
                empresa, proveedorId);
        agregarUno(abiertos, "Cotización en ", "SELECT r.consecutivo FROM cotizacion c JOIN rfq r ON r.id = c.rfq_id "
                + "WHERE c.empresa_id = ? AND c.proveedor_id = ? AND c.estado IN ('ENVIADA','EN_ANALISIS') "
                + "AND r.estado <> 'CANCELADA' ORDER BY 1", empresa, proveedorId);
        agregarUno(abiertos, "Adjudicación de ", "SELECT r.consecutivo FROM adjudicacion a "
                + "JOIN cotizacion c ON c.id = a.cotizacion_seleccionada_id JOIN rfq r ON r.id = a.rfq_id "
                + "WHERE a.empresa_id = ? AND c.proveedor_id = ? AND a.estado IN ('PENDIENTE_APROBACION','APROBADA') "
                + "AND NOT EXISTS (SELECT 1 FROM orden_compra o WHERE o.empresa_id = a.empresa_id "
                + "AND o.adjudicacion_id = a.id AND o.estado NOT IN ('CANCELADA','REEMPLAZADA')) ORDER BY 1",
                empresa, proveedorId);
        agregarUno(abiertos, "Contrato ", "SELECT c.numero FROM contrato_proveedor c WHERE c.empresa_id = ? "
                + "AND c.proveedor_id = ? AND c.estado = 'ACTIVO' ORDER BY 1", empresa, proveedorId);
        agregarUno(abiertos, "Factura ", "SELECT f.numero FROM factura_proveedor f WHERE f.empresa_id = ? "
                + "AND f.proveedor_id = ? AND f.estado <> 'ANULADA' AND NOT EXISTS (SELECT 1 FROM pago pg "
                + "WHERE pg.empresa_id = f.empresa_id AND pg.orden_compra_id = f.orden_compra_id "
                + "AND pg.tipo = 'PAGO_FINAL' AND pg.estado = 'REGISTRADO') ORDER BY 1", empresa, proveedorId);
        return abiertos;
    }

    /**
     * Arma la lista para un mensaje de error: hasta cinco documentos y, si hay más, "y N más".
     *
     * @param abiertos textos de los documentos abiertos
     * @return texto como {@code "Orden OC-1, RFQ RFQ-2 y 3 más"}
     */
    public static String resumir(List<String> abiertos) {
        if (abiertos.size() <= MAXIMO_EN_MENSAJE) {
            return String.join(", ", abiertos);
        }
        return String.join(", ", abiertos.subList(0, MAXIMO_EN_MENSAJE)) + " y "
                + (abiertos.size() - MAXIMO_EN_MENSAJE) + " más";
    }

    /**
     * Ejecuta una consulta cuyo primer argumento es la empresa y luego los productos, y agrega los resultados.
     *
     * @param destino   lista que se llena
     * @param prefijo   texto que se antepone al consecutivo
     * @param sql       consulta con {@code empresa_id = ?} primero
     * @param empresa   empresa del contexto
     * @param productos ids de producto para el {@code IN}
     */
    private void agregar(List<String> destino, String prefijo, String sql, Long empresa, Collection<Long> productos) {
        List<Object> args = new ArrayList<>();
        args.add(empresa);
        args.addAll(productos);
        jdbc.queryForList(sql, String.class, args.toArray()).forEach(c -> destino.add(prefijo + c));
    }

    /**
     * Ejecuta una consulta de proveedor (empresa y proveedor como argumentos) y agrega los resultados.
     *
     * @param destino     lista que se llena
     * @param prefijo     texto que se antepone al consecutivo
     * @param sql         consulta con {@code empresa_id = ?} y {@code proveedor_id = ?}
     * @param empresa     empresa del contexto
     * @param proveedorId proveedor
     */
    private void agregarUno(List<String> destino, String prefijo, String sql, Long empresa, Long proveedorId) {
        jdbc.queryForList(sql, String.class, empresa, proveedorId).forEach(c -> destino.add(prefijo + c));
    }

    /**
     * @param n cantidad de marcadores
     * @return {@code "?,?,?"} con {@code n} marcadores
     */
    private static String marcas(int n) {
        return String.join(",", Collections.nCopies(n, "?"));
    }
}
