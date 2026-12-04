package com.proyecto.supply_core.recepcion.dto;

import java.time.LocalDate;

/**
 * Orden que pasó su fecha de entrega sin recibirse completa (spec 057).
 *
 * @param ordenId       id de la versión vigente
 * @param consecutivo   consecutivo de la orden
 * @param proveedor     razón social del proveedor
 * @param estado        estado de la orden
 * @param fechaEsperada fecha de entrega esperada
 * @param diasAtraso    días calendario desde la fecha esperada hasta hoy
 */
public record EntregaAtrasada(Long ordenId, String consecutivo, String proveedor, String estado,
        LocalDate fechaEsperada, long diasAtraso) {
}
