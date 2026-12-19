package com.proyecto.supply_core.security.dto;

/**
 * Una sede de un dueño, tal como se muestra al elegir o al cambiar de sede (spec 065).
 *
 * @param id              id de la empresa (sede)
 * @param nombreComercial nombre comercial de la sede
 * @param estado          estado de su suscripción (por ejemplo {@code ACTIVA} o {@code MOROSA})
 */
public record SedeDuenoResponse(Long id, String nombreComercial, String estado) {
}
