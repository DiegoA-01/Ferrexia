package com.proyecto.supply_core.compra.clasificacion.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.web.WebTestBase;
import com.proyecto.supply_core.compra.clasificacion.dto.MatrizResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.RecalculoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.UmbralesResponse;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService;
import com.proyecto.supply_core.security.context.Modulos;

/** Permisos, módulo y validación de la API de clasificación de productos (spec 058). */
@WebMvcTest(ClasificacionController.class)
class ClasificacionControllerTest extends WebTestBase {

    private static final String BASE = "/api/compras/clasificacion";
    private static final List<String> VEN = List.of("ADMIN_SISTEMA", "ADMINISTRADOR", "ADMIN_COMPRAS", "COMPRADOR",
            "APROBADOR", "AUDITOR");
    private static final String CORRECCION = "{\"cuadrante\":\"ESTRATEGICO\",\"justificacion\":\"Es la pieza que para la linea\"}";
    private static final String UMBRALES = "{\"impacto\":80,\"riesgo\":50,\"xyzX\":0.5,\"xyzZ\":1,"
            + "\"minEstrategico\":2,\"minApalancado\":3,\"minCuelloBotella\":2,\"minRutinario\":1}";

    @MockitoBean
    private ClasificacionService service;

    private void simular() {
        when(service.matriz()).thenReturn(new MatrizResponse(null, 0, 0, true, List.of()));
        when(service.lista(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(service.etiquetas(any())).thenReturn(List.of());
        when(service.proveedoresEnRiesgo()).thenReturn(List.of());
        when(service.umbrales()).thenReturn(new UmbralesResponse(new BigDecimal("80.00"), new BigDecimal("50.00"),
                new BigDecimal("0.50"), new BigDecimal("1.00"), 2, 3, 2, 1, "nota"));
    }

    @Test
    void lasLecturasLasVenLosRolesDeCompras() throws Exception {
        simular();
        for (String rol : VEN) {
            for (String ruta : List.of("/matriz", "/productos", "/etiquetas?productoIds=1,2", "/umbrales",
                    "/proveedores-riesgo")) {
                mvc.perform(get(BASE + ruta).header(HttpHeaders.AUTHORIZATION, bearer(rol)))
                        .andExpect(status().isOk());
            }
        }
    }

    @Test
    void sinKraljicVerNoSeLeeNada() throws Exception {
        for (String rol : List.of("SOLICITANTE", "CAJERO", "ALMACENISTA")) {
            for (String ruta : List.of("/matriz", "/productos", "/productos/5", "/etiquetas?productoIds=1", "/umbrales",
                    "/proveedores-riesgo")) {
                mvc.perform(get(BASE + ruta).header(HttpHeaders.AUTHORIZATION, bearer(rol)))
                        .andExpect(status().isForbidden());
            }
        }
        mvc.perform(get(BASE + "/matriz").header(HttpHeaders.AUTHORIZATION, bearerProveedor(40L)))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/matriz")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void sinKraljicGestionarNoSeRecalculaCorrigeNiCambianLosUmbrales() throws Exception {
        for (String rol : List.of("COMPRADOR", "APROBADOR", "AUDITOR", "SOLICITANTE")) {
            String token = bearer(rol);
            mvc.perform(post(BASE + "/recalcular").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isForbidden());
            mvc.perform(put(BASE + "/productos/5/correccion").header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(MediaType.APPLICATION_JSON).content(CORRECCION)).andExpect(status().isForbidden());
            mvc.perform(delete(BASE + "/productos/5/correccion").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isForbidden());
            mvc.perform(put(BASE + "/umbrales").header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(MediaType.APPLICATION_JSON).content(UMBRALES)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    void elDuenoElAdministradorYElJefeDeComprasGestionan() throws Exception {
        when(service.recalcular(any())).thenReturn(new RecalculoResponse(0, Map.of(), 0, 0, 1L));
        for (String rol : List.of("ADMIN_SISTEMA", "ADMINISTRADOR", "ADMIN_COMPRAS")) {
            String token = bearer(rol);
            mvc.perform(post(BASE + "/recalcular").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isOk());
            mvc.perform(put(BASE + "/productos/5/correccion").header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(MediaType.APPLICATION_JSON).content(CORRECCION)).andExpect(status().isOk());
            mvc.perform(delete(BASE + "/productos/5/correccion").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isOk());
            mvc.perform(put(BASE + "/umbrales").header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(MediaType.APPLICATION_JSON).content(UMBRALES)).andExpect(status().isOk());
        }
        // quien recalcula queda como el usuario de la sesión (el token de prueba es del usuario 1)
        verify(service, org.mockito.Mockito.times(3)).recalcular(eq(1L));
        verify(service, org.mockito.Mockito.times(3)).corregir(eq(5L), eq(Cuadrante.ESTRATEGICO), any());
    }

    @Test
    void laJustificacionCortaElCuadranteInventadoYLosParametrosMalosSeRechazan() throws Exception {
        String token = bearer("ADMIN_COMPRAS");
        mvc.perform(put(BASE + "/productos/5/correccion").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"cuadrante\":\"ESTRATEGICO\",\"justificacion\":\"corta\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/productos/5/correccion").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"cuadrante\":\"INVENTADO\",\"justificacion\":\"Una justificacion larga\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/productos/5/correccion").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"justificacion\":\"Una justificacion larga\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/umbrales").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"impacto\":80}")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/productos?size=101").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/productos?cuadrante=OTRO").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/productos/0").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void pasaLosFiltrosYLaPaginaALaLista() throws Exception {
        simular();
        mvc.perform(get(BASE + "/productos?cuadrante=ESTRATEGICO&abc=A&xyz=Z&fuenteUnica=true&q=tubo&page=2&size=50")
                .header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR"))).andExpect(status().isOk());
        verify(service).lista(eq(new ClasificacionService.Filtro(Cuadrante.ESTRATEGICO, "A", "Z", true, "tubo")),
                org.mockito.ArgumentMatchers.argThat((Pageable p) -> p.getPageNumber() == 2 && p.getPageSize() == 50));
    }

    @Test
    void unProductoQueNoEsDeLaEmpresaEsNoEncontrado() throws Exception {
        when(service.detalle(77L)).thenThrow(new NoEncontradoException("Producto", 77L));

        mvc.perform(get(BASE + "/productos/77").header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR")))
                .andExpect(status().isNotFound());
    }

    @Test
    void conElModuloDeComprasApagadoTodoEsProhibido() throws Exception {
        doThrow(new AccesoDenegadoException("MODULO_NO_CONTRATADO", "El módulo no está contratado"))
                .when(accesoEmpresaService).exigirModulo(anyLong(), eq(Modulos.COMPRAS));

        mvc.perform(get(BASE + "/matriz").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("MODULO_NO_CONTRATADO"));
        mvc.perform(post(BASE + "/recalcular").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("MODULO_NO_CONTRATADO"));
        verifyNoInteractions(service);
    }
}
