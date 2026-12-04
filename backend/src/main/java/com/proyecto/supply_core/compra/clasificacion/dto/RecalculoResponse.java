package com.proyecto.supply_core.compra.clasificacion.dto;

import java.util.Map;

/**
 * Resultado de un recálculo de la clasificación (spec 058).
 *
 * @param unidades      unidades clasificadas (productos simples, generales y variantes)
 * @param porCuadrante  productos de cada cuadrante efectivo (cuenta las correcciones manuales; sin variantes)
 * @param fuentesUnicas unidades críticas con un solo proveedor activo
 * @param nuevasFuentes unidades que pasaron a ser fuente única en este recálculo
 * @param duracionMs    cuánto tardó, en milisegundos
 */
public record RecalculoResponse(int unidades, Map<String, Integer> porCuadrante, int fuentesUnicas,
        int nuevasFuentes, long duracionMs) {
}
