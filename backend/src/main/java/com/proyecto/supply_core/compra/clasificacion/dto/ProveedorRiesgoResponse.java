package com.proyecto.supply_core.compra.clasificacion.dto;

import java.math.BigDecimal;

/**
 * Riesgo de un proveedor: probabilidad de falla por impacto de perderlo (spec 058).
 *
 * @param proveedorId        proveedor
 * @param razonSocial        nombre
 * @param ordenes            órdenes válidas en 12 meses
 * @param promedioEvaluacion promedio de sus evaluaciones (0 a 100); {@code null} sin evaluaciones
 * @param probabilidad       1 (baja) a 3 (alta)
 * @param impacto            1 (productos rutinarios) a 3 (productos críticos)
 * @param riesgo             probabilidad por impacto (1 a 9)
 * @param nivel              ALTO, MEDIO o BAJO
 */
public record ProveedorRiesgoResponse(Long proveedorId, String razonSocial, int ordenes,
        BigDecimal promedioEvaluacion, int probabilidad, int impacto, int riesgo, String nivel) {
}
