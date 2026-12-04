package com.proyecto.supply_core.compra.clasificacion.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;

/**
 * Umbrales de la clasificación de productos de la empresa (spec 058). Los rangos los valida el servicio
 * ({@code UMBRAL_INVALIDO}).
 *
 * @param impacto          porcentaje acumulado de gasto con impacto alto (50 a 95)
 * @param riesgo           puntaje de riesgo desde el cual es alto (1 a 99)
 * @param xyzX             coeficiente de variación bajo el cual la demanda es X (mayor que 0 y menor que Z)
 * @param xyzZ             coeficiente de variación sobre el cual la demanda es Z (hasta 5)
 * @param minEstrategico   proveedores mínimos de un producto estratégico (1 a 10)
 * @param minApalancado    proveedores mínimos de un producto apalancado (1 a 10)
 * @param minCuelloBotella proveedores mínimos de un producto cuello de botella (1 a 10)
 * @param minRutinario     proveedores mínimos de un producto rutinario (1 a 10)
 */
public record UmbralesRequest(
        @NotNull(message = "es obligatorio") BigDecimal impacto,
        @NotNull(message = "es obligatorio") BigDecimal riesgo,
        @NotNull(message = "es obligatorio") BigDecimal xyzX,
        @NotNull(message = "es obligatorio") BigDecimal xyzZ,
        @NotNull(message = "es obligatorio") Integer minEstrategico,
        @NotNull(message = "es obligatorio") Integer minApalancado,
        @NotNull(message = "es obligatorio") Integer minCuelloBotella,
        @NotNull(message = "es obligatorio") Integer minRutinario) {
}
