package com.proyecto.supply_core.plataforma.service;

import java.time.LocalDate;

import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;

/**
 * Reglas puras del periodo que cubre un pago de suscripción (spec 061, D57 = a). Sin Spring ni reloj: recibe "hoy".
 */
public final class CalculoPeriodo {

    private CalculoPeriodo() {
    }

    /**
     * Periodo cubierto por un pago.
     *
     * @param desde base desde la que se cuenta
     * @param hasta nuevo vencimiento (primer día sin servicio pagado)
     */
    public record Periodo(LocalDate desde, LocalDate hasta) {
    }

    /**
     * Base desde la que un pago recibido extiende el vencimiento.
     * <ul>
     * <li>Suspendida por falta de pago: el día en que se recibe el pago (no se cobran los días suspendidos).</li>
     * <li>Con vencimiento: el vencimiento actual (no regala ni cobra días).</li>
     * <li>Sin vencimiento: el inicio del periodo, o {@code hoy} si tampoco lo tiene.</li>
     * </ul>
     *
     * @param s   suscripción antes de aplicar el pago
     * @param hoy día en que se recibe el pago
     * @return la base
     */
    public static LocalDate base(Suscripcion s, LocalDate hoy) {
        if (s.getEstado() == EstadoSuscripcion.SUSPENDIDA && s.isSuspensionAutomatica()) {
            return hoy;
        }
        if (s.getVenceEn() != null) {
            return s.getVenceEn();
        }
        if (s.getInicioPeriodo() != null) {
            return s.getInicioPeriodo();
        }
        return hoy;
    }

    /**
     * Fin del periodo: la base más los meses. Java recorta al último día del mes (31-ene + 1 mes = 28-feb); se acepta.
     *
     * @param base  base del periodo
     * @param meses meses que cubre el pago
     * @return nuevo vencimiento
     */
    public static LocalDate hasta(LocalDate base, int meses) {
        return base.plusMonths(meses);
    }

    /**
     * Periodo que cubriría un pago de {@code meses} sobre esta suscripción.
     *
     * @param s     suscripción
     * @param hoy   día en que se recibe el pago
     * @param meses meses que cubre
     * @return periodo (base y nuevo vencimiento)
     */
    public static Periodo periodo(Suscripcion s, LocalDate hoy, int meses) {
        LocalDate base = base(s, hoy);
        return new Periodo(base, hasta(base, meses));
    }
}
