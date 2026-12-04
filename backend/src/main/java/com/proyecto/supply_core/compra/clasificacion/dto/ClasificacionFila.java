package com.proyecto.supply_core.compra.clasificacion.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.enums.TipoUnidad;

/**
 * Clasificación vigente de un producto, para la lista (spec 058).
 *
 * @param productoId         producto
 * @param codigo             código del producto
 * @param nombre             nombre del producto
 * @param tipoUnidad         producto simple, general (agrupador) o variante
 * @param cuadranteCalculado cuadrante que calculó el sistema ({@code null} en una variante)
 * @param cuadranteManual    cuadrante corregido por una persona, si lo hay
 * @param cuadrante          cuadrante que cuenta: el manual, el calculado o, en una variante, el de su general
 * @param provisional        con menos de 3 compras en 12 meses (rutinario hasta tener historia)
 * @param gasto12m           gasto de los últimos 12 meses
 * @param participacionGasto porcentaje del gasto total de la empresa
 * @param compras12m         órdenes distintas en 12 meses
 * @param proveedoresActivos proveedores activos de su categoría
 * @param plazoDias          plazo de entrega usado, en días hábiles
 * @param cumplimiento       cumplimiento de los proveedores (0 a 100), sin evaluaciones es {@code null}
 * @param puntajeRiesgo      puntaje de riesgo de suministro (0 a 100)
 * @param claseAbc           clase ABC (A, B o C)
 * @param claseXyz           clase XYZ (X, Y o Z), sin salidas es {@code null}
 * @param valorSalidas12m    valor de las salidas de 12 meses
 * @param coefVariacion      coeficiente de variación semanal de las salidas
 * @param fuenteUnica        producto crítico con un solo proveedor activo
 * @param bajoMeta           tiene menos proveedores activos que el mínimo de su cuadrante
 * @param calculadoEn        cuándo se calculó
 */
public record ClasificacionFila(Long productoId, String codigo, String nombre, TipoUnidad tipoUnidad,
        Cuadrante cuadranteCalculado, Cuadrante cuadranteManual, Cuadrante cuadrante, boolean provisional,
        BigDecimal gasto12m, BigDecimal participacionGasto, Integer compras12m, Integer proveedoresActivos,
        Integer plazoDias, BigDecimal cumplimiento, BigDecimal puntajeRiesgo, String claseAbc, String claseXyz,
        BigDecimal valorSalidas12m, BigDecimal coefVariacion, boolean fuenteUnica, boolean bajoMeta,
        LocalDateTime calculadoEn) {
}
