package com.proyecto.supply_core.caja.dto;

import jakarta.validation.constraints.Size;

/**
 * Arqueo final (spec 066): el cajero cierra el turno con el último conteo del prearqueo.
 *
 * @param observacion      nota del cierre, opcional (si falta, se usa la del último intento)
 * @param aceptoDiferencia {@code true} para cerrar con algún medio que no cuadra: el turno queda "Por aprobar" (P4)
 */
public record ArqueoFinalRequest(
        @Size(max = 500, message = "máximo 500 caracteres") String observacion,
        boolean aceptoDiferencia) {
}
