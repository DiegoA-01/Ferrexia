package com.proyecto.supply_core.plataforma.enums;

/** Cómo pagó la empresa su suscripción (ENUM de {@code pago_suscripcion.metodo}). Solo se registra, no se cobra. */
public enum MetodoPagoSuscripcion {
    /** Transferencia bancaria. */
    TRANSFERENCIA,
    /** Efectivo (única forma que no exige referencia). */
    EFECTIVO,
    /** Tarjeta débito. */
    TARJETA_DEBITO,
    /** Tarjeta crédito. */
    TARJETA_CREDITO,
    /** Otro medio. */
    OTRO
}
