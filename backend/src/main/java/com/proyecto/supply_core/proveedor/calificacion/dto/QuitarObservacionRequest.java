package com.proyecto.supply_core.proveedor.calificacion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Quitar a mano la marca "en observación" de un proveedor.
 *
 * @param motivo por qué se quita (mínimo 10 caracteres)
 */
public record QuitarObservacionRequest(
        @NotBlank(message = "es obligatorio")
        @Size(min = 10, max = 300, message = "debe tener entre 10 y 300 caracteres")
        String motivo) {
}
