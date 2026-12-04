package com.proyecto.supply_core.compra.clasificacion.dto;

import java.math.BigDecimal;

/**
 * Umbrales vigentes de la clasificación de productos de la empresa (spec 058).
 *
 * @param impacto          porcentaje acumulado de gasto con impacto alto
 * @param riesgo           puntaje de riesgo desde el cual es alto
 * @param xyzX             coeficiente de variación bajo el cual la demanda es X
 * @param xyzZ             coeficiente de variación sobre el cual la demanda es Z
 * @param minEstrategico   proveedores mínimos de un producto estratégico
 * @param minApalancado    proveedores mínimos de un producto apalancado
 * @param minCuelloBotella proveedores mínimos de un producto cuello de botella
 * @param minRutinario     proveedores mínimos de un producto rutinario
 * @param nota             aviso de cuándo se aplican los cambios
 */
public record UmbralesResponse(BigDecimal impacto, BigDecimal riesgo, BigDecimal xyzX, BigDecimal xyzZ,
        int minEstrategico, int minApalancado, int minCuelloBotella, int minRutinario, String nota) {
}
