package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.GrupoPlataformaService;
import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests.SedeNueva;
import com.proyecto.supply_core.plataforma.dto.EmpresaCrearRequest;
import com.proyecto.supply_core.plataforma.dto.EmpresaDetalleResponse;
import com.proyecto.supply_core.plataforma.dto.EmpresaPlataformaResponse;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;

/** "Agregar sede" (spec 060, spec 065): sin administrador, vinculada a los dueños del grupo, todo validado antes de crear. */
class SedeClientePlataformaServiceTest {

    private final EmpresaPlataformaService empresaService = mock(EmpresaPlataformaService.class);
    private final GrupoPlataformaService grupoService = mock(GrupoPlataformaService.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final GrupoEmpresaRepository grupos = mock(GrupoEmpresaRepository.class);
    private final UsuarioGrupoRepository duenos = mock(UsuarioGrupoRepository.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final SedeClientePlataformaService service = new SedeClientePlataformaService(empresaService, grupoService,
            empresas, grupos, duenos, auditoria);

    private Empresa origen;

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(PlataformaActual.ATRIBUTO, new PlataformaAutenticada(3L, "dueno@x.com", "Dueño"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        origen = new Empresa();
        origen.setId(8L);
        origen.setNombreComercial("Ferretería XYZ");
        origen.setNit("900456789-1");
        origen.setTelefonoAdmin("3109998877");
        when(empresas.findById(8L)).thenReturn(java.util.Optional.of(origen));
        when(empresaService.crearSede(any(), any())).thenReturn(detalle(20L));
        when(empresaService.obtener(20L)).thenReturn(detalle(20L));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static EmpresaDetalleResponse detalle(Long id) {
        return new EmpresaDetalleResponse(new EmpresaPlataformaResponse(id, "Ferretería XYZ S.A.S.", "900456789-1",
                "BASICO", "Básico", EstadoSuscripcion.PRUEBA, null, null, "Ferretería XYZ Norte", "info@xyz.co",
                "3001234567", null, null, "Calle 1", null, null, null, null, null), List.of());
    }

    private static SedeNueva sede() {
        return new SedeNueva("Ferretería XYZ S.A.S.", "Ferretería XYZ Norte", "900456789-1", null, "Calle 1 # 2-3", null,
                null, "BASICO", null, null, null, null);
    }

    private GrupoEmpresa grupo(boolean activo) {
        GrupoEmpresa g = new GrupoEmpresa();
        g.setId(3L);
        g.setNombre("Grupo XYZ");
        g.setActivo(activo);
        return g;
    }

    private UsuarioGrupo dueno(Long id, String correo, boolean activo) {
        UsuarioGrupo u = new UsuarioGrupo();
        u.setId(id);
        u.setGrupoId(3L);
        u.setCorreo(correo);
        u.setActivo(activo);
        return u;
    }

    private void conGrupo(boolean activo, UsuarioGrupo... lista) {
        origen.setGrupoId(3L);
        when(grupos.findById(3L)).thenReturn(java.util.Optional.of(grupo(activo)));
        when(duenos.findByGrupoIdOrderByIdAsc(3L)).thenReturn(List.of(lista));
    }

    private void sinCrearNada() {
        verify(empresaService, never()).crearSede(any(), any());
        verifyNoInteractions(grupoService);
    }

    @Test
    void sinGrupoDa409SinDuenoYNoCreaNada() {
        var e = assertThrows(NegocioException.class, () -> service.agregar(8L, sede()));

        assertEquals("SIN_DUENO", e.getCodigo());
        assertEquals("Primero agrega el dueño en Grupos", e.getMessage());
        sinCrearNada();
    }

    @Test
    void conGrupoSinDuenosActivosDa409SinDuenoYNoCreaNada() {
        conGrupo(true, dueno(11L, "uno@xyz.co", false));

        assertEquals("SIN_DUENO", assertThrows(NegocioException.class, () -> service.agregar(8L, sede())).getCodigo());
        sinCrearNada();
    }

    @Test
    void conGrupoInactivoDa409YNoCreaNada() {
        conGrupo(false, dueno(11L, "uno@xyz.co", true));

        assertEquals("GRUPO_INACTIVO", assertThrows(NegocioException.class, () -> service.agregar(8L, sede())).getCodigo());
        sinCrearNada();
    }

    @Test
    void laEmpresaDeOrigenInexistenteDa404() {
        assertThrows(NoEncontradoException.class, () -> service.agregar(99L, sede()));
        sinCrearNada();
    }

    @Test
    void creaLaSedeSinAdministradorConElNitCompartidoYLaVinculaATodosLosDuenosActivos() {
        conGrupo(true, dueno(11L, "uno@xyz.co", true), dueno(12L, "dos@xyz.co", true), dueno(13L, "off@xyz.co", false));

        var r = service.agregar(8L, sede());

        ArgumentCaptor<EmpresaCrearRequest> alta = ArgumentCaptor.forClass(EmpresaCrearRequest.class);
        ArgumentCaptor<EmpresaPlataformaService.NitCompartido> nit = ArgumentCaptor.forClass(
                EmpresaPlataformaService.NitCompartido.class);
        verify(empresaService).crearSede(alta.capture(), nit.capture());
        assertEquals(3L, nit.getValue().grupoId());
        assertEquals(8L, nit.getValue().origenId());
        assertNull(alta.getValue().adminNombre());
        assertNull(alta.getValue().adminCorreo());
        assertNull(alta.getValue().adminPassword());
        assertEquals("3109998877", alta.getValue().adminTelefono()); // el de la empresa de origen
        InOrder orden = inOrder(empresaService, grupoService);
        orden.verify(empresaService).crearSede(any(), any());
        orden.verify(grupoService).asignarEmpresa(20L, 3L);
        verify(grupoService, never()).crearDueno(anyLong(), anyString(), anyString(), anyString());
        assertEquals(20L, r.sede().empresa().id());
        assertEquals(3L, r.grupoId());
        assertEquals(List.of("uno@xyz.co", "dos@xyz.co"), r.duenosVinculados());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_SEDE_AGREGAR), eq(20L), eq(true),
                org.mockito.ArgumentMatchers.argThat(d -> d.contains("duenos=[uno@xyz.co, dos@xyz.co]")));
    }

    @Test
    void siFallaVincularLaSedeQuedaCreadaYSeAuditaElPasoQueFalto() {
        conGrupo(true, dueno(11L, "uno@xyz.co", true));
        doThrow(new IllegalStateException("falla")).when(grupoService).asignarEmpresa(20L, 3L);

        assertThrows(IllegalStateException.class, () -> service.agregar(8L, sede()));

        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_SEDE_AGREGAR), eq(20L), eq(false),
                org.mockito.ArgumentMatchers.argThat(d -> d.contains("reparar en Grupos")));
        verify(auditoria, never()).registrar(anyLong(), eq(AccionPlataforma.EMPRESA_SEDE_AGREGAR), anyLong(), eq(true),
                anyString());
    }

    @Test
    void siElAltaDeLaSedeFallaNoSeTocaElGrupo() {
        conGrupo(true, dueno(11L, "uno@xyz.co", true));
        when(empresaService.crearSede(any(), any())).thenThrow(new NegocioException("NIT_DUPLICADO", "ya existe"));

        assertEquals("NIT_DUPLICADO", assertThrows(NegocioException.class, () -> service.agregar(8L, sede())).getCodigo());

        verify(grupoService, never()).asignarEmpresa(anyLong(), anyLong());
        assertTrue(true);
    }
}
