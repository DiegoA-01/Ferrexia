package com.proyecto.supply_core.plataforma.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;

import jakarta.persistence.LockModeType;

/** Acceso a la tabla {@code suscripcion}. */
public interface SuscripcionRepository extends JpaRepository<Suscripcion, Long> {

    /**
     * Suscripción de una empresa.
     *
     * @param empresaId empresa
     * @return suscripción, si existe
     */
    Optional<Suscripcion> findByEmpresaId(Long empresaId);

    /**
     * Suscripción de una empresa con bloqueo de escritura: serializa registrar, recibir y anular pagos y el proceso
     * diario sobre la misma empresa (spec 061). Pide una transacción abierta.
     *
     * @param empresaId empresa
     * @return suscripción bloqueada, si existe
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Suscripcion s where s.empresaId = :empresaId")
    Optional<Suscripcion> bloquearPorEmpresa(@Param("empresaId") Long empresaId);

    /**
     * Suscripciones con vencimiento en alguno de los estados dados (las que entran al proceso diario).
     *
     * @param estados estados que se revisan
     * @return suscripciones
     */
    List<Suscripcion> findByVenceEnIsNotNullAndEstadoIn(Collection<EstadoSuscripcion> estados);

    /**
     * Todas las suscripciones, la de la empresa más nueva primero.
     *
     * @return suscripciones con su plan
     */
    List<Suscripcion> findAllByOrderByEmpresaIdDesc();

    /**
     * Cuántas empresas usan un plan.
     *
     * @param planId plan
     * @return cantidad de suscripciones
     */
    long countByPlanId(Long planId);
}
