package com.proyecto.supply_core.reorden.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.proyecto.supply_core.reorden.enums.EstadoReabastecimiento;

/**
 * Cronograma de compras de los próximos meses: qué se prevé pedir y cuánto costaría, y qué contratos vencen. Todo lo
 * calcula Java a partir del plan de reabastecimiento; la pantalla solo lo muestra.
 *
 * @param hoy   día del cálculo
 * @param meses un renglón por mes, desde el actual (los meses sin nada salen igual, con listas vacías)
 */
public record CronogramaResponse(LocalDate hoy, List<MesCronograma> meses) {

    /**
     * Un mes del cronograma.
     *
     * @param mes            mes como {@code "2026-12"}
     * @param compras        compras previstas del mes, por fecha y nombre
     * @param contratos      contratos activos que vencen en el mes (no suman dinero: no tienen un monto único)
     * @param totalEstimado  suma del valor estimado de las compras que tienen costo, con 2 decimales
     * @param comprasSinCosto cuántas compras del mes no tienen costo y no entran en el total
     */
    public record MesCronograma(String mes, List<CompraPrevista> compras, List<ContratoPorVencer> contratos,
            BigDecimal totalEstimado, int comprasSinCosto) {
    }

    /**
     * Compra prevista de un producto.
     *
     * @param productoId    producto
     * @param codigo        código
     * @param nombre        nombre
     * @param unidad        unidad del producto
     * @param estado        urgencia del producto en el plan
     * @param fecha         último día para pedir (hoy si ya hay que pedir)
     * @param cantidad      cantidad prevista, en la unidad del producto
     * @param costoUnitario costo vigente del producto ({@code null} si no tiene costo)
     * @param valorEstimado cantidad por costo, con 2 decimales ({@code null} si no tiene costo)
     * @param bajoPedido    {@code true} si es CZ y se compra bajo pedido
     */
    public record CompraPrevista(Long productoId, String codigo, String nombre, String unidad,
            EstadoReabastecimiento estado, LocalDate fecha, BigDecimal cantidad, BigDecimal costoUnitario,
            BigDecimal valorEstimado, boolean bajoPedido) {
    }

    /**
     * Contrato activo que está por vencer.
     *
     * @param contratoId    contrato
     * @param numero        número del contrato
     * @param proveedor     razón social del proveedor
     * @param vigenteHasta  último día de vigencia
     * @param diasRestantes días de calendario desde hoy hasta ese día
     */
    public record ContratoPorVencer(Long contratoId, String numero, String proveedor, LocalDate vigenteHasta,
            long diasRestantes) {
    }
}
