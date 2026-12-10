package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.Situacion;
import com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion;

class ReglaVencimientoTest {

    private static final LocalDate VENCE = LocalDate.of(2027, 1, 10);

    private static LocalDate ene(int dia) {
        return LocalDate.of(2027, 1, dia);
    }

    private static Accion accion(int dia, boolean previo, LocalDate primerGracia, boolean graciaHoy) {
        return ReglaVencimiento.accion(EstadoSuscripcion.ACTIVA, VENCE, ene(dia), previo, primerGracia, graciaHoy);
    }

    @Test
    void antesDeLaVentanaNoHaceNada() {
        assertEquals(Accion.NADA, accion(6, false, null, false));
    }

    @Test
    void avisaTresDiasAntes() {
        assertEquals(Accion.AVISO_PREVIO, accion(7, false, null, false));
    }

    @Test
    void conPrevioEnviadoNoRepite() {
        assertEquals(Accion.NADA, accion(8, true, null, false));
    }

    @Test
    void siElProcesoNoCorrioRecuperaElAvisoPrevio() {
        assertEquals(Accion.AVISO_PREVIO, accion(9, false, null, false));
    }

    @Test
    void elDiaDelVencimientoEmpiezaLaGracia() {
        assertEquals(Accion.AVISO_GRACIA, accion(10, true, null, false));
    }

    @Test
    void graciaDeHoyYaEnviadaNoRepite() {
        assertEquals(Accion.NADA, accion(11, true, ene(10), true));
    }

    @Test
    void ultimoDiaDeGraciaAvisa() {
        assertEquals(Accion.AVISO_GRACIA, accion(13, true, ene(10), false));
    }

    @Test
    void alQuintoDiaSuspende() {
        assertEquals(Accion.SUSPENDER, accion(14, true, ene(10), true));
    }

    @Test
    void sinAvisoDeGraciaNoSuspendeSoloAvisa() {
        assertEquals(Accion.AVISO_GRACIA, accion(20, true, null, false));
    }

    @Test
    void laGraciaCuentaDesdeElPrimerAviso() {
        assertEquals(Accion.AVISO_GRACIA, accion(23, true, ene(20), false));
        assertEquals(Accion.SUSPENDER, accion(24, true, ene(20), false));
    }

    @Test
    void suspendidaOCanceladaNoHaceNada() {
        assertEquals(Accion.NADA, ReglaVencimiento.accion(EstadoSuscripcion.SUSPENDIDA, VENCE, ene(20), true, ene(10), true));
        assertEquals(Accion.NADA, ReglaVencimiento.accion(EstadoSuscripcion.CANCELADA, VENCE, ene(20), true, ene(10), true));
    }

    @Test
    void sinVencimientoNoHaceNada() {
        assertEquals(Accion.NADA, ReglaVencimiento.accion(EstadoSuscripcion.ACTIVA, null, ene(20), false, null, false));
    }

    @Test
    void situaciones() {
        assertEquals(Situacion.AL_DIA, ReglaVencimiento.situacion(EstadoSuscripcion.ACTIVA, VENCE, ene(6)));
        assertEquals(Situacion.POR_VENCER, ReglaVencimiento.situacion(EstadoSuscripcion.ACTIVA, VENCE, ene(7)));
        assertEquals(Situacion.POR_VENCER, ReglaVencimiento.situacion(EstadoSuscripcion.ACTIVA, VENCE, ene(9)));
        assertEquals(Situacion.EN_GRACIA, ReglaVencimiento.situacion(EstadoSuscripcion.PRUEBA, VENCE, ene(10)));
        assertEquals(Situacion.SIN_VENCIMIENTO, ReglaVencimiento.situacion(EstadoSuscripcion.ACTIVA, null, ene(10)));
        assertEquals(Situacion.SUSPENDIDA, ReglaVencimiento.situacion(EstadoSuscripcion.SUSPENDIDA, VENCE, ene(10)));
        assertEquals(Situacion.CANCELADA, ReglaVencimiento.situacion(EstadoSuscripcion.CANCELADA, null, ene(10)));
    }

    @Test
    void graciaHastaEsElTercerDiaDespuesDeVencer() {
        assertEquals(ene(13), ReglaVencimiento.graciaHasta(VENCE));
    }
}
