package com.proyecto.supply_core.inventario.dto;

import java.util.List;

/**
 * Resultado de un movimiento en lote.
 *
 * @param lineas      cantidad de líneas aplicadas
 * @param movimientos un movimiento por línea, en el orden en que se aplicaron
 */
public record MovimientoLoteResponse(int lineas, List<RegistroMovimientoResponse> movimientos) {
}
