package com.proyecto.supply_core.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.pago.service.CalculadoraCalendarioPagos.Factura;

/** Spec 057: plazo de pago leído del texto y saldo de cada factura por semana de vencimiento. */
class CalculadoraCalendarioPagosTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void plazoSaleDeLasCondiciones() {
        assertEquals(30, CalculadoraCalendarioPagos.plazoDias("A 30 días. Flete incluido"));
        assertEquals(45, CalculadoraCalendarioPagos.plazoDias("Crédito 45 dias"));
        assertEquals(0, CalculadoraCalendarioPagos.plazoDias("Contado contra entrega"));
        assertEquals(30, CalculadoraCalendarioPagos.plazoDias(null));
        assertEquals(30, CalculadoraCalendarioPagos.plazoDias("Transporte por cuenta del proveedor"));
    }

    @Test
    void losPagosCubrenPrimeroLaFacturaMasVieja() {
        // OC-1: dos facturas de 100 (1 y 10 de nov, a 30 días) y 150 pagados → la vieja queda paga, la nueva debe 50
        // OC-2: una factura de 80 de contado el 20 de nov, sin pagos → vence el 20 (viernes)
        var cal = CalculadoraCalendarioPagos.calendario(List.of(
                new Factura("F-2", "OC-1", "A", LocalDate.of(2026, 11, 10), bd("100"), 30),
                new Factura("F-1", "OC-1", "A", LocalDate.of(2026, 11, 1), bd("100"), 30),
                new Factura("F-3", "OC-2", "B", LocalDate.of(2026, 11, 20), bd("80"), 0)),
                Map.of("OC-1", bd("150")), LocalDate.of(2026, 12, 3));

        assertEquals(bd("130"), cal.totalPendiente());
        assertEquals(bd("80"), cal.totalVencido());
        assertEquals(2, cal.semanas().size());
        var primera = cal.semanas().get(0);
        assertEquals(LocalDate.of(2026, 11, 16), primera.inicio(), "lunes de la semana del 20 de nov");
        assertTrue(primera.facturas().get(0).vencida());
        var segunda = cal.semanas().get(1);
        assertEquals(LocalDate.of(2026, 12, 7), segunda.inicio(), "10 nov + 30 = 10 dic, semana del lunes 7");
        assertEquals("F-2", segunda.facturas().get(0).numero());
        assertEquals(bd("50"), segunda.facturas().get(0).saldo());
        assertFalse(segunda.facturas().get(0).vencida());
    }

    @Test
    void sinSaldoNoApareceNada() {
        var cal = CalculadoraCalendarioPagos.calendario(List.of(
                new Factura("F-1", "OC-1", "A", LocalDate.of(2026, 11, 1), bd("100"), 30)),
                Map.of("OC-1", bd("100")), LocalDate.of(2026, 12, 3));
        assertEquals(0, cal.semanas().size());
        assertEquals(BigDecimal.ZERO, cal.totalPendiente());
    }
}
