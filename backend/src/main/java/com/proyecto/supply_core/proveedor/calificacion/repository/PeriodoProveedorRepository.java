package com.proyecto.supply_core.proveedor.calificacion.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proyecto.supply_core.proveedor.calificacion.entity.PeriodoProveedor;

/** Acceso a la tabla {@code periodo_proveedor} (de la empresa de la sesión). */
public interface PeriodoProveedorRepository extends JpaRepository<PeriodoProveedor, Long> {

    /**
     * @param proveedorId proveedor
     * @param periodo     primer día del mes
     * @return {@code true} si ese mes ya se procesó para el proveedor
     */
    boolean existsByProveedorIdAndPeriodo(Long proveedorId, LocalDate periodo);

    /**
     * El periodo anterior de un proveedor (el último con fecha menor).
     *
     * @param proveedorId proveedor
     * @param periodo     primer día del mes actual
     * @return el periodo anterior o vacío
     */
    Optional<PeriodoProveedor> findFirstByProveedorIdAndPeriodoLessThanOrderByPeriodoDesc(Long proveedorId,
            LocalDate periodo);

    /**
     * Periodos de un proveedor, del más reciente al más viejo.
     *
     * @param proveedorId proveedor
     * @return periodos
     */
    List<PeriodoProveedor> findByProveedorIdOrderByPeriodoDesc(Long proveedorId);
}
