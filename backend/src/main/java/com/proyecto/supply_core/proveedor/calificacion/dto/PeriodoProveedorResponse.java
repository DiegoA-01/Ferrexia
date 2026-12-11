package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.proyecto.supply_core.proveedor.calificacion.entity.PeriodoProveedor;

/**
 * Puntaje de un proveedor en un mes (interno).
 *
 * @param id           id
 * @param periodo      primer día del mes
 * @param puntaje      promedio de las evaluaciones del mes
 * @param evaluaciones cuántas evaluaciones entraron
 * @param minimo       mínimo con que se juzgó
 * @param bajoMinimo   si quedó por debajo del mínimo
 */
public record PeriodoProveedorResponse(Long id, LocalDate periodo, BigDecimal puntaje, int evaluaciones,
        BigDecimal minimo, boolean bajoMinimo) {

    /**
     * Convierte la entidad.
     *
     * @param p periodo
     * @return DTO
     */
    public static PeriodoProveedorResponse of(PeriodoProveedor p) {
        return new PeriodoProveedorResponse(p.getId(), p.getPeriodo(), p.getPuntaje(), p.getEvaluaciones(),
                p.getMinimo(), p.isBajoMinimo());
    }
}
