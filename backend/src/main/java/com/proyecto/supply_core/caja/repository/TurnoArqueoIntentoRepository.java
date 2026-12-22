package com.proyecto.supply_core.caja.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proyecto.supply_core.caja.entity.TurnoArqueoIntento;
import com.proyecto.supply_core.caja.enums.OrigenArqueo;

/** Intentos de conteo del arqueo ({@code @TenantId}, spec 066). */
public interface TurnoArqueoIntentoRepository extends JpaRepository<TurnoArqueoIntento, Long> {

    /**
     * @param turnoId turno
     * @param origen  quién contó
     * @return intentos de ese origen, del primero al último
     */
    List<TurnoArqueoIntento> findByTurnoIdAndOrigenOrderByNumeroAsc(Long turnoId, OrigenArqueo origen);

    /**
     * @param turnoId turno
     * @param origen  quién contó
     * @return el último intento de ese origen, si hay
     */
    Optional<TurnoArqueoIntento> findFirstByTurnoIdAndOrigenOrderByNumeroDesc(Long turnoId, OrigenArqueo origen);

    /**
     * @param turnoId turno
     * @param origen  quién contó
     * @return cuántos intentos de ese origen lleva el turno
     */
    long countByTurnoIdAndOrigen(Long turnoId, OrigenArqueo origen);

    /**
     * @param turnoId turno
     * @param origen  quién contó
     * @param usuario persona que contó
     * @return {@code true} si esa persona hizo un intento de ese origen en el turno
     */
    boolean existsByTurnoIdAndOrigenAndContadoPorUsuarioId(Long turnoId, OrigenArqueo origen, Long usuario);

    /**
     * @param turnoId turno
     * @return todos los intentos del turno, primero los del cajero y cada grupo en orden
     */
    List<TurnoArqueoIntento> findByTurnoIdOrderByOrigenAscNumeroAsc(Long turnoId);
}
