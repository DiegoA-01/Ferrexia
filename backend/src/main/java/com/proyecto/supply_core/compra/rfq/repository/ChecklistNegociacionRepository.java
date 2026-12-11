package com.proyecto.supply_core.compra.rfq.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proyecto.supply_core.compra.rfq.entity.ChecklistNegociacion;

/** Acceso a la plantilla del checklist de negociación ({@code checklist_negociacion}) de la empresa de la sesión. */
public interface ChecklistNegociacionRepository extends JpaRepository<ChecklistNegociacion, Long> {

    /**
     * La plantilla completa en su orden.
     *
     * @return ítems ordenados
     */
    List<ChecklistNegociacion> findAllByOrderByOrdenAscIdAsc();
}
