package com.proyecto.supply_core.compra.rfq.dto;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.rfq.entity.ChecklistNegociacion;

/**
 * Ítem de la plantilla del checklist de negociación.
 *
 * @param id        id
 * @param cuadrante cuadrante o {@code null} si es general
 * @param item      texto
 * @param orden     posición
 */
public record PlantillaItemResponse(Long id, Cuadrante cuadrante, String item, int orden) {

    /**
     * Convierte la entidad.
     *
     * @param c ítem de la plantilla
     * @return DTO
     */
    public static PlantillaItemResponse of(ChecklistNegociacion c) {
        return new PlantillaItemResponse(c.getId(), c.getCuadrante(), c.getItem(), c.getOrden());
    }
}
