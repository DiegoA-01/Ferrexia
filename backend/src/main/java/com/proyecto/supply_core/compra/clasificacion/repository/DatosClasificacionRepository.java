package com.proyecto.supply_core.compra.clasificacion.repository;

import static com.proyecto.supply_core.reporte.service.SqlCompras.EMITIDA;
import static com.proyecto.supply_core.reporte.service.SqlCompras.ORDEN_NO_VALIDA;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;

/**
 * Lecturas de la clasificación de productos (spec 058): gasto, proveedores, cumplimiento y salidas. Solo lectura, con
 * SQL nativo; por eso cada consulta lleva {@code empresa_id = ?} a mano en <b>cada</b> tabla de negocio que toca
 * (también en los {@code JOIN}). {@code proveedor_categoria} no tiene {@code empresa_id}: se filtra por el del
 * proveedor. La ventana de todas las consultas es la misma: {@code [desde, hasta)}.
 */
@Repository
public class DatosClasificacionRepository {

    /** Salidas netas: despachos y consumo suman; las anulaciones y la devolución del cliente restan. */
    private static final String SIGNO_SALIDA = "CASE WHEN m.tipo IN ('SALIDA_VENTA','SALIDA_CONSUMO') "
            + "THEN 1 ELSE -1 END";
    private static final String TIPOS_SALIDA = "('SALIDA_VENTA','SALIDA_CONSUMO','ANULACION_VENTA',"
            + "'ANULACION_DESPACHO','DEVOLUCION_CLIENTE')";

    private final JdbcTemplate jdbc;

    /**
     * @param jdbc consultas de solo lectura
     */
    public DatosClasificacionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Producto activo, no eliminado y que no es servicio.
     *
     * @param productoId   producto
     * @param categoriaId  categoría
     * @param esAgrupador  producto general que solo agrupa variantes
     * @param agrupadorId  agrupador del que es variante, o {@code null}
     * @param plazoPropio  plazo de entrega propio en días hábiles, o {@code null} si usa el de la empresa
     * @param sinSustituto marcado sin sustituto o importado
     */
    public record UnidadFila(Long productoId, Long categoriaId, boolean esAgrupador, Long agrupadorId,
            Integer plazoPropio, boolean sinSustituto) {
    }

    /**
     * Gasto de un producto en una orden válida de la ventana.
     *
     * @param productoId  producto comprado (puede ser una variante, activa o eliminada)
     * @param agrupadorId agrupador actual de ese producto, o {@code null}
     * @param consecutivo consecutivo de la orden (las versiones comparten consecutivo)
     * @param subtotal    suma de los subtotales de sus líneas en esa orden
     */
    public record GastoFila(Long productoId, Long agrupadorId, String consecutivo, BigDecimal subtotal) {
    }

    /**
     * Calificación de una evaluación de proveedor sobre un producto de la orden evaluada.
     *
     * @param productoId   producto de la orden
     * @param agrupadorId  agrupador actual del producto, o {@code null}
     * @param evaluacionId evaluación
     * @param valor        promedio de puntualidad y cumplimiento de cantidad (los que no sean nulos), o {@code null}
     */
    public record CumplimientoFila(Long productoId, Long agrupadorId, Long evaluacionId, BigDecimal valor) {
    }

    /**
     * Salidas netas de un producto en un día.
     *
     * @param productoId producto
     * @param dia        día
     * @param cantidad   cantidad neta (puede ser negativa si ese día solo hubo anulaciones)
     * @param valor      cantidad por costo unitario (el del movimiento, o el promedio, o el de referencia, o 0)
     */
    public record SalidaDia(Long productoId, LocalDate dia, BigDecimal cantidad, BigDecimal valor) {
    }

    /**
     * Proveedor con compras en la ventana.
     *
     * @param proveedorId       proveedor
     * @param razonSocial       nombre
     * @param ordenes           órdenes válidas en la ventana
     * @param promedioEvaluacion promedio de puntualidad, cumplimiento e incidencias de sus evaluaciones (0 a 100), o
     *                          {@code null} sin evaluaciones
     * @param productoIds       productos de esas órdenes
     */
    public record ProveedorFila(Long proveedorId, String razonSocial, int ordenes, BigDecimal promedioEvaluacion,
            Set<Long> productoIds) {
    }

    /**
     * Proveedor activo de una categoría.
     *
     * @param proveedorId proveedor
     * @param razonSocial nombre
     */
    public record ProveedorBasico(Long proveedorId, String razonSocial) {
    }

    /**
     * Bloquea la fila de la empresa hasta el fin de la transacción: dos recálculos de la misma empresa no se cruzan.
     *
     * @param empresaId empresa del contexto
     */
    public void bloquearEmpresa(Long empresaId) {
        jdbc.queryForObject("SELECT id FROM empresa WHERE id = ? FOR UPDATE", Long.class, empresaId);
    }

    /**
     * Proveedores activos (habilitados y no eliminados) que atienden una categoría.
     *
     * @param categoriaId categoría de producto
     * @return proveedores por razón social
     */
    public List<ProveedorBasico> proveedoresActivosDeCategoria(Long categoriaId) {
        Long empresa = EmpresaContexto.requerida();
        return jdbc.query("SELECT p.id, p.razon_social FROM proveedor_categoria pc "
                + "JOIN proveedor p ON p.id = pc.proveedor_id "
                + "JOIN categoria_producto c ON c.id = pc.categoria_producto_id AND c.empresa_id = p.empresa_id "
                + "WHERE pc.categoria_producto_id = ? AND p.empresa_id = ? AND c.empresa_id = ? "
                + "AND p.estado = 'HABILITADO' AND p.eliminado_en IS NULL ORDER BY p.razon_social",
                (rs, n) -> new ProveedorBasico(rs.getLong(1), rs.getString(2)), categoriaId, empresa, empresa);
    }

    /** @return productos activos, no eliminados y que no son servicio, de la empresa */
    public List<UnidadFila> unidades() {
        return jdbc.query("SELECT p.id, p.categoria_producto_id, p.es_agrupador, p.agrupador_id, "
                + "p.plazo_entrega_dias, p.sin_sustituto FROM producto p "
                + "WHERE p.empresa_id = ? AND p.activo = 1 AND p.eliminado_en IS NULL AND p.es_servicio = 0 "
                + "ORDER BY p.id", (rs, n) -> new UnidadFila(rs.getLong(1), rs.getLong(2), rs.getBoolean(3),
                        (Long) rs.getObject(4), (Integer) rs.getObject(5), rs.getBoolean(6)),
                EmpresaContexto.requerida());
    }

    /**
     * Gasto por producto y orden de las órdenes válidas cuya primera versión se emitió en la ventana. Incluye los
     * productos eliminados: su gasto pasado fue real (y alimenta a su agrupador).
     *
     * @param desde primer día
     * @param hasta primer día fuera de la ventana
     * @return una fila por producto y orden
     */
    public List<GastoFila> gastoYCompras(LocalDate desde, LocalDate hasta) {
        Long empresa = EmpresaContexto.requerida();
        return jdbc.query("SELECT l.producto_id, pr.agrupador_id, o.consecutivo, SUM(l.subtotal) "
                + "FROM orden_compra o JOIN orden_compra_linea l ON l.orden_compra_id = o.id "
                + "JOIN producto pr ON pr.id = l.producto_id AND pr.empresa_id = o.empresa_id "
                + "WHERE o.empresa_id = ? AND pr.empresa_id = ? AND o.estado NOT IN " + ORDEN_NO_VALIDA
                + " AND " + EMITIDA + " >= ? AND " + EMITIDA + " < ? "
                + "GROUP BY l.producto_id, pr.agrupador_id, o.consecutivo",
                (rs, n) -> new GastoFila(rs.getLong(1), (Long) rs.getObject(2), rs.getString(3), rs.getBigDecimal(4)),
                empresa, empresa, inicio(desde), inicio(hasta));
    }

    /**
     * Proveedores activos (habilitados y no eliminados) que atienden cada categoría de producto.
     *
     * @return cantidad de proveedores por id de categoría (sin entrada = ninguno)
     */
    public Map<Long, Integer> proveedoresActivosPorCategoria() {
        Long empresa = EmpresaContexto.requerida();
        Map<Long, Integer> mapa = new HashMap<>();
        jdbc.query("SELECT pc.categoria_producto_id, COUNT(DISTINCT p.id) FROM proveedor_categoria pc "
                + "JOIN proveedor p ON p.id = pc.proveedor_id "
                + "JOIN categoria_producto c ON c.id = pc.categoria_producto_id AND c.empresa_id = p.empresa_id "
                + "WHERE p.empresa_id = ? AND c.empresa_id = ? AND p.estado = 'HABILITADO' "
                + "AND p.eliminado_en IS NULL GROUP BY pc.categoria_producto_id",
                rs -> {
                    mapa.put(rs.getLong(1), rs.getInt(2));
                }, empresa, empresa);
        return mapa;
    }

    /**
     * Evaluaciones de proveedor de la ventana, una fila por producto de la orden evaluada.
     *
     * @param desde primer día de la ventana (por la fecha de la evaluación)
     * @return filas distintas por producto y evaluación; sin las evaluaciones sin puntualidad ni cumplimiento
     */
    public List<CumplimientoFila> cumplimientoPorProducto(LocalDate desde) {
        Long empresa = EmpresaContexto.requerida();
        return jdbc.query("SELECT DISTINCT l.producto_id, pr.agrupador_id, e.id, "
                + "(COALESCE(e.puntualidad, 0) + COALESCE(e.cumplimiento_cantidad, 0)) "
                + "/ ((e.puntualidad IS NOT NULL) + (e.cumplimiento_cantidad IS NOT NULL)) "
                + "FROM evaluacion_proveedor e JOIN orden_compra o ON o.id = e.orden_compra_id "
                + "JOIN orden_compra_linea l ON l.orden_compra_id = o.id "
                + "JOIN producto pr ON pr.id = l.producto_id AND pr.empresa_id = o.empresa_id "
                + "WHERE e.empresa_id = ? AND o.empresa_id = ? AND pr.empresa_id = ? AND e.creado_en >= ? "
                + "AND (e.puntualidad IS NOT NULL OR e.cumplimiento_cantidad IS NOT NULL)",
                (rs, n) -> new CumplimientoFila(rs.getLong(1), (Long) rs.getObject(2), rs.getLong(3),
                        rs.getBigDecimal(4)),
                empresa, empresa, empresa, inicio(desde));
    }

    /**
     * Salidas netas por producto y día (Java arma las semanas). Mismos tipos y signos que la rotación; los traslados
     * no cuentan.
     *
     * @param desde primer día
     * @param hasta primer día fuera de la ventana
     * @return una fila por producto y día con movimiento
     */
    public List<SalidaDia> salidasPorDia(LocalDate desde, LocalDate hasta) {
        Long empresa = EmpresaContexto.requerida();
        return jdbc.query("SELECT m.producto_id, DATE(m.creado_en), SUM(" + SIGNO_SALIDA + " * m.cantidad), "
                + "SUM(" + SIGNO_SALIDA + " * m.cantidad * COALESCE(m.costo_unitario, p.costo_promedio, "
                + "p.costo_referencia, 0)) "
                + "FROM movimiento_inventario m JOIN producto p ON p.id = m.producto_id AND p.empresa_id = m.empresa_id "
                + "WHERE m.empresa_id = ? AND p.empresa_id = ? AND m.tipo IN " + TIPOS_SALIDA
                + " AND m.creado_en >= ? AND m.creado_en < ? GROUP BY m.producto_id, DATE(m.creado_en)",
                (rs, n) -> new SalidaDia(rs.getLong(1), rs.getDate(2).toLocalDate(), rs.getBigDecimal(3),
                        rs.getBigDecimal(4)),
                empresa, empresa, inicio(desde), inicio(hasta));
    }

    /**
     * Proveedores habilitados con al menos una orden válida en la ventana, con el promedio de sus evaluaciones y los
     * productos que les compramos.
     *
     * @param desde primer día de la ventana
     * @return proveedores con sus productos, ordenados por razón social
     */
    public List<ProveedorFila> riesgoProveedores(LocalDate desde) {
        Long empresa = EmpresaContexto.requerida();
        record Base(Long id, String razon, int ordenes) {
        }
        List<Base> bases = jdbc.query("SELECT p.id, p.razon_social, COUNT(DISTINCT o.consecutivo) "
                + "FROM proveedor p JOIN orden_compra o ON o.proveedor_id = p.id AND o.empresa_id = p.empresa_id "
                + "WHERE p.empresa_id = ? AND o.empresa_id = ? AND p.estado = 'HABILITADO' AND p.eliminado_en IS NULL "
                + "AND o.estado NOT IN " + ORDEN_NO_VALIDA + " AND " + EMITIDA + " >= ? "
                + "GROUP BY p.id, p.razon_social ORDER BY p.razon_social",
                (rs, n) -> new Base(rs.getLong(1), rs.getString(2), rs.getInt(3)), empresa, empresa, inicio(desde));
        Map<Long, BigDecimal> promedios = new HashMap<>();
        jdbc.query("SELECT e.proveedor_id, (COALESCE(SUM(e.puntualidad), 0) + COALESCE(SUM(e.cumplimiento_cantidad), 0) "
                + "+ COALESCE(SUM(e.incidencias), 0)) / (COUNT(e.puntualidad) + COUNT(e.cumplimiento_cantidad) "
                + "+ COUNT(e.incidencias)) "
                + "FROM evaluacion_proveedor e JOIN proveedor p ON p.id = e.proveedor_id AND p.empresa_id = e.empresa_id "
                + "WHERE e.empresa_id = ? AND p.empresa_id = ? AND e.creado_en >= ? GROUP BY e.proveedor_id "
                + "HAVING COUNT(e.puntualidad) + COUNT(e.cumplimiento_cantidad) + COUNT(e.incidencias) > 0",
                rs -> {
                    promedios.put(rs.getLong(1), rs.getBigDecimal(2));
                }, empresa, empresa, inicio(desde));
        Map<Long, Set<Long>> productos = new HashMap<>();
        jdbc.query("SELECT DISTINCT o.proveedor_id, l.producto_id FROM orden_compra o "
                + "JOIN orden_compra_linea l ON l.orden_compra_id = o.id "
                + "JOIN producto pr ON pr.id = l.producto_id AND pr.empresa_id = o.empresa_id "
                + "WHERE o.empresa_id = ? AND pr.empresa_id = ? AND o.estado NOT IN " + ORDEN_NO_VALIDA
                + " AND " + EMITIDA + " >= ?",
                rs -> {
                    productos.computeIfAbsent(rs.getLong(1), k -> new HashSet<>()).add(rs.getLong(2));
                }, empresa, empresa, inicio(desde));
        return bases.stream().map(b -> new ProveedorFila(b.id(), b.razon(), b.ordenes(), promedios.get(b.id()),
                productos.getOrDefault(b.id(), Set.of()))).toList();
    }

    private static Timestamp inicio(LocalDate dia) {
        return Timestamp.valueOf(dia.atStartOfDay());
    }
}
