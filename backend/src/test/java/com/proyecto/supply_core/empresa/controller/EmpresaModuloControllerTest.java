package com.proyecto.supply_core.empresa.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.proyecto.supply_core.common.web.WebTestBase;
import com.proyecto.supply_core.empresa.dto.CentroCostoResponse;
import com.proyecto.supply_core.empresa.dto.EmpresaResponse;
import com.proyecto.supply_core.empresa.dto.PoliticaAplicableResponse;
import com.proyecto.supply_core.empresa.dto.SedeResponse;
import com.proyecto.supply_core.empresa.enums.TipoPolitica;
import com.proyecto.supply_core.empresa.service.CentroCostoService;
import com.proyecto.supply_core.empresa.service.EmpresaService;
import com.proyecto.supply_core.empresa.service.LogoEmpresaService;
import com.proyecto.supply_core.empresa.service.PoliticaAprobacionService;
import com.proyecto.supply_core.empresa.service.SedeService;
import com.proyecto.supply_core.usuario.entity.Rol;

@WebMvcTest({ EmpresaController.class, SedeController.class, CentroCostoController.class,
        PoliticaAprobacionController.class })
class EmpresaModuloControllerTest extends WebTestBase {

    @MockitoBean
    private com.proyecto.supply_core.grupo.service.DuenoVinculos duenoVinculos;
    @MockitoBean
    private EmpresaService empresaService;
    @MockitoBean
    private LogoEmpresaService logoService;
    @MockitoBean
    private SedeService sedeService;
    @MockitoBean
    private CentroCostoService centroCostoService;
    @MockitoBean
    private PoliticaAprobacionService politicaService;

    @BeforeEach
    void rolesExistentes() {
        for (String codigo : List.of("APROBADOR", "ADMIN_COMPRAS", "PROVEEDOR")) {
            Rol r = new Rol();
            r.setCodigo(codigo);
            when(rolRepository.findByCodigo(codigo)).thenReturn(Optional.of(r));
        }
    }

    // ------------------------------------------------------------- permisos

    @Test
    void cualquierInternoConsultaPeroElProveedorNo() throws Exception {
        when(empresaService.obtener()).thenReturn(new EmpresaResponse(1L, "Demo", "900000000-1", null, "COP", null, null, null, 24, null, "demo", 5, 2, 30, false, null, "Demo", null, null, null, null, false));
        when(sedeService.listar(any())).thenReturn(List.of(new SedeResponse(1L, "Principal", null, null, true)));

        mvc.perform(get("/api/empresa").header(HttpHeaders.AUTHORIZATION, bearer("SOLICITANTE")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.monedaBase").value("COP"));
        mvc.perform(get("/api/sedes?activo=true").header(HttpHeaders.AUTHORIZATION, bearer("ALMACENISTA")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].nombre").value("Principal"));
        mvc.perform(get("/api/centros-costo").header(HttpHeaders.AUTHORIZATION, bearerProveedor(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Esta información es solo para usuarios internos"));
        mvc.perform(get("/api/politicas-aprobacion").header(HttpHeaders.AUTHORIZATION, bearerProveedor(4L)))
                .andExpect(status().isForbidden());
    }

    @Test
    void soloAdminSistemaEditaEmpresaSedesYCentros() throws Exception {
        mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_COMPRAS"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombreComercial":"X","monedaBase":"COP"}"""))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/sedes/1").header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombre":"Norte"}"""))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/centros-costo").header(HttpHeaders.AUTHORIZATION, bearer("AUDITOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"ADM","nombre":"Adm"}"""))
                .andExpect(status().isForbidden());
        verifyNoInteractions(empresaService, sedeService, centroCostoService);
    }

    @Test
    // D25: el Dueño ya tiene todos los permisos; quien no es de administración de compras (COMPRADOR) sigue sin poder
    void soloAdminComprasDefinePoliticas() throws Exception {
        mvc.perform(post("/api/politicas-aprobacion").header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"tipo":"SOLICITUD","rolAprobador":"APROBADOR","montoDesde":0}"""))
                .andExpect(status().isForbidden());
        verifyNoInteractions(politicaService);
    }

    /** Spec 060 (D54 = c): el administrador ya no crea, activa ni desactiva sedes; sí edita la suya. */
    @Test
    void laEmpresaYaNoCreaNiCambiaDeEstadoSusSedes() throws Exception {
        when(sedeService.actualizar(eq(1L), any())).thenReturn(new SedeResponse(1L, "Norte", null, null, true));

        mvc.perform(post("/api/sedes").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombre":"Norte"}"""))
                .andExpect(status().isMethodNotAllowed());
        // sin ruta: Spring responde 404 o 405 según la variante, nunca un 2xx
        for (String accion : new String[] { "activar", "desactivar" }) {
            int estado = mvc.perform(patch("/api/sedes/1/" + accion).header(HttpHeaders.AUTHORIZATION,
                    bearer("ADMIN_SISTEMA"))).andReturn().getResponse().getStatus();
            org.junit.jupiter.api.Assertions.assertTrue(estado == 404 || estado == 405, "estado " + estado);
        }
        mvc.perform(put("/api/sedes/1").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombre":"Norte","direccion":"Calle 1"}"""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Norte"));
    }

    // ------------------------------------------------------------- validaciones

    @Test
    void elLogoSoloLoGestionaQuienTieneEmpresaGestionarYSeSirveComoImagen() throws Exception {
        org.springframework.mock.web.MockMultipartFile archivo = new org.springframework.mock.web.MockMultipartFile(
                "archivo", "logo.png", "image/png", new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0 });
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/empresa/logo")
                        .file(archivo).header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR")))
                .andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/empresa/logo")
                        .header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR")))
                .andExpect(status().isForbidden());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/empresa/logo")
                        .file(archivo).header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isNoContent());
        when(logoService.logo()).thenReturn(Optional.of(new LogoEmpresaService.Logo(new byte[] { 1, 2 }, "image/png")));
        mvc.perform(get("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Type", "image/png"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        when(logoService.logo()).thenReturn(Optional.empty());
        mvc.perform(get("/api/empresa/logo").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isNotFound());
    }

    @Test
    void empresaValidaNombreYMoneda() throws Exception {
        mvc.perform(put("/api/empresa").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombreComercial":"","telefonoPrincipal":"abc","monedaBase":"PESOS"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles", hasItems("nombreComercial: es obligatorio",
                        "monedaBase: debe ser un código de 3 letras (ej. COP)")));
    }

    @Test
    void sedeSoloAceptaUnEnlaceDeGoogleMaps() throws Exception {
        // Spec 020: la ubicación es el enlace de Google Maps (ya no latitud y longitud)
        mvc.perform(put("/api/sedes/1").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombre":"Norte","enlaceMapa":"https://evil.com/maps"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles", hasItems("enlaceMapa: debe ser un enlace de Google Maps (https)")));
    }

    @Test
    void centroCostoConCodigoRepetidoOFormatoMalo() throws Exception {
        when(centroCostoRepository.existsByCodigoIgnoreCase("ADM-01")).thenReturn(true);

        mvc.perform(post("/api/centros-costo").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"adm-01","nombre":"Administración"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles", hasItem("codigo: ya está registrado por otro centro de costo")));
        mvc.perform(post("/api/centros-costo").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"con espacios","nombre":"X"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles", hasItem("codigo: de 2 a 30 caracteres: letras, números, '-' o '_'")));
    }

    @Test
    void centroCostoValidoDevuelve201() throws Exception {
        when(centroCostoService.crear(any())).thenReturn(new CentroCostoResponse(1L, "ADM-01", "Administración", true, false));

        mvc.perform(post("/api/centros-costo").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"adm-01","nombre":"Administración"}"""))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.codigo").value("ADM-01"));
    }

    @Test
    void politicaValidaRangoYRolInterno() throws Exception {
        mvc.perform(post("/api/politicas-aprobacion").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_COMPRAS"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"tipo":"SOLICITUD","rolAprobador":"PROVEEDOR","montoDesde":500,"montoHasta":100}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles", hasItems(
                        "rolAprobador: debe ser un rol interno existente (no PROVEEDOR)",
                        "rangoValido: montoHasta debe ser mayor que montoDesde")));
        mvc.perform(post("/api/politicas-aprobacion").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_COMPRAS"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"tipo":"INVENTADO","rolAprobador":"APROBADOR","montoDesde":0}"""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(politicaService);
    }

    @Test
    void consultarPoliticaAplicable() throws Exception {
        when(politicaService.consultarAplicable(eq(TipoPolitica.SOLICITUD), any()))
                .thenReturn(new PoliticaAplicableResponse(false, null));

        mvc.perform(get("/api/politicas-aprobacion/aplicable?tipo=SOLICITUD&monto=250000.50")
                        .header(HttpHeaders.AUTHORIZATION, bearer("SOLICITANTE")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.requiereAprobacion").value(false));
        mvc.perform(get("/api/politicas-aprobacion/aplicable?tipo=SOLICITUD&monto=-5")
                        .header(HttpHeaders.AUTHORIZATION, bearer("SOLICITANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles", hasItem("monto: no puede ser negativo")));
        mvc.perform(get("/api/politicas-aprobacion/aplicable?tipo=SOLICITUD")
                        .header(HttpHeaders.AUTHORIZATION, bearer("SOLICITANTE")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void montosSeRecibenComoDecimalesExactos() throws Exception {
        when(politicaService.consultarAplicable(eq(TipoPolitica.ADJUDICACION), eq(new BigDecimal("1000000.10"))))
                .thenReturn(new PoliticaAplicableResponse(false, null));

        mvc.perform(get("/api/politicas-aprobacion/aplicable?tipo=ADJUDICACION&monto=1000000.10")
                        .header(HttpHeaders.AUTHORIZATION, bearer("COMPRADOR")))
                .andExpect(status().isOk());
    }
}
