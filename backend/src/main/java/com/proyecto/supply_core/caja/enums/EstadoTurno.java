package com.proyecto.supply_core.caja.enums;

import java.util.EnumSet;
import java.util.Set;

/** Estado de un turno de caja. */
public enum EstadoTurno {
    /** El cajero está vendiendo; el esperado no se le muestra. */
    ABIERTO,
    /**
     * El cajero empezó el prearqueo (spec 066): no se vende ni se mueve dinero; caja y cajero siguen ocupados hasta el
     * arqueo final.
     */
    EN_ARQUEO,
    /** Se contó y se guardó la diferencia; si pasó la tolerancia, espera la aprobación de un supervisor. */
    CERRADO,
    /** Un supervisor explicó y aprobó la diferencia que pasó la tolerancia. */
    APROBADO;

    /** Estados en los que el turno sigue ocupando su caja y a su cajero: {@code ABIERTO} y {@code EN_ARQUEO}. */
    public static final Set<EstadoTurno> VIGENTES = Set.copyOf(EnumSet.of(ABIERTO, EN_ARQUEO));

    /** Estados del turno ya terminado: {@code CERRADO} y {@code APROBADO}. */
    public static final Set<EstadoTurno> CERRADOS = Set.copyOf(EnumSet.of(CERRADO, APROBADO));

    /**
     * Dice si el turno sigue ocupando su caja y a su cajero.
     *
     * @return {@code true} si es {@code ABIERTO} o {@code EN_ARQUEO}
     */
    public boolean esVigente() {
        return VIGENTES.contains(this);
    }

    /**
     * Dice si el turno ya terminó (arqueo final hecho).
     *
     * @return {@code true} si es {@code CERRADO} o {@code APROBADO}
     */
    public boolean esCerrado() {
        return CERRADOS.contains(this);
    }
}
