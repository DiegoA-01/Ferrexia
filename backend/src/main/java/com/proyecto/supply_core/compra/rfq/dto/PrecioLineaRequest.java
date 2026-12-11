package com.proyecto.supply_core.compra.rfq.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Precios internos de una línea de la RFQ. {@code null} borra el precio.
 *
 * @param rfqLineaId     línea de la RFQ
 * @param precioObjetivo precio objetivo (mayor que 0, hasta 4 decimales) o {@code null}
 * @param precioMaximo   precio máximo (mayor que 0, hasta 4 decimales, no menor que el objetivo) o {@code null}
 */
public record PrecioLineaRequest(
        @NotNull(message = "es obligatoria")
        @Positive(message = "debe ser un id válido")
        Long rfqLineaId,

        @Positive(message = "debe ser mayor que 0")
        @Digits(integer = 14, fraction = 4, message = "máximo 4 decimales")
        BigDecimal precioObjetivo,

        @Positive(message = "debe ser mayor que 0")
        @Digits(integer = 14, fraction = 4, message = "máximo 4 decimales")
        BigDecimal precioMaximo) {
}
