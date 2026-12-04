package com.proyecto.supply_core.reorden.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.compra.clasificacion.dto.ClaseAbcXyz;
import com.proyecto.supply_core.reorden.dto.ReabastecimientoItem;
import com.proyecto.supply_core.reorden.dto.ReabastecimientoResponse;
import com.proyecto.supply_core.reorden.enums.EstadoReabastecimiento;
import com.proyecto.supply_core.reporte.dto.ClaseRotacion;
import com.proyecto.supply_core.reporte.dto.RotacionItem;

/**
 * Cálculo del plan con números a mano. Hoy es miércoles 18 de noviembre de 2026; el proveedor tarda 6 días hábiles
 * (llega el jueves 26: L = 8 días) y la seguridad es de 2 días hábiles (hasta el lunes 30: S = 4 días).
 * Consumo: 90 unidades en 90 días = 1 por día. Punto de pedido = 1 × (8 + 4) = 12.
 */
class ReabastecimientoCalculoTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 18);
    private static final ReabastecimientoService.Parametros PLAZO_6 =
            new ReabastecimientoService.Parametros(6, true, 2, 30, false);

    private static RotacionItem rotacion(String stock, String minimo, String salidas) {
        return new RotacionItem(1L, "TOR-001", "Tornillo", "Tornillería", "UND", new BigDecimal(stock),
                new BigDecimal(minimo), new BigDecimal(salidas), BigDecimal.ZERO, BigDecimal.ONE, null, null, null, null,
                null, ClaseRotacion.MEDIA, false);
    }

    private static ReabastecimientoItem calcular(String stock, String minimo, String salidas, String maximo,
            String porRecibir) {
        return ReabastecimientoService.calcular(rotacion(stock, minimo, salidas),
                maximo == null ? null : new BigDecimal(maximo), new BigDecimal(porRecibir), BigDecimal.ZERO, 90, PLAZO_6,
                null, HOY);
    }

    private static void igual(String esperado, BigDecimal real) {
        assertEquals(0, new BigDecimal(esperado).compareTo(real), "esperado " + esperado + " y fue " + real);
    }

    private static ReabastecimientoItem calcularBajoPedido(String stock, String minimo, String salidas, String porRecibir) {
        return ReabastecimientoService.calcular(rotacion(stock, minimo, salidas), null, new BigDecimal(porRecibir),
                BigDecimal.ZERO, 90, new ReabastecimientoService.Parametros(6, true, 2, 30, true), null, HOY);
    }

    @Test
    void laSeguridadSubeSegunLaClaseAbcXyz() {
        // AY y BZ: defecto x 1,5 hacia arriba; AZ: x 2; el resto y sin clasificar: igual (D48)
        assertEquals(5, ReabastecimientoService.seguridadPorClase(3, new ClaseAbcXyz("A", "Y")));
        assertEquals(5, ReabastecimientoService.seguridadPorClase(3, new ClaseAbcXyz("B", "Z")));
        assertEquals(6, ReabastecimientoService.seguridadPorClase(3, new ClaseAbcXyz("A", "Z")));
        assertEquals(3, ReabastecimientoService.seguridadPorClase(3, new ClaseAbcXyz("A", "X")));
        assertEquals(3, ReabastecimientoService.seguridadPorClase(3, new ClaseAbcXyz("C", "Z")));
        assertEquals(3, ReabastecimientoService.seguridadPorClase(3, new ClaseAbcXyz("A", null)));
        assertEquals(3, ReabastecimientoService.seguridadPorClase(3, null));
        // multiplicar 0 da 0
        assertEquals(0, ReabastecimientoService.seguridadPorClase(0, new ClaseAbcXyz("A", "Z")));
        assertEquals(0, ReabastecimientoService.seguridadPorClase(0, new ClaseAbcXyz("A", "Y")));
        assertEquals(4, ReabastecimientoService.seguridadPorClase(2, new ClaseAbcXyz("A", "Z")));
    }

    @Test
    void soloLaClaseCzSeCompraBajoPedido() {
        assertTrue(ReabastecimientoService.esBajoPedido(new ClaseAbcXyz("C", "Z")));
        assertTrue(!ReabastecimientoService.esBajoPedido(new ClaseAbcXyz("C", "Y")));
        assertTrue(!ReabastecimientoService.esBajoPedido(new ClaseAbcXyz("A", "Z")));
        assertTrue(!ReabastecimientoService.esBajoPedido(new ClaseAbcXyz("C", null)));
        assertTrue(!ReabastecimientoService.esBajoPedido(null));
    }

    @Test
    void czBajoElMinimoPideSoloLoQueFaltaParaElMinimo() {
        // mínimo 10, stock 4, por recibir 2: faltan 4 (no se lleva al máximo ni a la cobertura)
        ReabastecimientoItem i = calcularBajoPedido("4", "10", "90", "2");
        assertEquals(EstadoReabastecimiento.PEDIR_YA, i.estado());
        igual("4", i.cantidadSugerida());
        igual("4", i.cantidadComprar());
        assertTrue(i.bajoPedido());
        assertEquals(HOY, i.pedirAntesDe());
        assertEquals("Comprar bajo pedido (CZ): está bajo el mínimo.", i.motivo());
        igual("4", i.cantidadProximaCompra());
        igual("1", i.consumoDiario());   // el consumo se sigue mostrando
    }

    @Test
    void czSobreElMinimoNoSePideAunqueConsumaMucho() {
        ReabastecimientoItem i = calcularBajoPedido("50", "10", "900", "0");
        assertEquals(EstadoReabastecimiento.OK, i.estado());
        igual("0", i.cantidadSugerida());
        assertNull(i.pedirAntesDe());
        assertEquals("Comprar bajo pedido (CZ): se pide cuando haya un pedido del cliente.", i.motivo());
        igual("0", i.cantidadProximaCompra());
        assertTrue(i.bajoPedido());
        // bajo el mínimo pero lo que viene en camino ya lo cubre: cantidad 0 y OK
        ReabastecimientoItem cubierto = calcularBajoPedido("4", "10", "90", "10");
        assertEquals(EstadoReabastecimiento.OK, cubierto.estado());
        igual("0", cubierto.cantidadSugerida());
    }

    @Test
    void laCantidadDeLaProximaCompraEsLoQueSePideraAlLlegarAlPuntoDePedido() {
        // consumo 1/día: objetivo 42, punto de pedido 12 -> 30
        ReabastecimientoItem ok = calcular("100", "0", "90", null, "0");
        assertEquals(EstadoReabastecimiento.OK, ok.estado());
        igual("0", ok.cantidadSugerida());
        igual("30", ok.cantidadProximaCompra());
        // con máximo 20 el objetivo se recorta a 20: 20 - 12 = 8
        igual("8", calcular("100", "0", "90", "20", "0").cantidadProximaCompra());
        // sin consumo no hay próxima compra
        igual("0", calcular("10", "5", "0", null, "0").cantidadProximaCompra());
        // si ya hay que pedir hoy, es la cantidad de hoy
        igual("32", calcular("10", "0", "90", null, "0").cantidadProximaCompra());
    }

    @Test
    void urgenteSiSeAcabaAntesDeQueLlegueUnPedidoHechoHoy() {
        ReabastecimientoItem i = calcular("5", "0", "90", null, "0");
        assertEquals(EstadoReabastecimiento.URGENTE, i.estado());
        assertEquals(LocalDate.of(2026, 11, 26), i.llegadaSiPidoHoy());
        assertEquals(LocalDate.of(2026, 11, 23), i.fechaAgotamiento());
        assertEquals(HOY, i.pedirAntesDe());
        assertEquals("Se acaba hacia el 23 de noviembre y un pedido hecho hoy llega el 26 de noviembre (6 días hábiles).",
                i.motivo());
        igual("37", i.cantidadSugerida());          // 1 × (8 + 4 + 30) − 5
    }

    @Test
    void pedirYaSiLoDisponibleNoCubrePlazoMasSeguridad() {
        ReabastecimientoItem i = calcular("10", "0", "90", null, "0");
        assertEquals(EstadoReabastecimiento.PEDIR_YA, i.estado());
        igual("12", i.puntoPedido());
        igual("32", i.cantidadSugerida());          // 42 − 10
        igual("10.0", i.diasCobertura());
    }

    @Test
    void prontoSiHayQuePedirEnLosProximosDiasHabiles() {
        ReabastecimientoItem i = calcular("15", "0", "90", null, "0");
        assertEquals(EstadoReabastecimiento.PRONTO, i.estado());
        // le sobran 3 días sobre el punto de pedido: el sábado 21, que no es hábil, pasa al viernes 20
        assertEquals(LocalDate.of(2026, 11, 20), i.pedirAntesDe());
    }

    @Test
    void okSiAlcanzaHolgadoYLoQueVieneEnCaminoCuenta() {
        ReabastecimientoItem holgado = calcular("100", "0", "90", null, "0");
        assertEquals(EstadoReabastecimiento.OK, holgado.estado());
        assertTrue(holgado.motivo().endsWith("de 2027."), holgado.motivo());   // otro año: lleva el año
        ReabastecimientoItem conOrden = calcular("10", "0", "90", null, "40");
        assertEquals(EstadoReabastecimiento.OK, conOrden.estado());
        igual("0", conOrden.cantidadSugerida());
    }

    @Test
    void elMaximoLimitaLaCantidadYElMinimoSubeElPuntoDePedido() {
        igual("10", calcular("10", "0", "90", "20", "0").cantidadSugerida());   // objetivo 42 limitado a 20
        ReabastecimientoItem conMinimo = calcular("40", "50", "90", null, "0");
        igual("50", conMinimo.puntoPedido());
        assertEquals(EstadoReabastecimiento.PEDIR_YA, conMinimo.estado());
    }

    @Test
    void noRedondeaDeMasCuandoElConsumoDiarioNoEsExacto() {
        // 690 en 90 días = 7,6667 por día; 690 × 42 ÷ 90 = 322 exactos − 60 = 262 (no 263)
        igual("262", calcular("60", "0", "690", null, "0").cantidadSugerida());
    }

    @Test
    void sinConsumoSoloPideSiEstaBajoElMinimo() {
        igual("0", calcular("10", "5", "0", "50", "0").cantidadSugerida());   // con máximo tampoco pide si no consume
        ReabastecimientoItem quieto = calcular("10", "5", "0", null, "0");
        assertEquals(EstadoReabastecimiento.SIN_CONSUMO, quieto.estado());
        assertNull(quieto.pedirAntesDe());
        igual("0", quieto.cantidadSugerida());
        ReabastecimientoItem bajo = calcular("2", "5", "0", "20", "0");
        assertEquals(EstadoReabastecimiento.PEDIR_YA, bajo.estado());
        igual("18", bajo.cantidadSugerida());       // hasta el máximo
    }

    @Test
    void elSobranteEsLoQueSuperaLoQueLaSedeNecesita() {
        // necesita 1 x (8 + 4 + 30) = 42: con 100 le sobran 58; con 40 no le sobra nada
        igual("58", calcular("100", "0", "90", null, "0").sobrante());
        igual("0", calcular("40", "0", "90", null, "0").sobrante());
        // nunca cede su mínimo: sin consumo y mínimo 30, de 50 cede 20
        igual("20", calcular("50", "30", "0", null, "0").sobrante());
    }

    @Test
    void sugiereTrasladarDesdeLaSedeConMasSobranteAntesDeComprar() {
        ReabastecimientoItem centro = calcular("10", "0", "90", null, "0");          // necesita 32
        ReabastecimientoItem norte = calcular("50", "0", "45", null, "0");           // le sobran 50 - 21 = 29
        ReabastecimientoItem sur = calcular("100", "0", "90", null, "0");            // le sobran 58
        ReabastecimientoResponse planCentro = new ReabastecimientoResponse(HOY, 90, 6, 2, 30, 0, 1, 0, 0, 0,
                List.of(centro));
        java.util.Map<Long, ReabastecimientoResponse> planes = java.util.Map.of(1L, planCentro,
                2L, new ReabastecimientoResponse(HOY, 90, 6, 2, 30, 0, 0, 0, 1, 0, List.of(norte)),
                3L, new ReabastecimientoResponse(HOY, 90, 6, 2, 30, 0, 0, 0, 1, 0, List.of(sur)));

        ReabastecimientoItem conTraslado = ReabastecimientoService.conTraslados(1L, planCentro, planes,
                java.util.Map.of(1L, "Centro", 2L, "Norte", 3L, "Sur")).items().get(0);

        igual("32", conTraslado.cantidadTraslado());                 // todo lo que necesita sale del Sur
        assertEquals("Sur", conTraslado.trasladoDesdeSede());
        igual("0", conTraslado.cantidadComprar());
        assertTrue(ReabastecimientoAvisoService.lineaDeSede(List.of(conTraslado))
                .contains("trasladar 32 UND desde Sur"));
    }

    @Test
    void sinSobranteEnOtraSedeTodoSeCompra() {
        ReabastecimientoItem centro = calcular("10", "0", "90", null, "0");
        ReabastecimientoResponse planCentro = new ReabastecimientoResponse(HOY, 90, 6, 2, 30, 0, 1, 0, 0, 0,
                List.of(centro));
        ReabastecimientoItem r = ReabastecimientoService.conTraslados(1L, planCentro,
                java.util.Map.of(1L, planCentro, 2L, new ReabastecimientoResponse(HOY, 90, 6, 2, 30, 0, 1, 0, 0, 0,
                        List.of(calcular("5", "0", "90", null, "0")))),
                java.util.Map.of(1L, "Centro", 2L, "Norte")).items().get(0);
        igual("0", r.cantidadTraslado());
        igual("32", r.cantidadComprar());
        assertEquals("comprar 32 UND", ReabastecimientoAvisoService.lineaDeSede(List.of(r)).replace("URGENTE ", "")
                .replace("TOR-001 (", "").replace(")", ""));
    }

    @Test
    void elMensajeDelResumenNombraLosProductosYLaCantidad() {
        ReabastecimientoItem urgente = calcular("5", "0", "90", null, "0");
        ReabastecimientoResponse plan = new ReabastecimientoResponse(HOY, 90, 6, 2, 30, 1, 0, 0, 0, 0, List.of(urgente));
        String mensaje = ReabastecimientoAvisoService.mensaje(plan, List.of(urgente));
        assertTrue(mensaje.contains("URGENTE TOR-001 - Tornillo (pedir 37 UND)"), mensaje);
        assertTrue(mensaje.startsWith("Hoy hay que pedir 1 producto(s)"), mensaje);
    }
}
