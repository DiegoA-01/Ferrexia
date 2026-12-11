package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.time.LocalDateTime;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.calificacion.entity.PesosCalificacion;

/**
 * Una versión de los pesos para calificar proveedores.
 *
 * @param id           id de la versión
 * @param cuadrante    cuadrante al que aplica
 * @param pesos        los seis pesos
 * @param activo       si es la versión vigente
 * @param vigenteDesde desde cuándo rige
 * @param vigenteHasta hasta cuándo rigió ({@code null} si es la vigente)
 * @param usuarioId    quien la creó ({@code null} si es la siembra)
 */
public record PesosCalificacionResponse(Long id, Cuadrante cuadrante, PesosIndicadores pesos, boolean activo,
        LocalDateTime vigenteDesde, LocalDateTime vigenteHasta, Long usuarioId) {

    /**
     * Convierte la entidad.
     *
     * @param p versión de pesos
     * @return DTO
     */
    public static PesosCalificacionResponse of(PesosCalificacion p) {
        return new PesosCalificacionResponse(p.getId(), p.getCuadrante(), p.pesos(), p.isActivo(), p.getVigenteDesde(),
                p.getVigenteHasta(), p.getUsuarioId());
    }
}
