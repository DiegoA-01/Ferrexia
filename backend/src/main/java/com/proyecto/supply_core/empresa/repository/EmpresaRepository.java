package com.proyecto.supply_core.empresa.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.empresa.entity.Empresa;

/** Acceso a la tabla {@code empresa}. */
public interface EmpresaRepository extends JpaRepository<Empresa, Long> {

    /**
     * Indica si alguna empresa ya usa el NIT (alta de una empresa nueva).
     *
     * @param nit NIT a verificar
     * @return {@code true} si existe
     */
    boolean existsByNitIgnoreCase(String nit);

    /**
     * Empresas que usan un NIT (desde la V75 puede repetirse entre empresas del mismo grupo, spec 060). La consola
     * de la plataforma trabaja sin empresa en el contexto y {@code Empresa} no usa {@code @TenantId}.
     *
     * @param nit NIT a buscar, sin distinguir mayúsculas
     * @return empresas con ese NIT (vacía si nadie lo usa)
     */
    List<Empresa> findByNitIgnoreCase(String nit);

    /**
     * Indica si alguna empresa ya usa el subdominio (el índice único de la base tampoco distingue mayúsculas).
     *
     * @param subdominio subdominio normalizado
     * @return {@code true} si existe
     */
    boolean existsBySubdominio(String subdominio);

    /**
     * Indica si otra empresa distinta de la dada ya usa el subdominio (edición).
     *
     * @param subdominio subdominio normalizado
     * @param id         empresa que se está editando
     * @return {@code true} si otra lo tiene
     */
    boolean existsBySubdominioAndIdNot(String subdominio, Long id);

    /**
     * Resuelve el id de una empresa por su código público.
     *
     * @param codigo código público (p. ej. {@code demo})
     * @return id de la empresa, si existe
     */
    @Query("select e.id from Empresa e where lower(e.codigoPublico) = lower(:codigo)")
    Optional<Long> idPorCodigoPublico(@Param("codigo") String codigo);

    /**
     * Ids de todas las empresas (los jobs recorren cada una con su propio contexto).
     *
     * @return ids en orden ascendente
     */
    @Query("select e.id from Empresa e order by e.id")
    List<Long> todosLosIds();

    /**
     * Empresas de un grupo, la más antigua primero.
     *
     * @param grupoId grupo
     * @return empresas del grupo
     */
    List<Empresa> findByGrupoIdOrderByIdAsc(Long grupoId);
}
