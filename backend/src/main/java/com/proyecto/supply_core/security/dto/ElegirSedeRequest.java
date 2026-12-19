package com.proyecto.supply_core.security.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Cuerpo de {@code POST /api/auth/sedes/elegir}: el comprobante recibido al ingresar y la sede escogida (spec 065).
 *
 * @param comprobante JWT de elección de sede
 * @param empresaId   sede a la que entra
 */
public record ElegirSedeRequest(
        @NotBlank(message = "es obligatorio")
        String comprobante,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser un id válido")
        Long empresaId) {
}
