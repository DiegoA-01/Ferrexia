package com.proyecto.supply_core.proveedor.calificacion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Apertura manual de un plan de mejora.
 *
 * @param hallazgo qué hay que mejorar (también es lo que se le comunica al proveedor, recortado a 300)
 */
public record PlanMejoraAbrirRequest(
        @NotBlank(message = "es obligatorio")
        @Size(max = 1000, message = "máximo 1000 caracteres")
        String hallazgo) {
}
