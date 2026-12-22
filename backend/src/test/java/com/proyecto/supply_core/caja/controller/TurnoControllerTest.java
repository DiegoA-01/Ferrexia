package com.proyecto.supply_core.caja.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MvcResult;

import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse.SoporteArqueo;
import com.proyecto.supply_core.caja.dto.SemaforoArqueoResponse;
import com.proyecto.supply_core.caja.dto.SemaforoArqueoResponse.MedioSemaforo;
import com.proyecto.supply_core.caja.dto.TurnoResponse;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.enums.ResultadoMedio;
import com.proyecto.supply_core.caja.service.ArqueoService;
import com.proyecto.supply_core.caja.service.ArqueoSoporteService;
import com.proyecto.supply_core.caja.service.TurnoService;
import com.proyecto.supply_core.common.web.WebTestBase;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rutas nuevas del prearqueo y el arqueo final (spec 066): acceso por permiso, validación y que el semáforo no lleve
 * más claves que las documentadas. Los servicios van simulados.
 */
@WebMvcTest(TurnoController.class)
class TurnoControllerTest extends WebTestBase {

    private static final String CONTEO = "{\"contadoEfectivo\":50000,\"contadoOtros\":{\"TARJETA_DEBITO\":0,"
            + "\"TARJETA_CREDITO\":0,\"TRANSFERENCIA\":0,\"BILLETERA\":0}}";

    @MockitoBean private TurnoService turnoService;
    @MockitoBean private ArqueoService arqueoService;
    @MockitoBean private ArqueoSoporteService arqueoSoporteService;

    private final MockMultipartFile pdf = new MockMultipartFile("archivo", "datafono.pdf", "application/pdf", "%PDF-1.7".getBytes());

    /** @return semáforo de prueba con los cinco medios */
    private static SemaforoArqueoResponse semaforo() {
        List<MedioSemaforo> medios = java.util.Arrays.stream(MedioPago.values())
                .map(m -> new MedioSemaforo(m, m == MedioPago.EFECTIVO ? ResultadoMedio.NO_CUADRA : ResultadoMedio.CUADRA, false))
                .toList();
        return new SemaforoArqueoResponse(5L, EstadoTurno.EN_ARQUEO, 1, 2, false, medios);
    }

    /** Sin token las seis rutas nuevas responden 401. */
    @Test
    void sinTokenLasRutasNuevasPidenSesion() throws Exception {
        mvc.perform(post("/api/turnos/5/prearqueo").contentType(MediaType.APPLICATION_JSON).content(CONTEO))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/turnos/5/prearqueo")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/turnos/5/arqueo").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/turnos/5/soportes").file(pdf).param("medio", "TRANSFERENCIA"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/turnos/5/arqueo")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/turnos/5/recuento").contentType(MediaType.APPLICATION_JSON).content(CONTEO))
                .andExpect(status().isUnauthorized());
    }

    /** Quien no tiene TURNO_OPERAR (vendedor) no hace prearqueo, arqueo ni soportes. */
    @Test
    void sinTurnoOperarSeRespondePermisoRequerido() throws Exception {
        String vendedor = bearer("VENDEDOR");
        mvc.perform(post("/api/turnos/5/prearqueo").header(HttpHeaders.AUTHORIZATION, vendedor)
                        .contentType(MediaType.APPLICATION_JSON).content(CONTEO))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
        mvc.perform(post("/api/turnos/5/arqueo").header(HttpHeaders.AUTHORIZATION, vendedor)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
        mvc.perform(multipart("/api/turnos/5/soportes").file(pdf).param("medio", "TRANSFERENCIA")
                        .header(HttpHeaders.AUTHORIZATION, vendedor))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
    }

    /** El cajero no recuenta; el auditor ve el arqueo pero no cuenta. */
    @Test
    void elRecuentoEsDeQuienSupervisaYElAuditorSoloLee() throws Exception {
        when(arqueoService.prearqueo(any(), any())).thenReturn(semaforo());
        when(arqueoService.detalle(5L)).thenReturn(new ArqueoDetalleResponse(5L, EstadoTurno.CERRADO, null, Map.of(),
                List.of(), List.of(), List.of(), new java.math.BigDecimal("2000")));

        mvc.perform(post("/api/turnos/5/recuento").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON).content(CONTEO))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/turnos/5/prearqueo").header(HttpHeaders.AUTHORIZATION, bearer("AUDITOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(CONTEO))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/turnos/5/arqueo").header(HttpHeaders.AUTHORIZATION, bearer("AUDITOR")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.turnoId").value(5));
        mvc.perform(post("/api/turnos/5/prearqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON).content(CONTEO))
                .andExpect(status().isOk());
    }

    /** El JSON del prearqueo solo tiene las claves documentadas: ningún monto, ni siquiera por error. */
    @Test
    void elSemaforoNoTraeMasClavesQueLasDocumentadas() throws Exception {
        when(arqueoService.prearqueo(any(), any())).thenReturn(semaforo());
        when(arqueoService.semaforo(5L)).thenReturn(semaforo());

        for (MvcResult r : new MvcResult[] {
                mvc.perform(post("/api/turnos/5/prearqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON).content(CONTEO)).andExpect(status().isOk()).andReturn(),
                mvc.perform(get("/api/turnos/5/prearqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO")))
                        .andExpect(status().isOk()).andReturn() }) {
            JsonNode raiz = JsonMapper.builder().build().readTree(r.getResponse().getContentAsString());
            Set<String> claves = new TreeSet<>();
            raiz.propertyNames().forEach(claves::add);
            org.junit.jupiter.api.Assertions.assertEquals(
                    new TreeSet<>(List.of("turnoId", "estadoTurno", "intento", "recuentosRestantes", "todoCuadra", "medios")), claves);
            Set<String> clavesMedio = new TreeSet<>();
            raiz.get("medios").get(0).propertyNames().forEach(clavesMedio::add);
            org.junit.jupiter.api.Assertions.assertEquals(new TreeSet<>(List.of("medio", "resultado", "tieneSoporte")), clavesMedio);
            org.junit.jupiter.api.Assertions.assertEquals(5, raiz.get("medios").size());
        }
    }

    /** El arqueo final entrega el turno cerrado al servicio de turnos. */
    @Test
    void elArqueoFinalLlamaAlServicioDeTurnos() throws Exception {
        TurnoResponse cerrado = org.mockito.Mockito.mock(TurnoResponse.class);
        when(turnoService.confirmarArqueo(any(), any())).thenReturn(cerrado);

        mvc.perform(post("/api/turnos/5/arqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"observacion\":\"ok\",\"aceptoDiferencia\":true}"))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(turnoService).confirmarArqueo(org.mockito.ArgumentMatchers.eq(5L),
                org.mockito.ArgumentMatchers.argThat(r -> r.aceptoDiferencia() && "ok".equals(r.observacion())));
    }

    /** El soporte sube como multipart con el medio y responde 201. */
    @Test
    void elSoporteSubeComoMultipart() throws Exception {
        when(arqueoSoporteService.subir(any(), any(), any())).thenReturn(
                new SoporteArqueo(1L, MedioPago.TRANSFERENCIA, 40L, "datafono.pdf", "Cajero", LocalDateTime.now()));

        mvc.perform(multipart("/api/turnos/5/soportes").file(pdf).param("medio", "TRANSFERENCIA")
                        .header(HttpHeaders.AUTHORIZATION, bearer("CAJERO")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.documentoId").value(40));
    }

    /** Validación: observación de 501 caracteres, id 0 y soporte sin archivo responden 400. */
    @Test
    void laEntradaInvalidaSeRechazaConBadRequest() throws Exception {
        String larga = "x".repeat(501);
        mvc.perform(post("/api/turnos/5/prearqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contadoEfectivo\":1,\"observacion\":\"" + larga + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/turnos/5/arqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"observacion\":\"" + larga + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/turnos/0/prearqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON).content(CONTEO))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/turnos/0/arqueo").header(HttpHeaders.AUTHORIZATION, bearer("CAJERO")))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/turnos/5/soportes").param("medio", "TRANSFERENCIA")
                        .header(HttpHeaders.AUTHORIZATION, bearer("CAJERO")))
                .andExpect(status().isBadRequest());
    }
}
