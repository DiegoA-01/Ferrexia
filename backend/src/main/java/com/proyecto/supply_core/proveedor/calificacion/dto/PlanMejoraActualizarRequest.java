package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Acción, responsable y fecha de compromiso de un plan de mejora.
 *
 * @param accion               acción acordada
 * @param responsableUsuarioId usuario de la empresa responsable
 * @param fechaCompromiso      fecha de compromiso (hoy o futura)
 */
public record PlanMejoraActualizarRequest(
        @Size(max = 1000, message = "máximo 1000 caracteres")
        String accion,

        @Positive(message = "debe ser un id válido")
        Long responsableUsuarioId,

        LocalDate fechaCompromiso) {
}
