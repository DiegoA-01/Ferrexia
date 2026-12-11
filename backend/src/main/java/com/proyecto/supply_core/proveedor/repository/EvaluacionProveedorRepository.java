package com.proyecto.supply_core.proveedor.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.proveedor.entity.EvaluacionProveedor;

/** Acceso a la tabla {@code evaluacion_proveedor}. */
public interface EvaluacionProveedorRepository extends JpaRepository<EvaluacionProveedor, Long> {

    /**
     * Evaluaciones de un proveedor.
     *
     * @param proveedorId proveedor
     * @param pageable    página y orden
     * @return página de evaluaciones
     */
    Page<EvaluacionProveedor> findByProveedorId(Long proveedorId, Pageable pageable);

    /**
     * Indica si la orden ya fue evaluada para ese proveedor.
     *
     * @param proveedorId   proveedor
     * @param ordenCompraId orden
     * @return {@code true} si ya existe
     */
    boolean existsByProveedorIdAndOrdenCompraId(Long proveedorId, Long ordenCompraId);

    /**
     * Promedio de los scores con datos (los {@code null} no cuentan).
     *
     * @param proveedorId proveedor
     * @return promedio o {@code null} si no hay ninguno
     */
    @Query("select avg(e.score) from EvaluacionProveedor e where e.proveedorId = :proveedorId and e.score is not null")
    Double promedioScore(@Param("proveedorId") Long proveedorId);

    /**
     * Promedio del indicador de calidad de sus evaluaciones (para el criterio CALIDAD del análisis).
     *
     * @param proveedorId proveedor
     * @return promedio o {@code null} si no hay datos de calidad
     */
    @Query("select avg(e.calidad) from EvaluacionProveedor e where e.proveedorId = :proveedorId and e.calidad is not null")
    Double promedioCalidad(@Param("proveedorId") Long proveedorId);

    /**
     * Evaluaciones calculadas con la regla de la spec 059 (versión 2) y con score, creadas en un rango. Alimentan el
     * puntaje de cada periodo (las anteriores a la 059 no cuentan).
     *
     * @param desde inicio del rango (inclusive)
     * @param hasta fin del rango (exclusivo)
     * @return evaluaciones del rango, por proveedor y fecha
     */
    @Query("select e from EvaluacionProveedor e where e.versionCalculo = 2 and e.score is not null "
            + "and e.creadoEn >= :desde and e.creadoEn < :hasta order by e.proveedorId, e.creadoEn")
    java.util.List<EvaluacionProveedor> delPeriodo(@Param("desde") java.time.LocalDateTime desde,
            @Param("hasta") java.time.LocalDateTime hasta);

    /**
     * Pares {@code [proveedorId, cuadrante]} distintos de las evaluaciones de la versión 2 con cuadrante desde una
     * fecha (para el calendario de evaluaciones).
     *
     * @param desde inicio del rango (inclusive)
     * @return pares proveedor y cuadrante
     */
    @Query("select distinct e.proveedorId, e.cuadrante from EvaluacionProveedor e where e.versionCalculo = 2 "
            + "and e.cuadrante is not null and e.creadoEn >= :desde")
    java.util.List<Object[]> cuadrantesDesde(@Param("desde") java.time.LocalDateTime desde);

    /**
     * Cuadrantes distintos de las evaluaciones de la versión 2 de un proveedor desde una fecha.
     *
     * @param proveedorId proveedor
     * @param desde       inicio del rango (inclusive)
     * @return cuadrantes
     */
    @Query("select distinct e.cuadrante from EvaluacionProveedor e where e.proveedorId = :proveedorId "
            + "and e.versionCalculo = 2 and e.cuadrante is not null and e.creadoEn >= :desde")
    java.util.List<com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante> cuadrantesDeProveedorDesde(
            @Param("proveedorId") Long proveedorId, @Param("desde") java.time.LocalDateTime desde);
}
