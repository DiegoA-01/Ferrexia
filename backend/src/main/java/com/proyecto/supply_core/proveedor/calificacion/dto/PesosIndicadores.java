package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Los seis pesos para calificar a un proveedor (spec 059), cada uno de 0 a 100 con hasta 2 decimales; los seis de un
 * cuadrante suman exactamente 100 (lo valida el servicio, no la UI).
 *
 * @param puntualidad peso de la puntualidad
 * @param cantidad    peso del cumplimiento de cantidad
 * @param calidad     peso de la calidad
 * @param precio      peso del precio
 * @param respuesta   peso de la rapidez de respuesta
 * @param incidencias peso de la ausencia de incidencias
 */
public record PesosIndicadores(
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal puntualidad,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal cantidad,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal calidad,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal precio,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal respuesta,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal incidencias) {

    /**
     * @return la suma de los seis pesos
     */
    public BigDecimal suma() {
        return puntualidad.add(cantidad).add(calidad).add(precio).add(respuesta).add(incidencias);
    }
}
