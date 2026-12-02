package com.proyecto.supply_core.reporte.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import com.proyecto.supply_core.reporte.dto.AnulacionesReporte;
import com.proyecto.supply_core.reporte.dto.AnulacionesReporte.Fila;

/** Reporte de ventas anuladas (spec 049): filtros, totales, anulaciones por persona y página, calculados en Java. */
class AnulacionesReporteServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 2);

    /**
     * @param consecutivo consecutivo
     * @param caja        caja
     * @param cajero      cajero
     * @param anulo       quien anuló
     * @param total       total
     * @param origen      origen
     * @return fila de prueba
     */
    private static Fila fila(String consecutivo, long caja, long cajero, long anulo, String total, String origen) {
        return new Fila(1L, consecutivo, HOY.minusDays(40).atStartOfDay(), HOY.atTime(10, 0), caja, "Caja " + caja,
                cajero, "Cajero " + cajero, anulo, "Persona " + anulo, anulo == 9 ? "Supervisor" : null, "Error",
                new BigDecimal(total), origen);
    }

    private final List<Fila> periodo = List.of(
            fila("A-1", 1, 5, 5, "10000", "MISMO_TURNO"),
            fila("A-2", 1, 5, 9, "5000.50", "MISMO_TURNO"),
            fila("A-3", 2, 6, 9, "20000", "TURNO_CERRADO"));

    /** Los totales cuentan todo el filtro y las personas salen de más a menos anulaciones. */
    @Test
    void sumaElFiltroCompletoYAgrupaPorPersona() {
        AnulacionesReporte r = AnulacionesReporteService.armar(HOY, HOY, periodo, periodo, PageRequest.of(0, 2));

        assertThat(r.totales().anulaciones()).isEqualTo(3);
        assertThat(r.totales().total()).isEqualByComparingTo("35000.50");
        assertThat(r.totales().deTurnoCerrado()).isEqualTo(1);
        assertThat(r.pagina().contenido()).hasSize(2);
        assertThat(r.pagina().totalElementos()).isEqualTo(3);
        assertThat(r.pagina().totalPaginas()).isEqualTo(2);
        assertThat(r.porPersona()).extracting(AnulacionesReporte.PorPersona::nombre)
                .containsExactly("Persona 9", "Persona 5");
        assertThat(r.porPersona().getFirst().anulaciones()).isEqualTo(2);
        assertThat(r.porPersona().getFirst().total()).isEqualByComparingTo("25000.50");
    }

    /** La segunda página trae lo que falta y una página fuera de rango queda vacía. */
    @Test
    void paginaLasFilas() {
        assertThat(AnulacionesReporteService.armar(HOY, HOY, periodo, periodo, PageRequest.of(1, 2)).pagina()
                .contenido()).extracting(Fila::consecutivo).containsExactly("A-3");
        assertThat(AnulacionesReporteService.armar(HOY, HOY, periodo, periodo, PageRequest.of(9, 2)).pagina()
                .contenido()).isEmpty();
        assertThat(AnulacionesReporteService.armar(HOY, HOY, periodo, periodo, null).pagina().contenido()).hasSize(3);
    }

    /** Los filtros de caja, cajero y quien anuló se combinan; los selectores no dependen de ellos. */
    @Test
    void filtraPorCajaCajeroYQuienAnulo() {
        assertThat(AnulacionesReporteService.filtrar(periodo, 1L, null, null)).hasSize(2);
        assertThat(AnulacionesReporteService.filtrar(periodo, 1L, 5L, 9L)).extracting(Fila::consecutivo)
                .containsExactly("A-2");
        assertThat(AnulacionesReporteService.filtrar(periodo, 2L, 5L, null)).isEmpty();

        AnulacionesReporte r = AnulacionesReporteService.armar(HOY, HOY, periodo,
                AnulacionesReporteService.filtrar(periodo, 2L, null, null), PageRequest.of(0, 20));
        assertThat(r.totales().anulaciones()).isEqualTo(1);
        assertThat(r.cajas()).hasSize(2);
        assertThat(r.cajeros()).hasSize(2);
        assertThat(r.anuladores()).hasSize(2);
    }

    /** Sin anulaciones todo queda en cero y sin páginas. */
    @Test
    void sinAnulacionesTodoEnCero() {
        AnulacionesReporte r = AnulacionesReporteService.armar(HOY, HOY, List.of(), List.of(), PageRequest.of(0, 20));

        assertThat(r.totales().anulaciones()).isZero();
        assertThat(r.totales().total()).isEqualByComparingTo("0");
        assertThat(r.pagina().contenido()).isEmpty();
        assertThat(r.porPersona()).isEmpty();
        assertThat(r.pagina().totalPaginas()).isZero();
    }

    /** Una anulación sin dato de quien anuló (venta antigua) se agrupa como "Sin dato". */
    @Test
    void quienAnuloVacioSeAgrupaComoSinDato() {
        Fila sinDato = new Fila(7L, "A-7", LocalDateTime.now(), LocalDateTime.now(), 1L, "Caja 1", 5L, "Cajero 5", null,
                null, null, "Error", new BigDecimal("100"), "MISMO_TURNO");
        AnulacionesReporte r = AnulacionesReporteService.armar(HOY, HOY, List.of(sinDato), List.of(sinDato), null);

        assertThat(r.porPersona().getFirst().nombre()).isEqualTo("Sin dato");
        assertThat(r.anuladores()).isEmpty();
    }
}
