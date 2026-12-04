package com.proyecto.supply_core.reporte.dto;

import java.util.List;

/**
 * Indicadores de compras de un mes (spec 057).
 *
 * @param mes         mes calculado (aaaa-mm)
 * @param indicadores uno por indicador, en orden fijo
 */
public record IndicadoresComprasResponse(String mes, List<IndicadorComprasFila> indicadores) {
}
