package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.time.LocalDateTime;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.calificacion.entity.RevisionProveedor;
import com.proyecto.supply_core.proveedor.enums.PercepcionProveedor;

/**
 * Revisión de un proveedor (interna).
 *
 * @param id          id
 * @param proveedorId proveedor
 * @param cuadrante   cuadrante crítico del proveedor al revisar o {@code null}
 * @param percepcion  percepción registrada o {@code null}
 * @param nota        nota de la revisión
 * @param usuarioId   quien revisó
 * @param creadoEn    cuándo
 */
public record RevisionResponse(Long id, Long proveedorId, Cuadrante cuadrante, PercepcionProveedor percepcion,
        String nota, Long usuarioId, LocalDateTime creadoEn) {

    /**
     * Convierte la entidad.
     *
     * @param r revisión
     * @return DTO
     */
    public static RevisionResponse of(RevisionProveedor r) {
        return new RevisionResponse(r.getId(), r.getProveedorId(), r.getCuadrante(), r.getPercepcion(), r.getNota(),
                r.getUsuarioId(), r.getCreadoEn());
    }
}
