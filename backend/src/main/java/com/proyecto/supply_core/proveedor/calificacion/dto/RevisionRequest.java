package com.proyecto.supply_core.proveedor.calificacion.dto;

import com.proyecto.supply_core.proveedor.enums.PercepcionProveedor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Revisión de un proveedor del calendario de evaluaciones.
 *
 * @param nota       lo que se encontró
 * @param percepcion percepción de la empresa; solo en proveedores estratégicos o de cuello de botella
 */
public record RevisionRequest(
        @NotBlank(message = "es obligatoria")
        @Size(max = 1000, message = "máximo 1000 caracteres")
        String nota,

        PercepcionProveedor percepcion) {
}
