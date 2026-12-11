package com.proyecto.supply_core.proveedor.calificacion.dto;

import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cierre de un plan de mejora.
 *
 * @param resultado   CUMPLIDO o INCUMPLIDO
 * @param observacion por qué se cierra así
 */
public record PlanMejoraCerrarRequest(
        @NotNull(message = "es obligatorio")
        EstadoPlanMejora resultado,

        @NotBlank(message = "es obligatoria")
        @Size(max = 500, message = "máximo 500 caracteres")
        String observacion) {
}
