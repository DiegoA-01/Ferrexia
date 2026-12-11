package com.proyecto.supply_core.proveedor.calificacion.dto;

/**
 * Resultado de procesar un mes.
 *
 * @param periodo               mes procesado, como {@code 2026-11}
 * @param proveedores           proveedores con periodo nuevo
 * @param bajoMinimo            cuántos quedaron bajo el mínimo
 * @param planesAbiertos        planes de mejora abiertos
 * @param marcadosEnObservacion proveedores que pasaron a observación
 * @param observacionesQuitadas proveedores que salieron solos de la observación
 */
public record ProcesoPeriodoResponse(String periodo, int proveedores, int bajoMinimo, int planesAbiertos,
        int marcadosEnObservacion, int observacionesQuitadas) {
}
