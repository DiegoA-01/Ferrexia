package com.proyecto.supply_core.proveedor.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoProveedor;

/** Acceso a la tabla {@code proveedor}. */
public interface ProveedorRepository extends JpaRepository<Proveedor, Long> {

    /**
     * Indica si el NIT ya lo usa un proveedor que no esté eliminado (spec 046).
     *
     * @param nit NIT normalizado
     * @return {@code true} si existe
     */
    @Query("select count(p) > 0 from Proveedor p where lower(p.nit) = lower(:nit) and p.eliminadoEn is null")
    boolean existsByNitIgnoreCase(@Param("nit") String nit);

    /**
     * Indica si otro proveedor vigente (no eliminado) usa el NIT (restaurar, spec 046).
     *
     * @param nit NIT del proveedor que se restaura
     * @param id  proveedor que se restaura
     * @return {@code true} si otro lo tiene
     */
    @Query("select count(p) > 0 from Proveedor p where lower(p.nit) = lower(:nit) and p.id <> :id and p.eliminadoEn is null")
    boolean existsByNitIgnoreCaseAndIdNot(@Param("nit") String nit, @Param("id") Long id);

    /**
     * Busca por id trayendo sus categorías.
     *
     * @param id id del proveedor
     * @return proveedor con categorías, si existe
     */
    @EntityGraph(attributePaths = "categorias")
    Optional<Proveedor> findWithCategoriasById(Long id);

    /**
     * Búsqueda paginada con filtros opcionales ({@code null} = no filtrar).
     *
     * @param texto    coincidencia parcial en razón social o NIT
     * @param estado      estado del proveedor
     * @param categoriaId categoría que puede cotizar
     * @param eliminados  {@code false} deja fuera los eliminados; {@code true} lista solo los eliminados (spec 046)
     * @param pageable    página y orden
     * @return página de proveedores
     */
    @Query("""
            select p from Proveedor p
            where (:texto is null or lower(p.razonSocial) like lower(concat('%', :texto, '%'))
                                  or p.nit like concat('%', :texto, '%'))
              and (:estado is null or p.estado = :estado)
              and ((:eliminados = true and p.eliminadoEn is not null) or (:eliminados = false and p.eliminadoEn is null))
              and (:categoriaId is null or exists (
                    select 1 from Proveedor p2 join p2.categorias c where p2 = p and c.id = :categoriaId))
            """)
    Page<Proveedor> buscar(@Param("texto") String texto, @Param("estado") EstadoProveedor estado,
            @Param("categoriaId") Long categoriaId, @Param("eliminados") boolean eliminados, Pageable pageable);

    /**
     * Proveedores HABILITADOS que cotizan una categoría (invitados a una RFQ, paso 11).
     *
     * @param categoriaId categoría
     * @return proveedores ordenados por razón social
     */
    @Query("""
            select p from Proveedor p join p.categorias c
            where c.id = :categoriaId
              and p.estado = com.proyecto.supply_core.proveedor.enums.EstadoProveedor.HABILITADO
              and p.eliminadoEn is null
            order by p.razonSocial
            """)
    List<Proveedor> findHabilitadosPorCategoria(@Param("categoriaId") Long categoriaId);

    /**
     * Proveedores vigentes en un estado, ordenados por razón social (los que se eligen en una solicitud, spec 033; sin
     * los eliminados, spec 046).
     *
     * @param estado estado
     * @return proveedores
     */
    @Query("select p from Proveedor p where p.estado = :estado and p.eliminadoEn is null order by p.razonSocial asc")
    List<Proveedor> findByEstadoOrderByRazonSocialAsc(@Param("estado") EstadoProveedor estado);

    /**
     * Proveedores vigentes en un estado con sus categorías cargadas en la misma consulta (sin N+1), por razón social.
     *
     * @param estado estado
     * @return proveedores con categorías
     */
    @Query("select distinct p from Proveedor p left join fetch p.categorias where p.estado = :estado "
            + "and p.eliminadoEn is null order by p.razonSocial asc")
    List<Proveedor> findConCategoriasByEstado(@Param("estado") EstadoProveedor estado);
}
