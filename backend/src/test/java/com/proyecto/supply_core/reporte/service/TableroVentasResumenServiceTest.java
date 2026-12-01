package com.proyecto.supply_core.reporte.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.reporte.dto.TableroVentasResumen;
import com.proyecto.supply_core.reporte.enums.PeriodoTablero;

/** Cálculo puro del resumen de ventas del tablero (spec 040): periodos, serie, etiquetas y pico. */
class TableroVentasResumenServiceTest {

    /** Miércoles 2026-12-02: la semana empieza el lunes 30 de noviembre y el mes el 1 de diciembre. */
    private static final LocalDate HOY = LocalDate.of(2026, 12, 2);

    /** Cada periodo empieza donde debe. */
    @Test
    void cadaPeriodoEmpiezaEnSuDia() {
        assertEquals(HOY, TableroVentasResumenService.desde(PeriodoTablero.HOY, HOY));
        assertEquals(LocalDate.of(2026, 11, 30), TableroVentasResumenService.desde(PeriodoTablero.SEMANA, HOY));
        assertEquals(LocalDate.of(2026, 12, 1), TableroVentasResumenService.desde(PeriodoTablero.MES, HOY));
    }

    /** Las horas salen en formato de 12 horas. */
    @Test
    void laEtiquetaDeHoraEsDe12Horas() {
        assertEquals("7 a. m.", TableroVentasResumenService.etiquetaHora(7));
        assertEquals("12 p. m.", TableroVentasResumenService.etiquetaHora(12));
        assertEquals("9 p. m.", TableroVentasResumenService.etiquetaHora(21));
        assertEquals("12 a. m.", TableroVentasResumenService.etiquetaHora(0));
    }

    /** Hoy muestra de 7 a. m. a 9 p. m. y se amplía si hubo ventas fuera de ese horario. */
    @Test
    void laSerieDeHoyVaDeSieteANueveYSeAmpliaConVentasFueraDeHorario() {
        List<TableroVentasResumen.Punto> normal = TableroVentasResumenService.construir(true, HOY, HOY,
                Map.of("10", new BigDecimal("500")));
        assertEquals(15, normal.size());
        assertEquals("07", normal.get(0).clave());
        assertEquals(0, new BigDecimal("500").compareTo(normal.get(3).neto()));
        List<TableroVentasResumen.Punto> ampliada = TableroVentasResumenService.construir(true, HOY, HOY,
                Map.of("06", new BigDecimal("100"), "22", new BigDecimal("50")));
        assertEquals(17, ampliada.size());
        assertEquals("06", ampliada.get(0).clave());
        assertEquals("22", ampliada.get(16).clave());
    }

    /** Semana y mes van por día, con ceros donde no hubo ventas. */
    @Test
    void laSerieDeSemanaVaPorDiaConCeros() {
        List<TableroVentasResumen.Punto> serie = TableroVentasResumenService.construir(false,
                LocalDate.of(2026, 11, 30), HOY, Map.of("2026-12-01", new BigDecimal("900")));
        assertEquals(3, serie.size());
        assertEquals("2026-11-30", serie.get(0).clave());
        assertEquals(0, BigDecimal.ZERO.compareTo(serie.get(0).neto()));
        assertEquals(0, new BigDecimal("900").compareTo(serie.get(1).neto()));
    }

    /** El pico es el punto con más ventas; sin ventas no hay pico. */
    @Test
    void elPicoEsElPuntoConMasVentas() {
        List<TableroVentasResumen.Punto> serie = TableroVentasResumenService.construir(true, HOY, HOY,
                Map.of("09", new BigDecimal("100"), "15", new BigDecimal("700"), "18", new BigDecimal("300")));
        assertEquals("15", TableroVentasResumenService.pico(serie).clave());
        assertNull(TableroVentasResumenService.pico(TableroVentasResumenService.construir(true, HOY, HOY, Map.of())));
    }
}
