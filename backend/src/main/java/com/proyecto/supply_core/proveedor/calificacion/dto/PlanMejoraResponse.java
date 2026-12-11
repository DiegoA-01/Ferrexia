package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.proyecto.supply_core.proveedor.calificacion.entity.PlanMejora;
import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;

/**
 * Plan de mejora de un proveedor (vista interna: el hallazgo puede nombrar el mínimo).
 *
 * @param id                   id
 * @param proveedorId          proveedor
 * @param proveedorRazonSocial nombre del proveedor (en las listas; puede ser {@code null})
 * @param periodoProveedorId   periodo que lo originó o {@code null} si lo abrió una persona
 * @param hallazgo             hallazgo interno
 * @param aMejorar             lo que se le comunica al proveedor: sus indicadores más bajos
 * @param accion               acción acordada
 * @param responsableUsuarioId responsable en la empresa
 * @param fechaCompromiso      fecha de compromiso
 * @param estado               estado
 * @param comunicadoEn         cuándo se comunicó al proveedor
 * @param observacionCierre    observación al cerrarlo
 * @param creadoEn             cuándo se abrió
 * @param creadoPorUsuarioId   quien lo abrió ({@code null} = el sistema)
 * @param cerradoEn            cuándo se cerró
 * @param cerradoPorUsuarioId  quien lo cerró
 */
public record PlanMejoraResponse(Long id, Long proveedorId, String proveedorRazonSocial, Long periodoProveedorId,
        String hallazgo, String aMejorar, String accion, Long responsableUsuarioId, LocalDate fechaCompromiso,
        EstadoPlanMejora estado, LocalDateTime comunicadoEn, String observacionCierre, LocalDateTime creadoEn,
        Long creadoPorUsuarioId, LocalDateTime cerradoEn, Long cerradoPorUsuarioId) {

    /**
     * Convierte la entidad.
     *
     * @param p                   plan
     * @param proveedorRazonSocial nombre del proveedor o {@code null}
     * @return DTO
     */
    public static PlanMejoraResponse of(PlanMejora p, String proveedorRazonSocial) {
        return new PlanMejoraResponse(p.getId(), p.getProveedorId(), proveedorRazonSocial, p.getPeriodoProveedorId(),
                p.getHallazgo(), p.getAMejorar(), p.getAccion(), p.getResponsableUsuarioId(), p.getFechaCompromiso(),
                p.getEstado(), p.getComunicadoEn(), p.getObservacionCierre(), p.getCreadoEn(),
                p.getCreadoPorUsuarioId(), p.getCerradoEn(), p.getCerradoPorUsuarioId());
    }
}
