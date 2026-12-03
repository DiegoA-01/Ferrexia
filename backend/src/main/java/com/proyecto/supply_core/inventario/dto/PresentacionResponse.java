package com.proyecto.supply_core.inventario.dto;

import java.math.BigDecimal;

/**
 * Presentación con sus valores calculados en el servidor (spec 045).
 *
 * @param id                id
 * @param productoId        producto
 * @param nombre            nombre
 * @param cantidad          unidades del producto que trae
 * @param codigoBarras      código de barras propio
 * @param precioVenta       precio propio ({@code null} si no tiene)
 * @param precioUnidad      precio vigente de una unidad del producto en la lista General ({@code null} si no tiene)
 * @param precioSugerido    precio de la unidad × cantidad ({@code null} si la unidad no tiene precio)
 * @param precioEfectivo    lo que se cobra: el propio o, si no tiene, el sugerido
 * @param valorPorUnidad    precio efectivo ÷ cantidad (cuánto sale cada unidad comprando la presentación)
 * @param costoPresentacion costo de referencia del producto × cantidad ({@code null} si no tiene costo)
 * @param activo            si se puede usar
 */
public record PresentacionResponse(Long id, Long productoId, String nombre, BigDecimal cantidad, String codigoBarras,
        BigDecimal precioVenta, BigDecimal precioUnidad, BigDecimal precioSugerido, BigDecimal precioEfectivo,
        BigDecimal valorPorUnidad, BigDecimal costoPresentacion, boolean activo) {
}
