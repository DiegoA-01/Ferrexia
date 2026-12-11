package com.proyecto.supply_core.proveedor.calificacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.proyecto.supply_core.proveedor.calificacion.entity.RevisionProveedor;

/** Acceso a la tabla {@code revision_proveedor} (de la empresa de la sesión). */
public interface RevisionProveedorRepository extends JpaRepository<RevisionProveedor, Long> {

    /**
     * Revisiones de un proveedor, las más nuevas primero.
     *
     * @param proveedorId proveedor
     * @param pageable    página
     * @return revisiones
     */
    Page<RevisionProveedor> findByProveedorIdOrderByCreadoEnDescIdDesc(Long proveedorId, Pageable pageable);

    /**
     * La última revisión de un proveedor.
     *
     * @param proveedorId proveedor
     * @return la más reciente o vacío
     */
    Optional<RevisionProveedor> findFirstByProveedorIdOrderByCreadoEnDescIdDesc(Long proveedorId);

    /**
     * Fecha de la última revisión de cada proveedor de la empresa.
     *
     * @return filas {@code [proveedorId, última fecha]}
     */
    @Query("select r.proveedorId, max(r.creadoEn) from RevisionProveedor r group by r.proveedorId")
    List<Object[]> ultimasRevisiones();
}
