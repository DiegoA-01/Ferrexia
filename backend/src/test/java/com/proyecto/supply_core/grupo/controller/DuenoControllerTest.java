package com.proyecto.supply_core.grupo.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.web.WebTestBase;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.AsignacionGrupoResponse;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.GrupoResponse;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.SuperAdminResponse;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.TableroEmpresaResponse;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.TableroGrupoResponse;
import com.proyecto.supply_core.grupo.service.GrupoPlataformaService;
import com.proyecto.supply_core.grupo.service.GrupoTableroService;

/** Tablero del dueño y rutas de los grupos de la consola: quién entra a cada una y cómo se validan los datos (specs 035 y 065). */
@WebMvcTest({ DuenoController.class, PlataformaGrupoController.class })
class DuenoControllerTest extends WebTestBase {

    @MockitoBean
    private GrupoTableroService tableroService;

    @MockitoBean
    private GrupoPlataformaService plataformaService;

    private static final String SUPER_ADMIN = """
            {"nombre":"Ana Pérez","correo":"ana@grupo.com","password":"ClaveSegura1234",
            "confirmarCorreo":"ana@grupo.com","confirmarPassword":"ClaveSegura1234"}""";

    @Test
    void laZonaDelGrupoYaNoExisteSinTokenDa401() throws Exception {
        mvc.perform(get("/api/grupo/empresas")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/grupo/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana@grupo.com\",\"password\":\"x\"}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/grupo/tablero").header(HttpHeaders.AUTHORIZATION, bearerComprobante()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(tableroService);
    }

    @Test
    void elTableroSoloAceptaUnaSesionDeEmpresaConTableroVer() throws Exception {
        mvc.perform(get("/api/dueno/tablero")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dueno/tablero").header(HttpHeaders.AUTHORIZATION, bearerPlataforma()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dueno/tablero").header(HttpHeaders.AUTHORIZATION, bearerComprobante()))
                .andExpect(status().isUnauthorized());
        // un proveedor no tiene TABLERO_VER
        mvc.perform(get("/api/dueno/tablero").header(HttpHeaders.AUTHORIZATION, bearerProveedor(4L)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PERMISO_REQUERIDO"));
        verifyNoInteractions(tableroService);
    }

    @Test
    void conTableroVerElServicioDecideSiEsDuenoYDevuelveLasCifras() throws Exception {
        TableroEmpresaResponse total = new TableroEmpresaResponse(null, null, new BigDecimal("10.00"),
                new BigDecimal("5.00"), new BigDecimal("1.00"));
        when(tableroService.tablero(any(), any())).thenReturn(
                new TableroGrupoResponse(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 27), List.of(), total));

        mvc.perform(get("/api/dueno/tablero?desde=2026-11-01&hasta=2026-11-27")
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total.ventasNetas").value(10.00));
        verify(tableroService).tablero(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 27));

        // un administrador sin vínculo con una cuenta de dueño: el servicio responde 404
        when(tableroService.tablero(any(), any())).thenThrow(new NoEncontradoException("La empresa indicada no existe"));
        mvc.perform(get("/api/dueno/tablero").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isNotFound());
    }

    @Test
    void elComprobanteNoAbreLaConsolaDeLaPlataformaNiLaApiDeUnaEmpresa() throws Exception {
        mvc.perform(get("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, bearerComprobante()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, bearerComprobante())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"X\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/productos").header(HttpHeaders.AUTHORIZATION, bearerComprobante()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(plataformaService);
    }

    @Test
    void laConsolaDeGruposSoloAceptaElTokenDeLaPlataforma() throws Exception {
        mvc.perform(get("/api/plataforma/grupos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/plataforma/empresas/10/grupo").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grupoId\":2}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(plataformaService);
    }

    @Test
    void laPlataformaCreaGruposAsignaEmpresasYCreaAlSuperAdministrador() throws Exception {
        when(plataformaService.listar()).thenReturn(List.of());
        when(plataformaService.crear("Ferrecentro")).thenReturn(new GrupoResponse(2L, "Ferrecentro", true, List.of(), List.of(), false));
        when(plataformaService.asignarEmpresa(10L, 2L)).thenReturn(new AsignacionGrupoResponse(10L, 2L));
        when(plataformaService.asignarEmpresa(10L, null)).thenReturn(new AsignacionGrupoResponse(10L, null));
        when(plataformaService.crearSuperAdmin(eq(2L), any()))
                .thenReturn(new SuperAdminResponse(70L, "Ana Pérez", "ana@grupo.com", true, false));
        when(plataformaService.cambiarEstado(2L, 70L, false))
                .thenReturn(new SuperAdminResponse(70L, "Ana Pérez", "ana@grupo.com", false, false));

        mvc.perform(get("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, bearerPlataforma()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Ferrecentro\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(2));
        mvc.perform(put("/api/plataforma/empresas/10/grupo").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grupoId\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.grupoId").value(2));
        mvc.perform(put("/api/plataforma/empresas/10/grupo").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grupoId\":null}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/plataforma/grupos/2/super-admin").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content(SUPER_ADMIN))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.correo").value("ana@grupo.com"))
                .andExpect(jsonPath("$.hashPassword").doesNotExist());
        mvc.perform(patch("/api/plataforma/grupos/2/super-admin/70").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        verify(plataformaService).asignarEmpresa(eq(10L), isNull());
    }

    @Test
    void laClaveDelSuperAdministradorDebeSerFuerteYLosDatosValidos() throws Exception {
        String corta = "{\"nombre\":\"Ana\",\"correo\":\"ana@grupo.com\",\"password\":\"Corta123\"}";
        String sinNumero = "{\"nombre\":\"Ana\",\"correo\":\"ana@grupo.com\",\"password\":\"SoloLetrasLargas\"}";
        String correoMalo = "{\"nombre\":\"Ana\",\"correo\":\"no-es-correo\",\"password\":\"ClaveSegura1234\"}";

        for (String cuerpo : List.of(corta, sinNumero, correoMalo, "{}")) {
            mvc.perform(post("/api/plataforma/grupos/2/super-admin").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/plataforma/grupos").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/plataforma/grupos/0/super-admin").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content(SUPER_ADMIN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(plataformaService);
    }

    @Test
    void laPlataformaReiniciaElMfaDeUnSuperAdministradorYSoloConSuToken() throws Exception {
        when(plataformaService.reiniciarMfa(2L, 70L))
                .thenReturn(new SuperAdminResponse(70L, "Ana Pérez", "ana@grupo.com", true, false));

        mvc.perform(post("/api/plataforma/grupos/2/super-admin/70/reiniciar-mfa")
                        .header(HttpHeaders.AUTHORIZATION, bearerPlataforma()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaActivo").value(false));
        mvc.perform(post("/api/plataforma/grupos/2/super-admin/70/reiniciar-mfa")
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/plataforma/grupos/2/super-admin/70/reiniciar-mfa")
                        .header(HttpHeaders.AUTHORIZATION, bearerComprobante()))
                .andExpect(status().isUnauthorized());
        verify(plataformaService).reiniciarMfa(2L, 70L);
    }

    @Test
    void laPlataformaRestableceLaClaveDeUnDuenoYSoloConSuToken() throws Exception {
        String cuerpo = "{\"passwordNueva\":\"Nueva1234\",\"passwordConfirmacion\":\"Nueva1234\",\"reiniciarMfa\":true}";

        mvc.perform(post("/api/plataforma/grupos/2/super-admin/70/clave").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isNoContent());
        verify(plataformaService).restablecerClave(eq(2L), eq(70L),
                eq(new com.proyecto.supply_core.grupo.dto.GrupoDtos.RestablecerDueno("Nueva1234", "Nueva1234", true)));
        mvc.perform(post("/api/plataforma/grupos/2/super-admin/70/clave").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordNueva\":\"corta\",\"passwordConfirmacion\":\"corta\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/plataforma/grupos/2/super-admin/70/clave").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA"))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/plataforma/grupos/2/super-admin/70/clave")
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void laPlataformaRenombraYEliminaGruposYSoloConSuToken() throws Exception {
        when(plataformaService.renombrar(2L, "Nuevo")).thenReturn(new GrupoResponse(2L, "Nuevo", true, List.of(), List.of(), false));
        when(plataformaService.renombrar(2L, "Repetido")).thenThrow(new NegocioException("GRUPO_DUPLICADO", "ya existe"));
        doThrow(new NegocioException("GRUPO_CON_DATOS", "tiene empresas")).when(plataformaService).eliminar(3L);

        mvc.perform(patch("/api/plataforma/grupos/2").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Nuevo\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Nuevo"));
        mvc.perform(patch("/api/plataforma/grupos/2").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Repetido\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("GRUPO_DUPLICADO"));
        mvc.perform(patch("/api/plataforma/grupos/2").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/plataforma/grupos/0").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"X\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/plataforma/grupos/2").header(HttpHeaders.AUTHORIZATION, bearerPlataforma()))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/plataforma/grupos/3").header(HttpHeaders.AUTHORIZATION, bearerPlataforma()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("GRUPO_CON_DATOS"));
        mvc.perform(delete("/api/plataforma/grupos/2").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN_SISTEMA")))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/plataforma/grupos/2").header(HttpHeaders.AUTHORIZATION, bearerComprobante())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"X\"}"))
                .andExpect(status().isUnauthorized());
        verify(plataformaService).eliminar(2L);
    }

    @Test
    void agregarUnDuenoExigeLasConfirmaciones() throws Exception {
        String sinConfirmar = "{\"nombre\":\"Ana\",\"correo\":\"ana@grupo.com\",\"password\":\"ClaveSegura1234\"}";

        mvc.perform(post("/api/plataforma/grupos/2/super-admin").header(HttpHeaders.AUTHORIZATION, bearerPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content(sinConfirmar))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(plataformaService);
    }
}
