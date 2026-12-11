package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;

/**
 * Cambio del puntaje mínimo de un proveedor.
 *
 * @param puntajeMinimo nuevo mínimo, de 0 a 100 con hasta 2 decimales
 */
public record MinimoRequest(@NotNull BigDecimal puntajeMinimo) {
}
