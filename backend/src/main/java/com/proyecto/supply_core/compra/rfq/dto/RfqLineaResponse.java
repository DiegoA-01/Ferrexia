package com.proyecto.supply_core.compra.rfq.dto;

import java.math.BigDecimal;

import com.proyecto.supply_core.compra.rfq.entity.RfqLinea;
import com.proyecto.supply_core.inventario.service.ConversionPresentacion;

/**
 * Producto a cotizar.
 *
 * @param id               id de la línea (la cotización del proveedor la referencia)
 * @param productoId       producto
 * @param productoCodigo   código
 * @param productoNombre   nombre
 * @param unidadMedidaId   unidad pedida
 * @param unidadCodigo     código de la unidad
 * @param cantidad         cantidad pedida
 * @param especificaciones detalle técnico
 * @param presentacionNombre nombre de la presentación pedida (foto de la solicitud); {@code null} si va en unidades
 * @param presentacionUnidades unidades del producto que traía la presentación; {@code null} sin ella
 * @param cantidadPresentaciones cantidad expresada en presentaciones (calculada en el servidor); {@code null} sin ella
 */
public record RfqLineaResponse(Long id, Long productoId, String productoCodigo, String productoNombre,
        Long unidadMedidaId, String unidadCodigo, BigDecimal cantidad, String especificaciones,
        String presentacionNombre, BigDecimal presentacionUnidades, BigDecimal cantidadPresentaciones) {

    /**
     * Convierte la entidad (producto y unidad cargados).
     *
     * @param l línea
     * @return DTO
     */
    public static RfqLineaResponse of(RfqLinea l) {
        return new RfqLineaResponse(l.getId(), l.getProducto().getId(), l.getProducto().getCodigo(),
                l.getProducto().getNombre(), l.getUnidadMedida().getId(), l.getUnidadMedida().getCodigo(),
                l.getCantidad(), l.getEspecificaciones(), l.getPresentacionNombre(),
                l.getPresentacionUnidades(),
                ConversionPresentacion.enPresentaciones(l.getCantidad(), l.getPresentacionUnidades()));
    }
}
