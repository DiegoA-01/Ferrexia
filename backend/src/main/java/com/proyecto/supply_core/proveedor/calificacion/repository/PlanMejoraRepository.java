package com.proyecto.supply_core.proveedor.calificacion.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.proveedor.calificacion.entity.PlanMejora;
import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;

import jakarta.persistence.LockModeType;

/** Acceso a la tabla {@code plan_mejora_proveedor} (de la empresa de la sesión). */
public interface PlanMejoraRepository extends JpaRepository<PlanMejora, Long> {

    /**
     * Un plan de un proveedor concreto (si el plan es de otro proveedor o de otra empresa, no aparece).
     *
     * @param id          plan
     * @param proveedorId proveedor
     * @return plan o vacío
     */
    Optional<PlanMejora> findByIdAndProveedorId(Long id, Long proveedorId);

    /**
     * Igual que {@link #findByIdAndProveedorId} pero bloqueado para cambiarlo.
     *
     * @param id          plan
     * @param proveedorId proveedor
     * @return plan bloqueado o vacío
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PlanMejora p where p.id = :id and p.proveedorId = :proveedorId")
    Optional<PlanMejora> bloquear(@Param("id") Long id, @Param("proveedorId") Long proveedorId);

    /**
     * @param proveedorId proveedor
     * @param estados     estados a buscar
     * @return {@code true} si tiene un plan en alguno de esos estados
     */
    boolean existsByProveedorIdAndEstadoIn(Long proveedorId, Collection<EstadoPlanMejora> estados);

    /**
     * @param proveedorId proveedor
     * @param estado      estado
     * @param desde       límite inclusivo inferior del cierre
     * @param antesDe     límite exclusivo superior del cierre
     * @return {@code true} si tiene un plan en ese estado cerrado dentro del rango
     */
    boolean existsByProveedorIdAndEstadoAndCerradoEnGreaterThanEqualAndCerradoEnBefore(Long proveedorId,
            EstadoPlanMejora estado, LocalDateTime desde, LocalDateTime antesDe);

    /**
     * Planes de un proveedor, los más nuevos primero.
     *
     * @param proveedorId proveedor
     * @param pageable    página
     * @return planes
     */
    Page<PlanMejora> findByProveedorIdOrderByCreadoEnDescIdDesc(Long proveedorId, Pageable pageable);

    /**
     * Bandeja de la empresa por estado.
     *
     * @param estado   estado
     * @param pageable página
     * @return planes
     */
    Page<PlanMejora> findByEstadoOrderByCreadoEnDescIdDesc(EstadoPlanMejora estado, Pageable pageable);

    /**
     * Bandeja de la empresa sin filtro.
     *
     * @param pageable página
     * @return planes
     */
    Page<PlanMejora> findAllByOrderByCreadoEnDescIdDesc(Pageable pageable);
}
