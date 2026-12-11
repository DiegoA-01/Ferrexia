package com.proyecto.supply_core.inventario.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.inventario.entity.Producto;

/** Acceso a la tabla {@code producto}. Las consultas traen categoría y unidad. */
public interface ProductoRepository extends JpaRepository<Producto, Long> {

    /**
     * Indica si el código ya lo usa un producto que no esté eliminado (spec 046).
     *
     * @param codigo código en mayúsculas
     * @return {@code true} si existe
     */
    @Query("select count(p) > 0 from Producto p where lower(p.codigo) = lower(:codigo) and p.eliminadoEn is null")
    boolean existsByCodigoIgnoreCase(@Param("codigo") String codigo);

    /**
     * Busca un producto no eliminado por código sin distinguir mayúsculas (carga masiva, spec 046).
     *
     * @param codigo código del producto
     * @return producto, si existe
     */
    @EntityGraph(attributePaths = { "categoria", "unidadMedida" })
    @Query("select p from Producto p where lower(p.codigo) = lower(:codigo) and p.eliminadoEn is null")
    Optional<Producto> findByCodigoIgnoreCase(@Param("codigo") String codigo);

    /**
     * Indica si otro producto no eliminado usa el código (ediciones, spec 046).
     *
     * @param codigo código en mayúsculas
     * @param id     producto que se está editando
     * @return {@code true} si otro lo tiene
     */
    @Query("select count(p) > 0 from Producto p where lower(p.codigo) = lower(:codigo) and p.id <> :id "
            + "and p.eliminadoEn is null")
    boolean existsByCodigoIgnoreCaseAndIdNot(@Param("codigo") String codigo, @Param("id") Long id);

    /**
     * Busca por id trayendo categoría y unidad.
     *
     * @param id id del producto
     * @return producto, si existe
     */
    @EntityGraph(attributePaths = { "categoria", "unidadMedida" })
    Optional<Producto> findWithRelacionesById(Long id);

    /**
     * Indica si el producto existe y está activo (validador {@code @ProductoActivo}).
     *
     * @param id id del producto
     * @return {@code true} si existe y está activo
     */
    boolean existsByIdAndActivoTrue(Long id);

    /**
     * Búsqueda paginada con filtros opcionales ({@code null} = no filtrar).
     *
     * @param texto       coincidencia parcial en código, nombre o código de barras; los que empiezan por el texto salen
     *                    primero (spec 039, spec 043)
     * @param categoriaId categoría
     * @param activo      estado
     * @param agrupadores {@code false} deja fuera los productos generales que agrupan variantes (spec 028) y los servicios
     *                    (spec 032): lo que se compra o se mueve
     * @param bajoMinimo  {@code true} deja solo los activos cuyo stock total está por debajo del mínimo (spec 043)
     * @param eliminados  {@code false} deja fuera los eliminados; {@code true} lista solo los eliminados (spec 046)
     * @param pageable    página y orden
     * @return página de productos
     */
    @EntityGraph(attributePaths = { "categoria", "unidadMedida" })
    @Query("""
            select p from Producto p
            where (:texto is null or lower(p.codigo) like lower(concat('%', :texto, '%'))
                                  or lower(p.nombre) like lower(concat('%', :texto, '%'))
                                  or lower(p.codigoBarras) like lower(concat('%', :texto, '%')))
              and (:categoriaId is null or p.categoria.id = :categoriaId)
              and (:activo is null or p.activo = :activo)
              and ((:eliminados = true and p.eliminadoEn is not null) or (:eliminados = false and p.eliminadoEn is null))
              and (:agrupadores is null or :agrupadores = true or (p.esAgrupador = false and p.esServicio = false))
              and (:bajoMinimo is null or :bajoMinimo = false
                   or (p.activo = true and p.stockMinimo > (select coalesce(sum(s.cantidad), 0) from StockProductoBodega s
                                                            where s.producto = p)))
            order by case when :texto is not null and (lower(p.codigo) like lower(concat(:texto, '%'))
                                                     or lower(p.nombre) like lower(concat(:texto, '%'))
                                                     or lower(p.codigoBarras) like lower(concat(:texto, '%'))) then 0 else 1 end
            """)
    Page<Producto> buscar(@Param("texto") String texto, @Param("categoriaId") Long categoriaId,
            @Param("activo") Boolean activo, @Param("agrupadores") Boolean agrupadores,
            @Param("bajoMinimo") Boolean bajoMinimo, @Param("eliminados") boolean eliminados, Pageable pageable);

    /**
     * Códigos de la empresa que empiezan por un prefijo y un guion (para armar el consecutivo, spec 043, D26).
     * {@code @TenantId} deja fuera los de otras empresas.
     *
     * @param prefijo prefijo en mayúsculas, solo letras (sin el guion)
     * @return códigos tal como están guardados
     */
    @Query("select p.codigo from Producto p where upper(p.codigo) like concat(:prefijo, '-%')")
    List<String> codigosConPrefijo(@Param("prefijo") String prefijo);

    /**
     * Cuenta los productos activos de cada categoría en una sola consulta agrupada (spec 044).
     * {@code @TenantId} deja fuera los de otras empresas; las categorías sin productos activos no aparecen.
     *
     * @return filas {@code [categoriaId, cantidad]}
     */
    @Query("select p.categoria.id, count(p) from Producto p where p.activo = true group by p.categoria.id")
    List<Object[]> contarActivosPorCategoria();

    /**
     * Productos activos de una categoría de la empresa (spec 044, regla de desactivar).
     *
     * @param categoriaId categoría
     * @return cantidad de productos activos
     */
    long countByCategoriaIdAndActivoTrue(Long categoriaId);

    /**
     * Variantes de un producto general (spec 028), activas e inactivas, sin las eliminadas (spec 046).
     *
     * @param agrupadorId producto general
     * @return variantes por código, con categoría y unidad
     */
    @EntityGraph(attributePaths = { "categoria", "unidadMedida" })
    @Query("select p from Producto p where p.agrupador.id = :agrupadorId and p.eliminadoEn is null order by p.codigo")
    List<Producto> findByAgrupadorIdOrderByCodigo(@Param("agrupadorId") Long agrupadorId);

    /**
     * Variantes eliminadas de un producto general (spec 046), para restaurarlas junto con él.
     *
     * @param agrupadorId producto general
     * @return variantes eliminadas por código
     */
    @EntityGraph(attributePaths = { "categoria", "unidadMedida" })
    @Query("select p from Producto p where p.agrupador.id = :agrupadorId and p.eliminadoEn is not null order by p.codigo")
    List<Producto> findEliminadasByAgrupadorId(@Param("agrupadorId") Long agrupadorId);

    /**
     * Indica si otro producto vigente (no eliminado) usa el código de barras (restaurar, spec 046).
     *
     * @param codigoBarras código de barras
     * @param id           producto que se restaura
     * @return {@code true} si otro lo tiene
     */
    @Query("select count(p) > 0 from Producto p where p.codigoBarras = :codigoBarras and p.id <> :id and p.eliminadoEn is null")
    boolean existsByCodigoBarrasAndIdNot(@Param("codigoBarras") String codigoBarras, @Param("id") Long id);

    /**
     * Indica si algún producto no eliminado de la empresa usa el código de barras (spec 028, spec 046).
     *
     * @param codigoBarras código de barras
     * @return {@code true} si ya está en uso
     */
    @Query("select count(p) > 0 from Producto p where p.codigoBarras = :codigoBarras and p.eliminadoEn is null")
    boolean existsByCodigoBarras(@Param("codigoBarras") String codigoBarras);

    /**
     * Busca un producto no eliminado de la empresa por su código de barras (traslados entre empresas, spec 035 y 046).
     *
     * @param codigoBarras código de barras
     * @return producto, si existe
     */
    @Query("select p from Producto p where p.codigoBarras = :codigoBarras and p.eliminadoEn is null")
    Optional<Producto> findFirstByCodigoBarras(@Param("codigoBarras") String codigoBarras);

    /**
     * Productos activos cuyo stock total (todas las bodegas) es menor que su stock mínimo.
     *
     * @return productos con alerta de reposición, por código
     */
    @EntityGraph(attributePaths = { "categoria", "unidadMedida" })
    @Query("""
            select p from Producto p
            where p.activo = true
              and p.stockMinimo > (select coalesce(sum(s.cantidad), 0) from StockProductoBodega s
                                   where s.producto = p)
            order by p.codigo
            """)
    List<Producto> bajoStockMinimo();

    /**
     * Productos activos con stock máximo cuyo total entre bodegas lo supera (spec 026, D17).
     *
     * @return productos sobre el máximo, por código
     */
    @EntityGraph(attributePaths = { "categoria", "unidadMedida" })
    @Query("""
            select p from Producto p
            where p.activo = true and p.stockMaximo is not null
              and p.stockMaximo < (select coalesce(sum(s.cantidad), 0) from StockProductoBodega s
                                   where s.producto = p)
            order by p.codigo
            """)
    List<Producto> sobreStockMaximo();

    /**
     * Categorías de varios productos (spec 059, elegibles de la solicitud): una consulta, sin cargar cada producto. Los
     * productos de otra empresa no se encuentran y no aportan categorías.
     *
     * @param ids productos
     * @return ids de categoría, sin repetir
     */
    @Query("select distinct p.categoria.id from Producto p where p.id in :ids")
    List<Long> categoriaIdsDe(@Param("ids") java.util.Collection<Long> ids);
}
