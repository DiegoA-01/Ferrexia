package com.proyecto.supply_core.reporte.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.reporte.enums.IndicadorCompras;
import com.proyecto.supply_core.reporte.enums.IndicadorCompras.Semaforo;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.FacturaPagada;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.GastoOrden;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.LineaAhorro;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.OrdenRecibida;
import com.proyecto.supply_core.reporte.service.CalculadoraIndicadoresCompras.SolicitudOrden;

/** Spec 057: cada indicador con datos armados y calculados a mano. */
class CalculadoraIndicadoresComprasTest {

    private static LocalDate nov(int dia) {
        return LocalDate.of(2026, 11, dia);
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void otifCuentaSoloLasATiempoYCompletas() {
        var r = CalculadoraIndicadoresCompras.otif(List.of(
                new OrdenRecibida("OC-1", "A", nov(20), nov(19), true),    // antes y completa: cumple
                new OrdenRecibida("OC-2", "A", nov(20), nov(20), false),   // a tiempo pero incompleta
                new OrdenRecibida("OC-3", "B", nov(20), nov(23), true),    // 3 días tarde
                new OrdenRecibida("OC-4", "B", nov(20), nov(20), true)));  // el mismo día: cumple

        assertEquals(bd("50.00"), r.valor());
        assertEquals(4, r.casos());
        var tarde = r.detalle().stream().filter(f -> f.referencia().equals("OC-3")).findFirst().orElseThrow();
        assertEquals(bd("3"), tarde.valor());
        assertFalse(tarde.cumple());
        assertTrue(tarde.descripcion().startsWith("Llegó 3 día(s) tarde"));
        assertFalse(r.detalle().get(0).cumple(), "primero las que no cumplen");
    }

    @Test
    void diasDeLaSolicitudALaOrdenEnDiasHabiles() {
        // lunes 23 → viernes 27 = 4 días hábiles; lunes 23 → martes 24 = 1
        var r = CalculadoraIndicadoresCompras.diasSolicitudOrden(List.of(
                new SolicitudOrden("SOL-1", "OC-1", "A", nov(23), nov(27)),
                new SolicitudOrden("SOL-2", "OC-2", "B", nov(23), nov(24))), bd("3"));

        assertEquals(bd("2.50"), r.valor());
        assertEquals("OC-1", r.detalle().get(0).referencia(), "la más demorada primero");
        assertFalse(r.detalle().get(0).cumple());
        assertTrue(r.detalle().get(1).cumple());
    }

    @Test
    void ahorroContraLaMedianaYContraElUltimoPrecio() {
        // Línea 1: 10 und, ofertas 100/120/140 (mediana 120), se pagó 100 → ahorro 200 sobre 1.200; último 110
        // Línea 2: 5 und, ofertas 50/70 (mediana 60), se pagó 70 → sobrecosto 50 sobre 300; sin compra anterior
        var r = CalculadoraIndicadoresCompras.ahorro(List.of(
                new LineaAhorro("OC-1", "A", "P1", bd("10"), bd("100"), List.of(bd("100"), bd("120"), bd("140")), bd("110")),
                new LineaAhorro("OC-2", "B", "P2", bd("5"), bd("70"), List.of(bd("50"), bd("70")), null)));

        assertEquals(bd("10.00"), r.valor(), "(200 − 50) / 1.500");
        assertEquals(bd("9.09"), r.secundario(), "100 / 1.100");
        assertEquals(2, r.casos());
        assertEquals(bd("200.00"), r.detalle().get(0).valor());
        assertFalse(r.detalle().get(1).cumple(), "pagar más que la mediana no ayuda");
    }

    @Test
    void ahorroSinOfertasNoTieneValor() {
        var r = CalculadoraIndicadoresCompras.ahorro(List.of(
                new LineaAhorro("OC-1", "A", "P1", bd("10"), bd("100"), List.of(), null)));
        assertNull(r.valor());
        assertNull(r.secundario());
        assertEquals(0, r.casos());
    }

    @Test
    void medianaConNumeroParEImpar() {
        assertEquals(bd("120"), CalculadoraIndicadoresCompras.mediana(List.of(bd("140"), bd("100"), bd("120"))));
        assertEquals(bd("60.0000"), CalculadoraIndicadoresCompras.mediana(List.of(bd("70"), bd("50"))));
        assertNull(CalculadoraIndicadoresCompras.mediana(List.of()));
    }

    @Test
    void comprasConContratoSobreElGastoTotal() {
        var r = CalculadoraIndicadoresCompras.comprasConContrato(List.of(
                new GastoOrden("OC-1", "A", true, bd("300")),
                new GastoOrden("OC-2", "B", false, bd("700"))));
        assertEquals(bd("30.00"), r.valor());
        assertEquals(2, r.casos());
    }

    @Test
    void diasParaPagarNoCuentaNegativos() {
        var r = CalculadoraIndicadoresCompras.diasPago(List.of(
                new FacturaPagada("F-1", "OC-1", "A", nov(1), LocalDate.of(2026, 12, 1)),   // 30 días
                new FacturaPagada("F-2", "OC-2", "B", nov(10), nov(5))), bd("30"));          // antes de la factura: 0
        assertEquals(bd("15.00"), r.valor());
        assertTrue(r.detalle().get(0).cumple());
    }

    @Test
    void sinCasosNoHayValor() {
        assertNull(CalculadoraIndicadoresCompras.otif(List.of()).valor());
        assertNull(CalculadoraIndicadoresCompras.diasSolicitudOrden(List.of(), null).valor());
        assertNull(CalculadoraIndicadoresCompras.comprasConContrato(List.of()).valor());
        assertNull(CalculadoraIndicadoresCompras.diasPago(List.of(), null).valor());
    }

    @Test
    void semaforoSegunSiConvieneAltoOBajo() {
        var otif = IndicadorCompras.OTIF;   // meta 90, mayor es mejor; amarillo desde 81
        assertEquals(Semaforo.VERDE, otif.semaforo(bd("90"), bd("90")));
        assertEquals(Semaforo.AMARILLO, otif.semaforo(bd("81"), bd("90")));
        assertEquals(Semaforo.ROJO, otif.semaforo(bd("80.99"), bd("90")));

        var dias = IndicadorCompras.DIAS_SOLICITUD_ORDEN;   // meta 5, menor es mejor; amarillo hasta 5,5
        assertEquals(Semaforo.VERDE, dias.semaforo(bd("5"), bd("5")));
        assertEquals(Semaforo.AMARILLO, dias.semaforo(bd("5.5"), bd("5")));
        assertEquals(Semaforo.ROJO, dias.semaforo(bd("5.51"), bd("5")));
        assertNull(dias.semaforo(null, bd("5")));
    }
}
