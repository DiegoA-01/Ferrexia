package com.proyecto.supply_core.reporte.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Meta vigente de un indicador de compras (spec 057).
 *
 * @param indicador    código del indicador
 * @param nombre       nombre para mostrar
 * @param unidad       "%" o "días"
 * @param mayorEsMejor si conviene que el valor sea alto
 * @param valorMeta    meta vigente
 * @param propia       {@code true} si la puso la empresa; {@code false} si es la inicial del sistema
 * @param vigenteDesde desde cuándo vale ({@code null} si es la inicial)
 */
public record MetaComprasResponse(String indicador, String nombre, String unidad, boolean mayorEsMejor,
        BigDecimal valorMeta, boolean propia, LocalDateTime vigenteDesde) {
}
