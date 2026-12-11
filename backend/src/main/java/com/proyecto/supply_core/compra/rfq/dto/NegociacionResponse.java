package com.proyecto.supply_core.compra.rfq.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.proyecto.supply_core.compra.rfq.entity.RfqChecklist;
import com.proyecto.supply_core.compra.rfq.enums.EstadoRfq;

/**
 * Preparación de la negociación de una RFQ (spec 059, parte D): precios objetivo y máximo por línea, ofertas sobre el
 * máximo y checklist. Es solo interno: nunca sale por el enlace público ni por el portal del proveedor.
 *
 * @param rfqId      RFQ
 * @param estado     estado de la RFQ (los precios solo se cambian en BORRADOR y ABIERTA)
 * @param editable   {@code true} si los precios todavía se pueden cambiar
 * @param lineas     precios por línea
 * @param checklist  checklist copiado al abrir la RFQ
 */
public record NegociacionResponse(Long rfqId, EstadoRfq estado, boolean editable, List<LineaNegociacion> lineas,
        List<ItemChecklist> checklist) {

    /**
     * Precios de una línea y, con la RFQ cerrada, las ofertas que pasan el máximo.
     *
     * @param rfqLineaId         línea
     * @param productoId         producto
     * @param productoCodigo     código del producto
     * @param productoNombre     nombre del producto
     * @param unidadCodigo       unidad de la línea
     * @param cantidad           cantidad pedida
     * @param precioObjetivo     objetivo o {@code null}
     * @param precioMaximo       máximo o {@code null}
     * @param ofertasSobreMaximo ofertas por encima del máximo (vacío si la RFQ aún no está cerrada)
     */
    public record LineaNegociacion(Long rfqLineaId, Long productoId, String productoCodigo, String productoNombre,
            String unidadCodigo, BigDecimal cantidad, BigDecimal precioObjetivo, BigDecimal precioMaximo,
            List<OfertaSobreMaximo> ofertasSobreMaximo) {
    }

    /**
     * Una oferta por encima del precio máximo.
     *
     * @param proveedorId       proveedor
     * @param proveedor         razón social
     * @param precioNormalizado precio por unidad, con descuento y sin impuesto
     * @param diferenciaPct     cuánto pasa del máximo, en porcentaje con 2 decimales (lo calcula Java)
     */
    public record OfertaSobreMaximo(Long proveedorId, String proveedor, BigDecimal precioNormalizado,
            BigDecimal diferenciaPct) {
    }

    /**
     * Ítem del checklist de una RFQ.
     *
     * @param id         ítem
     * @param item       texto
     * @param orden      posición
     * @param cumplido   si está cumplido
     * @param usuarioId  quien lo marcó
     * @param marcadoEn  cuándo
     */
    public record ItemChecklist(Long id, String item, int orden, boolean cumplido, Long usuarioId,
            LocalDateTime marcadoEn) {

        /**
         * Convierte la entidad.
         *
         * @param c ítem del checklist de la RFQ
         * @return DTO
         */
        public static ItemChecklist of(RfqChecklist c) {
            return new ItemChecklist(c.getId(), c.getItem(), c.getOrden(), c.isCumplido(), c.getUsuarioId(),
                    c.getMarcadoEn());
        }
    }
}
