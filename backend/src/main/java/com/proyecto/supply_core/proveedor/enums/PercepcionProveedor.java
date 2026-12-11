package com.proyecto.supply_core.proveedor.enums;

/** Cómo ve la empresa a un proveedor crítico (spec 059, columna {@code proveedor.percepcion}). Es interna. */
public enum PercepcionProveedor {
    /** Aliado del que depende el negocio. */
    NUCLEO,
    /** Proveedor con el que conviene crecer. */
    DESARROLLO,
    /** Proveedor al que se le saca el mayor provecho sin invertir en la relación. */
    EXPLOTAR,
    /** Proveedor que da más problemas que beneficios. */
    MOLESTIA
}
