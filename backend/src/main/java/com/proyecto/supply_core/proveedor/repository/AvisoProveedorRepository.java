package com.proyecto.supply_core.proveedor.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proyecto.supply_core.proveedor.entity.AvisoProveedor;

/** Avisos a proveedores ({@code @TenantId}), spec 051. */
public interface AvisoProveedorRepository extends JpaRepository<AvisoProveedor, Long> {

    /**
     * Avisos de una RFQ y de las órdenes que salieron de adjudicarla, del más viejo al más nuevo.
     *
     * @param rfqId RFQ
     * @return avisos
     */
    @Query("""
            select a from AvisoProveedor a
            where a.rfqId = :rfqId
               or a.ordenId in (select o.id from OrdenCompra o where o.adjudicacionId in
                                (select ad.id from Adjudicacion ad where ad.rfq.id = :rfqId))
            order by a.creadoEn, a.id
            """)
    List<AvisoProveedor> deRfq(@Param("rfqId") Long rfqId);

    /**
     * @param ordenId orden
     * @return avisos de la orden, del más viejo al más nuevo
     */
    List<AvisoProveedor> findByOrdenIdOrderByCreadoEnAscIdAsc(Long ordenId);
}
