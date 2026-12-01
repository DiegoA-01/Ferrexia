package com.proyecto.supply_core.reporte.enums;

/** Periodo que muestra el tablero de ventas (spec 040): hoy, la semana en curso (desde el lunes) o el mes en curso. */
public enum PeriodoTablero {
    /** Solo hoy; la gráfica va por hora. */
    HOY,
    /** Del lunes a hoy; la gráfica va por día. */
    SEMANA,
    /** Del primer día del mes a hoy; la gráfica va por día. */
    MES
}
