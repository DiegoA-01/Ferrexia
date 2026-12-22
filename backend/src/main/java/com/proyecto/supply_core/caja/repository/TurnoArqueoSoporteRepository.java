package com.proyecto.supply_core.caja.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proyecto.supply_core.caja.entity.TurnoArqueoSoporte;
import com.proyecto.supply_core.caja.enums.MedioPago;

/** Soportes del arqueo ({@code @TenantId}, spec 066). */
public interface TurnoArqueoSoporteRepository extends JpaRepository<TurnoArqueoSoporte, Long> {

    /**
     * @param turnoId turno
     * @return soportes del turno en el orden en que se subieron
     */
    List<TurnoArqueoSoporte> findByTurnoIdOrderByIdAsc(Long turnoId);

    /**
     * @param turnoId turno
     * @param medio   medio de pago
     * @return cuántos soportes tiene ese medio en el turno
     */
    long countByTurnoIdAndMedio(Long turnoId, MedioPago medio);
}
