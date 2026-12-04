package com.proyecto.supply_core.reporte.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Nueva meta de un indicador de compras (spec 057).
 *
 * @param valorMeta valor de la meta: entre 0 y 9.999.999,99, con dos decimales como máximo
 */
public record MetaComprasRequest(
        @NotNull @DecimalMin("0") @DecimalMax("9999999.99") @Digits(integer = 7, fraction = 2) BigDecimal valorMeta) {
}
