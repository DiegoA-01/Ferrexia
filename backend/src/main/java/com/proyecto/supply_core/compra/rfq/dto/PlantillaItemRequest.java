package com.proyecto.supply_core.compra.rfq.dto;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Un ítem de la plantilla del checklist de negociación.
 *
 * @param cuadrante cuadrante al que aplica; {@code null} = ítem general
 * @param item      texto, de 3 a 200 caracteres
 */
public record PlantillaItemRequest(
        Cuadrante cuadrante,

        @NotBlank(message = "es obligatorio")
        @Size(min = 3, max = 200, message = "debe tener entre 3 y 200 caracteres")
        String item) {
}
