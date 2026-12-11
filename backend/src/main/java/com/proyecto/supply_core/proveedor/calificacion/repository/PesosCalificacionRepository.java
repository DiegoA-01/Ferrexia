package com.proyecto.supply_core.proveedor.calificacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.calificacion.entity.PesosCalificacion;

import jakarta.persistence.LockModeType;

/** Acceso a la tabla {@code pesos_calificacion_proveedor} (siempre de la empresa de la sesión por {@code @TenantId}). */
public interface PesosCalificacionRepository extends JpaRepository<PesosCalificacion, Long> {

    /**
     * Las versiones vigentes de la empresa (una por cuadrante).
     *
     * @return versiones activas
     */
    List<PesosCalificacion> findByActivoTrue();

    /**
     * La versión vigente de un cuadrante.
     *
     * @param cuadrante cuadrante
     * @return versión activa o vacío
     */
    Optional<PesosCalificacion> findByCuadranteAndActivoTrue(Cuadrante cuadrante);

    /**
     * La versión vigente de un cuadrante, bloqueada para cambiarla sin que dos cambios se pisen.
     *
     * @param cuadrante cuadrante
     * @return versión activa o vacío
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PesosCalificacion p where p.cuadrante = :cuadrante and p.activo = true")
    Optional<PesosCalificacion> bloquearVigente(@Param("cuadrante") Cuadrante cuadrante);

    /**
     * Historial de un cuadrante, de la más nueva a la más vieja.
     *
     * @param cuadrante cuadrante
     * @param pageable  página
     * @return versiones
     */
    Page<PesosCalificacion> findByCuadranteOrderByVigenteDesdeDescIdDesc(Cuadrante cuadrante, Pageable pageable);

    /**
     * Historial de todos los cuadrantes, de la más nueva a la más vieja.
     *
     * @param pageable página
     * @return versiones
     */
    Page<PesosCalificacion> findAllByOrderByVigenteDesdeDescIdDesc(Pageable pageable);
}
