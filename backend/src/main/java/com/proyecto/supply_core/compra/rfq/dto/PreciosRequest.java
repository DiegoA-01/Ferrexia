package com.proyecto.supply_core.compra.rfq.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * Cambio de los precios internos de varias líneas de una RFQ.
 *
 * @param lineas precios por línea (hasta 200)
 */
public record PreciosRequest(
        @NotEmpty(message = "es obligatoria")
        @Size(max = 200, message = "máximo 200 líneas")
        List<@jakarta.validation.constraints.NotNull(message = "no puede estar vacía") @Valid PrecioLineaRequest> lineas) {
}
