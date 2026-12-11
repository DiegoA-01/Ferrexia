package com.proyecto.supply_core.proveedor.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.proveedor.calificacion.dto.PesosIndicadores;

/** Score ponderado por los pesos del cuadrante (spec 059). */
class IndicadoresEvaluacionTest {

    /** Pesos estratégicos de D60: puntualidad 25, cantidad 15, calidad 25, precio 10, respuesta 15, incidencias 10. */
    private static final PesosIndicadores ESTRATEGICO = new PesosIndicadores(new BigDecimal("25"),
            new BigDecimal("15"), new BigDecimal("25"), new BigDecimal("10"), new BigDecimal("15"),
            new BigDecimal("10"));

    private static BigDecimal n(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    @Test
    void conTodosLosIndicadoresEsLaSumaPonderada() {
        var i = new IndicadoresEvaluacion(n("80"), n("100"), n("100"), n("60"), n("50"), n("100"));
        // (25*80 + 15*100 + 25*60 + 10*50 + 15*100 + 10*100) / 100 = 8000 / 100 = 80
        assertEquals(new BigDecimal("80.00"), i.scorePonderado(ESTRATEGICO));
    }

    @Test
    void unIndicadorSinDatosRepartePesoEntreLosDemas() {
        // puntualidad 80, cantidad 100, calidad 60, precio sin datos, respuesta 100, incidencias 100
        var i = new IndicadoresEvaluacion(n("80"), n("100"), n("100"), n("60"), null, n("100"));
        // (25*80 + 15*100 + 25*60 + 15*100 + 10*100) / 90 = 7500 / 90
        assertEquals(new BigDecimal("83.33"), i.scorePonderado(ESTRATEGICO));
        assertEquals(new BigDecimal("88.00"), i.score()); // el promedio simple daría otra cosa
    }

    @Test
    void sinNingunDatoEsNull() {
        assertNull(new IndicadoresEvaluacion(null, null, null, null, null, null).scorePonderado(ESTRATEGICO));
    }

    @Test
    void siLosPesosDeLosQueTienenDatosSumanCeroEsNull() {
        var soloPrecio = new IndicadoresEvaluacion(null, null, null, null, n("90"), null);
        var pesos = new PesosIndicadores(n("50"), n("50"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO);
        // el indicador con dato (precio) pesa 0: no se puede ponderar, quien llama usa score()
        assertNull(soloPrecio.scorePonderado(pesos));
        assertEquals(new BigDecimal("90.00"), soloPrecio.score());
    }
}
