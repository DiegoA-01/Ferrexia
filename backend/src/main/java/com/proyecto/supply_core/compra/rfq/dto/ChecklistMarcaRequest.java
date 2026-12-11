package com.proyecto.supply_core.compra.rfq.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Marca o desmarca un ítem del checklist de negociación.
 *
 * @param cumplido {@code true} si el ítem se cumplió
 */
public record ChecklistMarcaRequest(@NotNull(message = "es obligatorio") Boolean cumplido) {
}
