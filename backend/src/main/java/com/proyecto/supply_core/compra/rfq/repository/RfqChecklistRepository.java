package com.proyecto.supply_core.compra.rfq.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proyecto.supply_core.compra.rfq.entity.RfqChecklist;

/** Acceso al checklist copiado a cada RFQ ({@code rfq_checklist}). */
public interface RfqChecklistRepository extends JpaRepository<RfqChecklist, Long> {

    /**
     * Checklist de una RFQ en su orden.
     *
     * @param rfqId RFQ
     * @return ítems ordenados
     */
    List<RfqChecklist> findByRfqIdOrderByOrdenAsc(Long rfqId);

    /**
     * Un ítem de una RFQ concreta (si el ítem es de otra RFQ o empresa, no aparece).
     *
     * @param id    ítem
     * @param rfqId RFQ
     * @return ítem o vacío
     */
    Optional<RfqChecklist> findByIdAndRfqId(Long id, Long rfqId);

    /**
     * @param rfqId RFQ
     * @return {@code true} si ya tiene checklist copiado
     */
    boolean existsByRfqId(Long rfqId);
}
