package com.proyecto.supply_core.compra.clasificacion.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Criticidad y cuadrante más crítico (spec 059). */
class CuadranteTest {

    @Test
    void vacioNoTieneCuadranteMasCritico() {
        assertTrue(Cuadrante.masCritico(List.of()).isEmpty());
        assertTrue(Cuadrante.masCritico(Arrays.asList((Cuadrante) null)).isEmpty());
    }

    @Test
    void unoSolo() {
        assertEquals(Cuadrante.RUTINARIO, Cuadrante.masCritico(List.of(Cuadrante.RUTINARIO)).orElseThrow());
    }

    @Test
    void empateDeCriticidadDevuelveElMismo() {
        assertEquals(Cuadrante.APALANCADO,
                Cuadrante.masCritico(List.of(Cuadrante.APALANCADO, Cuadrante.APALANCADO)).orElseThrow());
    }

    @Test
    void conLosCuatroGanaElEstrategicoYElCuelloDeBotellaPasaAlApalancado() {
        assertEquals(Cuadrante.ESTRATEGICO, Cuadrante.masCritico(List.of(Cuadrante.RUTINARIO, Cuadrante.APALANCADO,
                Cuadrante.CUELLO_BOTELLA, Cuadrante.ESTRATEGICO)).orElseThrow());
        assertEquals(Cuadrante.CUELLO_BOTELLA, Cuadrante.masCritico(List.of(Cuadrante.RUTINARIO, Cuadrante.APALANCADO,
                Cuadrante.CUELLO_BOTELLA)).orElseThrow());
        assertEquals(4, Cuadrante.ESTRATEGICO.criticidad());
        assertEquals(1, Cuadrante.RUTINARIO.criticidad());
    }
}
