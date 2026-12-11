package com.proyecto.supply_core.proveedor.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.proyecto.supply_core.proveedor.entity.EvaluacionProveedor;

/**
 * Evaluación de un proveedor en una orden, tal como la ve el propio proveedor en su portal. No lleva el cuadrante ni
 * los pesos con que se calificó (spec 059: son datos internos de la empresa).
 *
 * @param id                   id
 * @param ordenCompraId        orden evaluada
 * @param puntualidad          0–100 o {@code null}
 * @param cumplimientoCantidad 0–100 o {@code null}
 * @param incidencias          0–100 o {@code null}
 * @param calidad              0–100 o {@code null}
 * @param precio               0–100 o {@code null}
 * @param respuesta            0–100 o {@code null}
 * @param score                puntaje de la evaluación o {@code null}
 * @param creadoEn             fecha de la evaluación
 */
public record EvaluacionPortalResponse(Long id, Long ordenCompraId, BigDecimal puntualidad,
        BigDecimal cumplimientoCantidad, BigDecimal incidencias, BigDecimal calidad, BigDecimal precio,
        BigDecimal respuesta, BigDecimal score, LocalDateTime creadoEn) {

    /**
     * Convierte la entidad.
     *
     * @param e evaluación
     * @return DTO sin datos internos
     */
    public static EvaluacionPortalResponse of(EvaluacionProveedor e) {
        return new EvaluacionPortalResponse(e.getId(), e.getOrdenCompraId(), e.getPuntualidad(),
                e.getCumplimientoCantidad(), e.getIncidencias(), e.getCalidad(), e.getPrecio(), e.getRespuesta(),
                e.getScore(), e.getCreadoEn());
    }
}
