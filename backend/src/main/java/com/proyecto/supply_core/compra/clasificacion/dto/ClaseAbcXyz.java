package com.proyecto.supply_core.compra.clasificacion.dto;

/**
 * Clases ABC y XYZ vigentes de un producto (spec 058); las usa el reabastecimiento.
 *
 * @param abc A, B o C
 * @param xyz X, Y o Z; {@code null} si no tuvo salidas
 */
public record ClaseAbcXyz(String abc, String xyz) {
}
