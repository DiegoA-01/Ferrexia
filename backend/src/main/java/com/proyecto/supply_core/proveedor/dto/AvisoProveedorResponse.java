package com.proyecto.supply_core.proveedor.dto;

import java.time.LocalDateTime;

import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.proveedor.entity.AvisoProveedor;
import com.proyecto.supply_core.proveedor.enums.MedioAviso;

/**
 * Aviso a un proveedor, para el registro de la RFQ (spec 051).
 *
 * @param id          id
 * @param proveedorId proveedor
 * @param proveedor   razón social del proveedor
 * @param evento      qué se le avisó
 * @param medio       cómo salió
 * @param destino     correo al que salió ({@code null} si no salió por correo)
 * @param asunto      asunto
 * @param mensaje     texto (para copiar a WhatsApp)
 * @param ordenId     orden del aviso ({@code null} si es de la RFQ)
 * @param creadoEn    cuándo
 */
public record AvisoProveedorResponse(Long id, Long proveedorId, String proveedor, EventoNotificacion evento,
        MedioAviso medio, String destino, String asunto, String mensaje, Long ordenId, LocalDateTime creadoEn) {

    /**
     * @param a         aviso
     * @param proveedor razón social
     * @return DTO
     */
    public static AvisoProveedorResponse of(AvisoProveedor a, String proveedor) {
        return new AvisoProveedorResponse(a.getId(), a.getProveedorId(), proveedor, a.getEvento(), a.getMedio(),
                a.getDestino(), a.getAsunto(), a.getMensaje(), a.getOrdenId(), a.getCreadoEn());
    }
}
