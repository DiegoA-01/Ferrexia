package com.proyecto.supply_core.plataforma.service;

import java.time.LocalDate;

import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.Situacion;

/**
 * Reglas puras del ciclo de vencimiento (spec 061): aviso 3 días antes, gracia de 4 días con aviso diario y
 * suspensión al terminarla. Nunca suspende sin un aviso de gracia previo. Sin Spring ni reloj.
 */
public final class ReglaVencimiento {

    /** Días de gracia después del vencimiento (el vencimiento es el primero de ellos). */
    public static final int GRACIA_DIAS = 4;
    /** Días antes del vencimiento en que empieza el aviso previo. */
    public static final int AVISO_PREVIO_DIAS = 3;

    private ReglaVencimiento() {
    }

    /** Qué debe hacer el proceso diario con una empresa. */
    public enum Accion {
        /** Nada que hacer hoy. */
        NADA,
        /** Enviar el aviso de que falta poco para vencer. */
        AVISO_PREVIO,
        /** Enviar el aviso diario de gracia. */
        AVISO_GRACIA,
        /** Suspender por falta de pago. */
        SUSPENDER
    }

    /**
     * Situación de la suscripción frente a su vencimiento.
     *
     * @param e       estado de la suscripción
     * @param venceEn primer día sin servicio pagado ({@code null} si no tiene)
     * @param hoy     día de hoy
     * @return situación
     */
    public static Situacion situacion(EstadoSuscripcion e, LocalDate venceEn, LocalDate hoy) {
        if (e == EstadoSuscripcion.CANCELADA) {
            return Situacion.CANCELADA;
        }
        if (e == EstadoSuscripcion.SUSPENDIDA) {
            return Situacion.SUSPENDIDA;
        }
        if (venceEn == null) {
            return Situacion.SIN_VENCIMIENTO;
        }
        if (hoy.isBefore(venceEn.minusDays(AVISO_PREVIO_DIAS))) {
            return Situacion.AL_DIA;
        }
        return hoy.isBefore(venceEn) ? Situacion.POR_VENCER : Situacion.EN_GRACIA;
    }

    /**
     * Decide la acción del día.
     *
     * @param e                 estado de la suscripción (solo actúa en PRUEBA, ACTIVA y MOROSA)
     * @param venceEn           vencimiento ({@code null} = no entra al ciclo)
     * @param hoy               día de hoy
     * @param previoEnviado     si ya se envió el aviso previo de este vencimiento
     * @param primerAvisoGracia día del primer aviso de gracia de este vencimiento ({@code null} si no hay)
     * @param graciaHoyEnviada  si el aviso de gracia de hoy ya se envió
     * @return acción a tomar
     */
    public static Accion accion(EstadoSuscripcion e, LocalDate venceEn, LocalDate hoy, boolean previoEnviado,
            LocalDate primerAvisoGracia, boolean graciaHoyEnviada) {
        boolean entra = e == EstadoSuscripcion.PRUEBA || e == EstadoSuscripcion.ACTIVA
                || e == EstadoSuscripcion.MOROSA;
        if (!entra || venceEn == null) {
            return Accion.NADA;
        }
        if (hoy.isBefore(venceEn)) {
            boolean enVentana = !hoy.isBefore(venceEn.minusDays(AVISO_PREVIO_DIAS));
            return enVentana && !previoEnviado ? Accion.AVISO_PREVIO : Accion.NADA;
        }
        if (primerAvisoGracia == null) {
            return Accion.AVISO_GRACIA;
        }
        if (!hoy.isBefore(limiteSuspension(venceEn, primerAvisoGracia))) {
            return Accion.SUSPENDER;
        }
        return graciaHoyEnviada ? Accion.NADA : Accion.AVISO_GRACIA;
    }

    /**
     * Día en que se suspende el servicio si no hay pago: el mayor entre cuatro días después del vencimiento y cuatro
     * días después del primer aviso de gracia (así nunca se suspende sin aviso previo).
     *
     * @param venceEn           vencimiento
     * @param primerAvisoGracia día del primer aviso de gracia (el de hoy, si todavía no se ha enviado ninguno)
     * @return primer día sin servicio
     */
    public static LocalDate limiteSuspension(LocalDate venceEn, LocalDate primerAvisoGracia) {
        LocalDate desdeVence = venceEn.plusDays(GRACIA_DIAS);
        LocalDate desdeAviso = primerAvisoGracia.plusDays(GRACIA_DIAS);
        return desdeVence.isAfter(desdeAviso) ? desdeVence : desdeAviso;
    }

    /**
     * Último día para pagar sin que se suspenda el servicio.
     *
     * @param venceEn vencimiento
     * @return {@code venceEn + 3}
     */
    public static LocalDate graciaHasta(LocalDate venceEn) {
        return venceEn.plusDays(GRACIA_DIAS - 1L);
    }
}
