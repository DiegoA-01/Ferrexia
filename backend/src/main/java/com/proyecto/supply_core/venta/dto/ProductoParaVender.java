package com.proyecto.supply_core.venta.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Producto encontrado al buscar para vender: lo que el cajero o el vendedor necesita, sin costos ni márgenes ni el
 * precio mínimo (esos los controla el backend al cobrar).
 *
 * @param productoId            producto
 * @param codigo                código
 * @param codigoBarras          código de barras o {@code null}
 * @param nombre                nombre
 * @param unidadMedidaId        unidad del producto
 * @param unidad                código de la unidad
 * @param porcentajeImpuesto    tarifa de impuesto o {@code null} si no tiene
 * @param precioIncluyeImpuesto si el precio ya trae el impuesto
 * @param precio                precio vigente en la unidad del producto, o {@code null} si no tiene
 * @param otrasUnidades         precios vigentes en otras unidades (por ejemplo la caja)
 * @param stock                 existencias en la bodega pedida (o en todas si no se pidió una)
 * @param presentaciones        presentaciones activas con su precio (spec 045)
 * @param presentacionLeida     presentación cuyo código de barras se leyó ({@code null} si se leyó el del producto)
 */
public record ProductoParaVender(Long productoId, String codigo, String codigoBarras, String nombre,
        Long unidadMedidaId, String unidad, BigDecimal porcentajeImpuesto, boolean precioIncluyeImpuesto,
        BigDecimal precio, List<PrecioEnUnidad> otrasUnidades, BigDecimal stock, List<PresentacionParaVender> presentaciones,
        Long presentacionLeida) {

    /**
     * Sin presentaciones (como antes de la spec 045).
     *
     * @param productoId            producto
     * @param codigo                código
     * @param codigoBarras          código de barras
     * @param nombre                nombre
     * @param unidadMedidaId        unidad
     * @param unidad                código de la unidad
     * @param porcentajeImpuesto    impuesto
     * @param precioIncluyeImpuesto si el precio incluye el impuesto
     * @param precio                precio en la unidad
     * @param otrasUnidades         precios en otras unidades
     * @param stock                 existencias
     */
    public ProductoParaVender(Long productoId, String codigo, String codigoBarras, String nombre, Long unidadMedidaId,
            String unidad, BigDecimal porcentajeImpuesto, boolean precioIncluyeImpuesto, BigDecimal precio,
            List<PrecioEnUnidad> otrasUnidades, BigDecimal stock) {
        this(productoId, codigo, codigoBarras, nombre, unidadMedidaId, unidad, porcentajeImpuesto, precioIncluyeImpuesto,
                precio, otrasUnidades, stock, List.of(), null);
    }

    /**
     * Presentación que se puede vender (spec 045).
     *
     * @param id           presentación
     * @param nombre       por ejemplo "Caja de 50"
     * @param cantidad     unidades del producto que trae
     * @param precio       precio de una presentación en la lista ({@code null} si no hay con qué calcularlo)
     * @param codigoBarras código de barras propio
     */
    public record PresentacionParaVender(Long id, String nombre, BigDecimal cantidad, BigDecimal precio,
            String codigoBarras) {
    }

    /**
     * Precio vigente en otra unidad.
     *
     * @param unidadMedidaId unidad
     * @param unidad         código de la unidad
     * @param precio         precio
     */
    public record PrecioEnUnidad(Long unidadMedidaId, String unidad, BigDecimal precio) {
    }
}
