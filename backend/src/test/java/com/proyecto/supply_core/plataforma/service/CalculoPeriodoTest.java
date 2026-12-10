package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;

class CalculoPeriodoTest {

    private static final LocalDate HOY = LocalDate.of(2027, 1, 20);

    private static Suscripcion susc(EstadoSuscripcion estado, LocalDate vence, LocalDate inicio, boolean automatica) {
        Suscripcion s = new Suscripcion();
        s.setEstado(estado);
        s.setVenceEn(vence);
        s.setInicioPeriodo(inicio);
        s.setSuspensionAutomatica(automatica);
        return s;
    }

    @Test
    void alDiaSigueDesdeElVencimientoActual() {
        var p = CalculoPeriodo.periodo(susc(EstadoSuscripcion.ACTIVA, LocalDate.of(2027, 1, 10), null, false),
                LocalDate.of(2027, 1, 5), 3);
        assertEquals(LocalDate.of(2027, 1, 10), p.desde());
        assertEquals(LocalDate.of(2027, 4, 10), p.hasta());
    }

    @Test
    void enPruebaSigueDesdeElFinDeLaPrueba() {
        var p = CalculoPeriodo.periodo(susc(EstadoSuscripcion.PRUEBA, LocalDate.of(2027, 1, 25), LocalDate.of(2027, 1, 10),
                false), HOY, 1);
        assertEquals(LocalDate.of(2027, 1, 25), p.desde());
        assertEquals(LocalDate.of(2027, 2, 25), p.hasta());
    }

    @Test
    void sinVencimientoUsaElInicioDelPeriodo() {
        var p = CalculoPeriodo.periodo(susc(EstadoSuscripcion.ACTIVA, null, LocalDate.of(2026, 12, 1), false), HOY, 1);
        assertEquals(LocalDate.of(2026, 12, 1), p.desde());
        assertEquals(LocalDate.of(2027, 1, 1), p.hasta());
    }

    @Test
    void sinNadaUsaHoy() {
        assertEquals(HOY, CalculoPeriodo.base(susc(EstadoSuscripcion.ACTIVA, null, null, false), HOY));
    }

    @Test
    void suspendidaPorFaltaDePagoCuentaDesdeHoy() {
        var p = CalculoPeriodo.periodo(susc(EstadoSuscripcion.SUSPENDIDA, LocalDate.of(2027, 1, 10), null, true), HOY, 1);
        assertEquals(HOY, p.desde());
        assertEquals(LocalDate.of(2027, 2, 20), p.hasta());
    }

    @Test
    void suspendidaAManoCuentaDesdeElVencimiento() {
        assertEquals(LocalDate.of(2027, 1, 10),
                CalculoPeriodo.base(susc(EstadoSuscripcion.SUSPENDIDA, LocalDate.of(2027, 1, 10), null, false), HOY));
    }

    @Test
    void finDeMesSeRecortaAlUltimoDia() {
        assertEquals(LocalDate.of(2027, 2, 28), CalculoPeriodo.hasta(LocalDate.of(2027, 1, 31), 1));
    }
}
