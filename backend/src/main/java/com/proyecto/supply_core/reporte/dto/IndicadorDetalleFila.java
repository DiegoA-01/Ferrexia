package com.proyecto.supply_core.reporte.dto;

import java.math.BigDecimal;

/**
 * Una fila del detalle de un indicador de compras (spec 057): la orden, solicitud o factura que lo explica.
 *
 * @param referencia  consecutivo de la orden o número de la factura
 * @param proveedor   razón social del proveedor
 * @param descripcion qué pasó, en palabras
 * @param valor       cifra de la fila (días, pesos ahorrados o subtotal, según el indicador)
 * @param cumple      {@code true} si la fila ayuda a cumplir la meta; {@code null} si no aplica
 */
public record IndicadorDetalleFila(String referencia, String proveedor, String descripcion, BigDecimal valor,
        Boolean cumple) {
}
