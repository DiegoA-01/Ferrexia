package com.proyecto.supply_core.compra.clasificacion.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;

/**
 * Detalle de la clasificación de un producto (spec 058): los factores con sus puntos, la historia y los proveedores
 * activos de su categoría.
 *
 * @param fila                datos de la clasificación vigente
 * @param agrupadorId         producto general del que es variante, si lo es
 * @param sinSustituto        el producto está marcado sin sustituto o importado
 * @param justificacionManual motivo de la corrección manual, si la hay
 * @param manualEn            cuándo se corrigió
 * @param manualUsuarioId     quién corrigió
 * @param objetivo            qué se busca con los productos de su cuadrante
 * @param estrategia          cómo se compran
 * @param accion              qué hacer primero
 * @param factores            los cuatro factores del riesgo con sus puntos (vacío en una variante)
 * @param historia            las últimas 24 versiones, la más reciente primero
 * @param proveedores         proveedores activos de la categoría del producto
 */
public record ClasificacionDetalle(ClasificacionFila fila, Long agrupadorId, boolean sinSustituto,
        String justificacionManual, LocalDateTime manualEn, Long manualUsuarioId, String objetivo, String estrategia,
        String accion, List<FactorRiesgo> factores, List<VersionClasificacion> historia,
        List<ProveedorCategoria> proveedores) {

    /**
     * Un factor del riesgo de suministro.
     *
     * @param codigo clave del factor
     * @param nombre nombre para la pantalla
     * @param dato   el dato que se evaluó, ya escrito
     * @param puntos puntos que suma al riesgo
     */
    public record FactorRiesgo(String codigo, String nombre, String dato, BigDecimal puntos) {
    }

    /**
     * Una versión de la clasificación.
     *
     * @param calculadoEn        cuándo se calculó
     * @param cuadranteCalculado cuadrante calculado
     * @param cuadranteManual    cuadrante manual
     * @param cuadrante          cuadrante que contaba
     * @param claseAbc           clase ABC
     * @param claseXyz           clase XYZ
     * @param puntajeRiesgo      puntaje de riesgo
     * @param vigente            es la versión vigente
     * @param usuarioId          quien pidió el recálculo o la corrección; {@code null} si fue la tarea programada
     */
    public record VersionClasificacion(LocalDateTime calculadoEn, Cuadrante cuadranteCalculado,
            Cuadrante cuadranteManual, Cuadrante cuadrante, String claseAbc, String claseXyz,
            BigDecimal puntajeRiesgo, boolean vigente, Long usuarioId) {
    }

    /**
     * Proveedor activo de la categoría.
     *
     * @param proveedorId proveedor
     * @param razonSocial nombre
     */
    public record ProveedorCategoria(Long proveedorId, String razonSocial) {
    }
}
