package com.proyecto.supply_core.reorden.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.web.WebTestBase;
import com.proyecto.supply_core.reorden.dto.CronogramaResponse;
import com.proyecto.supply_core.reorden.service.ReabastecimientoService;

/** Permisos y parámetros de {@code GET /api/reabastecimiento/cronograma} (spec 058-B). */
@WebMvcTest(ReabastecimientoController.class)
class ReabastecimientoControllerTest extends WebTestBase {

    @MockitoBean
    private ReabastecimientoService reabastecimientoService;

    private static CronogramaResponse cronograma() {
        return new CronogramaResponse(LocalDate.of(2026, 11, 18), List.of(new CronogramaResponse.MesCronograma("2026-11",
                List.of(), List.of(), new BigDecimal("0.00"), 0)));
    }

    @Test
    void elCronogramaLoVenQuienesTienenReabastecimientoVerYPorDefectoPideTresMeses() throws Exception {
        when(reabastecimientoService.cronograma(3)).thenReturn(cronograma());

        for (String rol : new String[] { "ADMIN_COMPRAS", "COMPRADOR", "ALMACENISTA", "AUDITOR" }) {
            mvc.perform(get("/api/reabastecimiento/cronograma").header(HttpHeaders.AUTHORIZATION, bearer(rol)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.meses[0].mes").value("2026-11"))
                    .andExpect(jsonPath("$.meses[0].totalEstimado").value(0.0));
        }
        verify(reabastecimientoService, org.mockito.Mockito.atLeastOnce()).cronograma(3);
    }

    @Test
    void sinReabastecimientoVerEsProhibidoYSinSesionNoAutenticado() throws Exception {
        mvc.perform(get("/api/reabastecimiento/cronograma").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/reabastecimiento/cronograma").header(HttpHeaders.AUTHORIZATION, bearerProveedor(40L)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/reabastecimiento/cronograma")).andExpect(status().isUnauthorized());
    }

    @Test
    void losMesesInvalidosVuelvenComoPeticionIncorrecta() throws Exception {
        when(reabastecimientoService.cronograma(7))
                .thenThrow(new ParametroInvalidoException("MESES_INVALIDO", "Los meses del cronograma van de 1 a 6."));

        mvc.perform(get("/api/reabastecimiento/cronograma?meses=7").header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("MESES_INVALIDO"));
    }
}
