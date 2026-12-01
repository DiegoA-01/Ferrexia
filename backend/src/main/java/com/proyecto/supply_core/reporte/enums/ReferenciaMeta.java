package com.proyecto.supply_core.reporte.enums;

/** Con qué se compara el avance de ventas en el medidor del tablero (spec 040). */
public enum ReferenciaMeta {
    /** La meta diaria que el Dueño configuró. */
    META,
    /** El promedio diario de ventas de los últimos 30 días (cuando no hay meta). */
    PROMEDIO
}
