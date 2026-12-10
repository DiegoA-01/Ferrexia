package com.proyecto.supply_core.plataforma.enums;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Estado de un pago de suscripción (ENUM de {@code pago_suscripcion.estado}). Solo RECIBIDO extiende el vencimiento.
 * <pre>
 * PENDIENTE ⇄ EN_PROCESO → RECIBIDO
 * PENDIENTE, EN_PROCESO o RECIBIDO → ANULADO (con motivo)
 * </pre>
 */
public enum EstadoPagoSuscripcion {
    /** Registrado, aún no recibido. */
    PENDIENTE,
    /** Registrado, en trámite. */
    EN_PROCESO,
    /** Recibido: ya extendió el vencimiento. */
    RECIBIDO,
    /** Anulado con motivo; no se reabre. */
    ANULADO;

    /** Cambios de estado permitidos (la anulación va aparte, con motivo). */
    private static final Map<EstadoPagoSuscripcion, Set<EstadoPagoSuscripcion>> TRANSICIONES = Map.of(
            PENDIENTE, EnumSet.of(EN_PROCESO, RECIBIDO),
            EN_PROCESO, EnumSet.of(PENDIENTE, RECIBIDO));

    /**
     * Indica si se puede pasar de este estado al destino (sin contar la anulación).
     *
     * @param destino estado al que se quiere pasar
     * @return {@code true} si la transición está permitida
     */
    public boolean puedePasarA(EstadoPagoSuscripcion destino) {
        return TRANSICIONES.getOrDefault(this, Set.of()).contains(destino);
    }
}
