package com.proyecto.supply_core.caja.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proyecto.supply_core.caja.entity.TurnoArqueoMedio;

/** Montos por medio de cada intento del arqueo ({@code @TenantId}, spec 066). */
public interface TurnoArqueoMedioRepository extends JpaRepository<TurnoArqueoMedio, Long> {

    /**
     * @param intentoIds intentos
     * @return las filas de esos intentos
     */
    List<TurnoArqueoMedio> findByIntentoIdIn(Collection<Long> intentoIds);
}
