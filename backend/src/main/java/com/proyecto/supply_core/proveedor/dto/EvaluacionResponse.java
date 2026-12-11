package com.proyecto.supply_core.proveedor.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.entity.EvaluacionProveedor;

/**
 * Evaluación de un proveedor en una orden (vista interna de compras). Indicador {@code null} = sin datos. El portal del
 * proveedor usa {@link EvaluacionPortalResponse}, que no lleva el cuadrante.
 *
 * @param id                   id
 * @param ordenCompraId        orden evaluada
 * @param puntualidad          0–100 o {@code null}
 * @param cumplimientoCantidad 0–100 o {@code null}
 * @param incidencias          0–100 o {@code null}
 * @param calidad              0–100 o {@code null}
 * @param precio               0–100 o {@code null}
 * @param respuesta            0–100 o {@code null}
 * @param score                puntaje de la evaluación (ponderado por cuadrante o promedio simple) o {@code null}
 * @param creadoEn             fecha de la evaluación
 * @param cuadrante            cuadrante más crítico de la orden con que se calificó (spec 059) o {@code null}
 * @param ponderada            {@code true} si el score usó los pesos del cuadrante; {@code false} si fue el promedio
 *                             simple
 */
public record EvaluacionResponse(Long id, Long ordenCompraId, BigDecimal puntualidad, BigDecimal cumplimientoCantidad,
        BigDecimal incidencias, BigDecimal calidad, BigDecimal precio, BigDecimal respuesta, BigDecimal score,
        LocalDateTime creadoEn, Cuadrante cuadrante, boolean ponderada) {

    /**
     * Convierte la entidad.
     *
     * @param e evaluación
     * @return DTO
     */
    public static EvaluacionResponse of(EvaluacionProveedor e) {
        return new EvaluacionResponse(e.getId(), e.getOrdenCompraId(), e.getPuntualidad(), e.getCumplimientoCantidad(),
                e.getIncidencias(), e.getCalidad(), e.getPrecio(), e.getRespuesta(), e.getScore(), e.getCreadoEn(),
                e.getCuadrante(), e.getPesosCalificacionId() != null);
    }
}
