package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Los pesos vigentes de los cuatro cuadrantes y el puntaje mínimo de la empresa.
 *
 * @param pesos         una versión vigente por cuadrante
 * @param puntajeMinimo puntaje mínimo de un proveedor en un periodo (0 a 100)
 */
public record PesosVigentesResponse(List<PesosCalificacionResponse> pesos, BigDecimal puntajeMinimo) {
}
