package com.proyecto.supply_core.reporte.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proyecto.supply_core.reporte.entity.MetaCompras;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras;

/** Metas de los indicadores de compras (spec 057). Las consultas ya van filtradas por empresa ({@code @TenantId}). */
public interface MetaComprasRepository extends JpaRepository<MetaCompras, Long> {

    /**
     * @param indicador indicador
     * @return la meta vigente del indicador, si la empresa puso una
     */
    Optional<MetaCompras> findFirstByIndicadorAndVigenteHastaIsNullOrderByVigenteDesdeDesc(IndicadorCompras indicador);

    /** @return todas las metas vigentes de la empresa */
    List<MetaCompras> findByVigenteHastaIsNull();
}
