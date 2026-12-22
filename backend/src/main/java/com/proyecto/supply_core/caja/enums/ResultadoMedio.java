package com.proyecto.supply_core.caja.enums;

/** Resultado del semáforo de un medio de pago en un intento del prearqueo (spec 066): sin montos ni signo. */
public enum ResultadoMedio {
    /** La diferencia entra en la tolerancia de la empresa. */
    CUADRA,
    /** La diferencia pasa la tolerancia: hay que volver a contar ese medio. */
    NO_CUADRA
}
