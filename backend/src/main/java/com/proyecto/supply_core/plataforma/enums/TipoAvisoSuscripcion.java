package com.proyecto.supply_core.plataforma.enums;

/** Tipo de aviso de vencimiento (ENUM de {@code aviso_suscripcion.tipo}). */
public enum TipoAvisoSuscripcion {
    /** Faltan 3 días o menos para el vencimiento. */
    POR_VENCER,
    /** Venció y está dentro de los días de gracia. */
    GRACIA,
    /** Se suspendió el servicio por falta de pago. */
    SUSPENSION
}
