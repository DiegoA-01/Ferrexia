package com.proyecto.supply_core.compra.rfq.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Plantilla completa del checklist de negociación: reemplaza toda la lista.
 *
 * @param items ítems en el orden en que se copian (hasta 50)
 */
public record PlantillaRequest(
        @NotNull(message = "es obligatoria")
        @Size(max = 50, message = "máximo 50 ítems")
        List<@NotNull(message = "no puede estar vacío") @Valid PlantillaItemRequest> items) {
}
