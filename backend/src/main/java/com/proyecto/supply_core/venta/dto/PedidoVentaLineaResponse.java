package com.proyecto.supply_core.venta.dto;

import java.math.BigDecimal;

/**
 * Línea de un pedido de venta.
 *
 * @param productoId     producto
 * @param codigo         código del producto
 * @param nombre         nombre del producto
 * @param unidadMedidaId unidad
 * @param unidad         código de la unidad
 * @param cantidad       cantidad
 * @param descuentoPct   descuento pedido
 * @param presentacionId presentación pedida (spec 045; {@code null} = unidad)
 */
public record PedidoVentaLineaResponse(Long productoId, String codigo, String nombre, Long unidadMedidaId,
        String unidad, BigDecimal cantidad, BigDecimal descuentoPct, Long presentacionId) {

    /**
     * Línea sin presentación (como antes de la spec 045).
     *
     * @param productoId     producto
     * @param codigo         código
     * @param nombre         nombre
     * @param unidadMedidaId unidad
     * @param unidad         código de la unidad
     * @param cantidad       cantidad
     * @param descuentoPct   descuento
     */
    public PedidoVentaLineaResponse(Long productoId, String codigo, String nombre, Long unidadMedidaId, String unidad,
            BigDecimal cantidad, BigDecimal descuentoPct) {
        this(productoId, codigo, nombre, unidadMedidaId, unidad, cantidad, descuentoPct, null);
    }
}
