package com.proyecto.supply_core.compra.clasificacion.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.compra.clasificacion.entity.ClasificacionProducto;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;

/**
 * Clasificaciones de productos (spec 058). Todas las consultas ya van filtradas por la empresa de la sesión
 * ({@code @TenantId}).
 */
public interface ClasificacionProductoRepository extends JpaRepository<ClasificacionProducto, Long> {

    /** @return las clasificaciones vigentes de la empresa, con su producto */
    @Query("select c from ClasificacionProducto c join fetch c.producto where c.vigente = true")
    List<ClasificacionProducto> vigentes();

    /**
     * @param productoId producto
     * @return la clasificación vigente del producto, si la tiene
     */
    @Query("select c from ClasificacionProducto c where c.productoId = :productoId and c.vigente = true")
    Optional<ClasificacionProducto> vigenteDe(@Param("productoId") Long productoId);

    /**
     * @param productoIds productos (los de otra empresa no aparecen)
     * @return sus clasificaciones vigentes
     */
    @Query("select c from ClasificacionProducto c join fetch c.producto where c.vigente = true "
            + "and c.productoId in :productoIds")
    List<ClasificacionProducto> vigentesDe(@Param("productoIds") Collection<Long> productoIds);

    /**
     * Historia de un producto, de la más reciente a la más antigua.
     *
     * @param productoId producto
     * @param pageable   cuántas versiones
     * @return versiones
     */
    @Query("select c from ClasificacionProducto c where c.productoId = :productoId "
            + "order by c.calculadoEn desc, c.id desc")
    List<ClasificacionProducto> historia(@Param("productoId") Long productoId, Pageable pageable);

    /** Cierra todas las clasificaciones vigentes de la empresa (el recálculo inserta las nuevas). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ClasificacionProducto c set c.vigente = false where c.vigente = true")
    void cerrarVigentes();

    /**
     * Cierra la clasificación vigente de un producto.
     *
     * @param productoId producto
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ClasificacionProducto c set c.vigente = false where c.vigente = true "
            + "and c.productoId = :productoId")
    void cerrarVigenteDe(@Param("productoId") Long productoId);

    /**
     * Fecha del último recálculo.
     *
     * @return la mayor fecha de cálculo de las vigentes, si hay
     */
    @Query("select max(c.calculadoEn) from ClasificacionProducto c where c.vigente = true")
    Optional<java.time.LocalDateTime> ultimoCalculo();

    /**
     * Lista paginada de las clasificaciones vigentes con filtros opcionales.
     *
     * @param cuadrante  cuadrante efectivo, opcional
     * @param abc        clase ABC, opcional
     * @param xyz        clase XYZ, opcional
     * @param fuenteUnica solo las críticas con un proveedor o menos
     * @param patron     texto a buscar en código o nombre, en minúsculas y con {@code %} (nunca nulo)
     * @param pageable   página (el orden va en la consulta: más gasto primero)
     * @return página
     */
    @Query(value = "select c from ClasificacionProducto c join fetch c.producto p where c.vigente = true "
            + "and (:cuadrante is null or coalesce(c.cuadranteManual, c.cuadranteCalculado) = :cuadrante) "
            + "and (:abc is null or c.claseAbc = :abc) and (:xyz is null or c.claseXyz = :xyz) "
            + "and (:fuenteUnica = false or (c.proveedoresActivos <= 1 and "
            + "coalesce(c.cuadranteManual, c.cuadranteCalculado) in "
            + "(com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante.ESTRATEGICO, "
            + "com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante.CUELLO_BOTELLA))) "
            + "and (lower(p.nombre) like :patron or lower(p.codigo) like :patron) "
            + "order by c.gasto12m desc nulls last, c.valorSalidas12m desc nulls last, c.productoId",
            countQuery = "select count(c) from ClasificacionProducto c join c.producto p where c.vigente = true "
            + "and (:cuadrante is null or coalesce(c.cuadranteManual, c.cuadranteCalculado) = :cuadrante) "
            + "and (:abc is null or c.claseAbc = :abc) and (:xyz is null or c.claseXyz = :xyz) "
            + "and (:fuenteUnica = false or (c.proveedoresActivos <= 1 and "
            + "coalesce(c.cuadranteManual, c.cuadranteCalculado) in "
            + "(com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante.ESTRATEGICO, "
            + "com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante.CUELLO_BOTELLA))) "
            + "and (lower(p.nombre) like :patron or lower(p.codigo) like :patron)")
    Page<ClasificacionProducto> buscar(@Param("cuadrante") Cuadrante cuadrante, @Param("abc") String abc,
            @Param("xyz") String xyz, @Param("fuenteUnica") boolean fuenteUnica, @Param("patron") String patron,
            Pageable pageable);
}
