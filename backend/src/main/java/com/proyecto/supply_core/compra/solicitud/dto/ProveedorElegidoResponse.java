package com.proyecto.supply_core.compra.solicitud.dto;

import com.proyecto.supply_core.proveedor.entity.Proveedor;

/**
 * Proveedor que se puede elegir o que ya se eligió para una solicitud (spec 033). Desde la spec 059 dice si se podría
 * invitar a la RFQ y, si no, por qué.
 *
 * @param id              id del proveedor
 * @param razonSocial     nombre
 * @param enObservacion   {@code true} si está en observación (spec 059)
 * @param razonNoInvitable {@code null} si se puede invitar; {@code SIN_CATEGORIA} si no cotiza ninguna categoría de
 *                         los productos pedidos; {@code EN_OBSERVACION} si está en observación (se permite elegirlo,
 *                         pero invitarlo exige autorización en la RFQ)
 */
public record ProveedorElegidoResponse(Long id, String razonSocial, boolean enObservacion, String razonNoInvitable) {

    /** Razón: el proveedor no cotiza ninguna categoría de los productos de la solicitud. */
    public static final String SIN_CATEGORIA = "SIN_CATEGORIA";
    /** Razón: el proveedor está en observación. */
    public static final String EN_OBSERVACION = "EN_OBSERVACION";

    /**
     * Sin razón calculada (solicitud ya guardada o pruebas): solo dice si está en observación.
     *
     * @param id          id del proveedor
     * @param razonSocial nombre
     */
    public ProveedorElegidoResponse(Long id, String razonSocial) {
        this(id, razonSocial, false, null);
    }

    /**
     * @param p proveedor
     * @return DTO con la marca de observación y sin razón de categoría
     */
    public static ProveedorElegidoResponse of(Proveedor p) {
        return new ProveedorElegidoResponse(p.getId(), p.getRazonSocial(), p.estaEnObservacion(),
                p.estaEnObservacion() ? EN_OBSERVACION : null);
    }

    /**
     * @param p      proveedor
     * @param razon  razón por la que no se invitaría ({@code null} si se puede)
     * @return DTO con la razón
     */
    public static ProveedorElegidoResponse de(Proveedor p, String razon) {
        return new ProveedorElegidoResponse(p.getId(), p.getRazonSocial(), p.estaEnObservacion(), razon);
    }
}
