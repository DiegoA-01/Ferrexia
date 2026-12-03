package com.proyecto.supply_core.inventario.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Alta o edición de una presentación (spec 045).
 *
 * @param nombre       por ejemplo "Caja de 50"
 * @param cantidad     unidades del producto que trae
 * @param codigoBarras código de barras propio (opcional)
 * @param precioVenta  precio propio de la presentación (opcional; vacío = precio de la unidad × cantidad)
 */
public record PresentacionRequest(
        @NotBlank(message = "es obligatorio")
        @Size(max = 60, message = "máximo 60 caracteres")
        String nombre,

        @NotNull(message = "es obligatoria")
        @DecimalMin(value = "0.0001", message = "debe ser mayor que cero")
        @Digits(integer = 14, fraction = 4, message = "máximo 14 enteros y 4 decimales")
        BigDecimal cantidad,

        @Size(max = 60, message = "máximo 60 caracteres")
        String codigoBarras,

        @Positive(message = "debe ser mayor que cero")
        @Digits(integer = 16, fraction = 2, message = "máximo 16 enteros y 2 decimales")
        BigDecimal precioVenta) {
}
