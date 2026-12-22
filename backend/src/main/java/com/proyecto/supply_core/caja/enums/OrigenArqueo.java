package com.proyecto.supply_core.caja.enums;

/** Quién hizo un intento de conteo del arqueo de un turno (spec 066). */
public enum OrigenArqueo {
    /** El cajero del turno, o quien lo terminó con el permiso de turnos ajenos: tiene como máximo tres intentos. */
    CAJERO,
    /** Un supervisor que recuenta un turno "Por aprobar"; no cambia la diferencia registrada. */
    SUPERVISOR
}
