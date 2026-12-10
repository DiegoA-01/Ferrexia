package com.proyecto.supply_core.empresa.dto;

import java.time.LocalDate;
import java.util.List;

import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.Situacion;

/**
 * Lo que la empresa del usuario puede usar hoy, para que el frontend muestre solo los módulos contratados y avise si la
 * suscripción está en mora.
 *
 * @param estado      estado de la suscripción
 * @param plan        código del plan
 * @param modulos     códigos de los módulos activos, ordenados
 * @param vencimiento fecha de vencimiento con los días que quedan: solo si la sesión es del Dueño
 *                    ({@code ADMIN_SISTEMA}) y la suscripción está por vencer o en gracia; si no, {@code null}
 */
public record ModulosEmpresaResponse(EstadoSuscripcion estado, String plan, List<String> modulos,
        Vencimiento vencimiento) {

    /**
     * Aviso de vencimiento para el Dueño de la empresa (spec 061); los días los calcula el servidor.
     *
     * @param venceEn        primer día sin servicio pagado
     * @param situacion      POR_VENCER o EN_GRACIA
     * @param graciaHasta    último día para pagar
     * @param diasParaVencer días que faltan para vencer (0 el día del vencimiento, negativo si ya venció)
     */
    public record Vencimiento(LocalDate venceEn, Situacion situacion, LocalDate graciaHasta, long diasParaVencer) {
    }
}
