package com.proyecto.supply_core.compra.clasificacion.dto;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Corrección manual del cuadrante de un producto (spec 058). Una persona decide y debe decir por qué.
 *
 * @param cuadrante     cuadrante elegido
 * @param justificacion motivo de la corrección (10 a 500 caracteres)
 */
public record CorreccionRequest(
        @NotNull(message = "es obligatorio") Cuadrante cuadrante,
        @NotBlank(message = "es obligatoria") @Size(min = 10, max = 500, message = "debe tener de 10 a 500 caracteres")
        String justificacion) {
}
