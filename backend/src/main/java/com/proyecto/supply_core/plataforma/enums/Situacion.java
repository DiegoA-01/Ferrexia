package com.proyecto.supply_core.plataforma.enums;

/** Situación de una suscripción frente a su fecha de vencimiento (la calcula {@code ReglaVencimiento}). */
public enum Situacion {
    /** No tiene fecha de vencimiento: no entra al ciclo de avisos. */
    SIN_VENCIMIENTO,
    /** Faltan más de 3 días para vencer. */
    AL_DIA,
    /** Faltan 3 días o menos para vencer. */
    POR_VENCER,
    /** Ya venció y sigue con acceso (gracia o a la espera del proceso diario). */
    EN_GRACIA,
    /** Suspendida. */
    SUSPENDIDA,
    /** Cancelada. */
    CANCELADA
}
