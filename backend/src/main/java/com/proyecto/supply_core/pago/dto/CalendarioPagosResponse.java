package com.proyecto.supply_core.pago.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Calendario de pagos a proveedores (spec 057): facturas con saldo, agrupadas por semana de vencimiento.
 *
 * @param totalPendiente saldo de todas las facturas
 * @param totalVencido   saldo de las que ya vencieron
 * @param semanas        semanas en orden
 */
public record CalendarioPagosResponse(BigDecimal totalPendiente, BigDecimal totalVencido, List<SemanaPagos> semanas) {

    /**
     * Facturas que vencen en una semana.
     *
     * @param inicio   lunes de la semana
     * @param total    saldo que vence esa semana
     * @param facturas facturas, por fecha de vencimiento
     */
    public record SemanaPagos(LocalDate inicio, BigDecimal total, List<FacturaPorPagar> facturas) {
    }

    /**
     * Factura con saldo por pagar.
     *
     * @param numero       número de la factura
     * @param orden        consecutivo de la orden
     * @param proveedor    razón social del proveedor
     * @param fechaFactura fecha de la factura
     * @param plazoDias    plazo de pago pactado (o el de por defecto)
     * @param vence        fecha de la factura más el plazo
     * @param total        total facturado
     * @param saldo        lo que falta pagar
     * @param vencida      {@code true} si ya pasó la fecha de vencimiento
     */
    public record FacturaPorPagar(String numero, String orden, String proveedor, LocalDate fechaFactura,
            int plazoDias, LocalDate vence, BigDecimal total, BigDecimal saldo, boolean vencida) {
    }
}
