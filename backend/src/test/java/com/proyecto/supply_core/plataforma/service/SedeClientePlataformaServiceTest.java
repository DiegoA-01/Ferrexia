package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.dto.GrupoDtos;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.GrupoPlataformaService;
import com.proyecto.supply_core.grupo.service.GrupoVinculoService;
import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests.AgregarSede;
import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests.SuperAdminNuevo;
import com.proyecto.supply_core.plataforma.dto.EmpresaCrearRequest;
import com.proyecto.supply_core.plataforma.dto.EmpresaDetalleResponse;
import com.proyecto.supply_core.plataforma.dto.EmpresaPlataformaResponse;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;

/** "Agregar sede" (spec 060): todo se valida antes de crear, y el orden de los pasos es el del plan. */
class SedeClientePlataformaServiceTest {

    private final EmpresaPlataformaService empresaService = mock(EmpresaPlataformaService.class);
    private final GrupoPlataformaService grupoService = mock(GrupoPlataformaService.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final GrupoEmpresaRepository grupos = mock(GrupoEmpresaRepository.class);
    private final UsuarioGrupoRepository superAdmins = mock(UsuarioGrupoRepository.class);
    private final GrupoVinculoService vinculos = mock(GrupoVinculoService.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final SedeClientePlataformaService service = new SedeClientePlataformaService(empresaService, grupoService,
            empresas, grupos, superAdmins, vinculos, auditoria);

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
        when(empresas.findById(8L)).thenReturn(java.util.Optional.of(origen));
        when(empresaService.crear(any(), any())).thenReturn(detalle(20L));
        when(empresaService.obtener(20L)).thenReturn(detalle(20L));
        when(grupoService.crear(anyString())).thenReturn(new GrupoDtos.GrupoResponse(3L, "Ferretería XYZ", true,
                List.of(), List.of(), false));
        when(grupoService.crearSuperAdmin(anyLong(), any())).thenReturn(new GrupoDtos.SuperAdminResponse(11L, "Dueño",
                "dueno@xyz.co", true, false));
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

    private static EmpresaCrearRequest sede(String adminCorreo) {
        return new EmpresaCrearRequest("Ferretería XYZ S.A.S.", "Ferretería XYZ Norte", "900456789-1", "info@xyz.co",
                "Calle 1 # 2-3", null, null, null, "BASICO", null, "Pedro Ruiz", "3001234567", adminCorreo, adminCorreo,
                "Clave12345", "Clave12345", null, null, null);
    }

    private static SuperAdminNuevo superNuevo(String correo, String confirmacion, String claveConfirmacion) {
        return new SuperAdminNuevo("Dueño XYZ", correo, confirmacion, "Clave#Super1234", claveConfirmacion);
    }

    private GrupoEmpresa grupo(boolean activo) {
        GrupoEmpresa g = new GrupoEmpresa();
        g.setId(3L);
        g.setNombre("Grupo XYZ");
        g.setActivo(activo);
        return g;
    }

    private UsuarioGrupo superActivo(String correo) {
        UsuarioGrupo u = new UsuarioGrupo();
        u.setId(11L);
        u.setGrupoId(3L);
        u.setCorreo(correo);
        u.setActivo(true);
        return u;
    }

    private void conGrupo(boolean activo, UsuarioGrupo... supers) {
        origen.setGrupoId(3L);
        when(grupos.findById(3L)).thenReturn(java.util.Optional.of(grupo(activo)));
        when(superAdmins.findByGrupoIdOrderByIdAsc(3L)).thenReturn(List.of(supers));
        when(empresas.findByGrupoIdOrderByIdAsc(3L)).thenReturn(List.of(origen));
    }

    private void sinCrearNada() {
        verify(empresaService, never()).crear(any(), any());
        verifyNoInteractions(grupoService);
    }

    /** Sin grupo y sin super administrador: 400 y no se crea la empresa. */
    @Test
    void sinGrupoYSinSuperAdminSeRechaza() {
        var e = assertThrows(ParametroInvalidoException.class,
                () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null, null)));
        assertEquals("FALTA_SUPER_ADMIN", e.getCodigo());
        sinCrearNada();
    }

    /** Sin grupo: alta, crear grupo, asignar origen, asignar sede, crear super administrador; auditoría con grupoCreado. */
    @Test
    void sinGrupoCreaElGrupoYElSuperAdministradorEnOrden() {
        var r = service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null,
                superNuevo("Dueno@xyz.co", "dueno@xyz.co", "Clave#Super1234")));

        InOrder orden = inOrder(empresaService, grupoService);
        orden.verify(empresaService).crear(any(), eq(new EmpresaPlataformaService.NitCompartido(null, 8L)));
        orden.verify(grupoService).crear("Ferretería XYZ");
        orden.verify(grupoService).asignarEmpresa(8L, 3L);
        orden.verify(grupoService).asignarEmpresa(20L, 3L);
        orden.verify(grupoService).crearSuperAdmin(eq(3L), any());
        assertTrue(r.grupoCreado());
        assertEquals(3L, r.grupoId());
        assertEquals(11L, r.superAdminId());
        var detalle = ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_SEDE_AGREGAR), eq(20L), eq(true),
                detalle.capture());
        assertEquals("origen=8; sede=20; grupo=3; grupoCreado=true; superAdmin=dueno@xyz.co", detalle.getValue());
    }

    /** Un nombre de grupo escrito se respeta; repetido da 409 sin alta. */
    @Test
    void elNombreDelGrupoRepetidoSeRechazaSinAlta() {
        when(grupos.existsByNombreIgnoreCase("Mi Grupo")).thenReturn(true);
        var e = assertThrows(NegocioException.class, () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"),
                "  Mi   Grupo ", superNuevo("dueno@xyz.co", "dueno@xyz.co", "Clave#Super1234"))));
        assertEquals("GRUPO_DUPLICADO", e.getCodigo());
        sinCrearNada();
    }

    /** Con grupo y super administrador activo: no crea grupo ni super; si llega superAdmin da 409. */
    @Test
    void conGrupoYSuperActivoSoloAsignaLaSede() {
        conGrupo(true, superActivo("dueno@xyz.co"));

        var r = service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null, null));

        verify(grupoService, never()).crear(anyString());
        verify(grupoService, never()).crearSuperAdmin(anyLong(), any());
        verify(grupoService).asignarEmpresa(20L, 3L);
        verify(empresaService).crear(any(), eq(new EmpresaPlataformaService.NitCompartido(3L, 8L)));
        assertEquals(false, r.grupoCreado());
        assertEquals(null, r.superAdminId());

        var e = assertThrows(NegocioException.class, () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"),
                null, superNuevo("otro@xyz.co", "otro@xyz.co", "Clave#Super1234"))));
        assertEquals("GRUPO_CON_SUPER_ADMIN", e.getCodigo());
        verify(empresaService, org.mockito.Mockito.times(1)).crear(any(), any());
    }

    /** Con grupo sin super administrador activo y sin superAdmin: 400. Con superAdmin, lo crea y no crea grupo. */
    @Test
    void conGrupoSinSuperActivoLoPide() {
        conGrupo(true);
        assertEquals("FALTA_SUPER_ADMIN", assertThrows(ParametroInvalidoException.class,
                () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null, null))).getCodigo());
        sinCrearNada();

        service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null,
                superNuevo("dueno@xyz.co", "dueno@xyz.co", "Clave#Super1234")));
        verify(grupoService, never()).crear(anyString());
        verify(grupoService).crearSuperAdmin(eq(3L), any());
    }

    /** El correo del administrador de la sede no puede ser el de un super administrador (activo o nuevo). */
    @Test
    void elAdminDeLaSedeNoPuedeUsarElCorreoDelSuperAdmin() {
        conGrupo(true, superActivo("Dueno@xyz.co"));
        assertEquals("CORREO_EN_USO_EMPRESA", assertThrows(NegocioException.class,
                () -> service.agregar(8L, new AgregarSede(sede("dueno@XYZ.co"), null, null))).getCodigo());
        sinCrearNada();

        origen.setGrupoId(null);
        assertEquals("CORREO_EN_USO_EMPRESA", assertThrows(NegocioException.class, () -> service.agregar(8L,
                new AgregarSede(sede("dueno@xyz.co"), null,
                        superNuevo("dueno@xyz.co", "dueno@xyz.co", "Clave#Super1234")))).getCodigo());
        sinCrearNada();
    }

    /** Confirmación del super administrador distinta, o su correo ya usado: se rechaza sin alta. */
    @Test
    void lasConfirmacionesYElCorreoDelSuperAdminSeValidanAntes() {
        assertEquals("CONFIRMACION_NO_COINCIDE", assertThrows(ParametroInvalidoException.class,
                () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null,
                        superNuevo("dueno@xyz.co", "otro@xyz.co", "Clave#Super1234")))).getCodigo());
        assertEquals("CONFIRMACION_NO_COINCIDE", assertThrows(ParametroInvalidoException.class,
                () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null,
                        superNuevo("dueno@xyz.co", "dueno@xyz.co", "Clave#Super9999")))).getCodigo());
        when(superAdmins.existsByCorreoIgnoreCase("dueno@xyz.co")).thenReturn(true);
        assertEquals("CORREO_DUPLICADO", assertThrows(NegocioException.class,
                () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null,
                        superNuevo("dueno@xyz.co", "dueno@xyz.co", "Clave#Super1234")))).getCodigo());
        sinCrearNada();
    }

    /** Un correo del super administrador que ya usa un usuario de la empresa de origen se rechaza antes del alta. */
    @Test
    void elCorreoDelSuperAdminDebeEstarLibreEnLaEmpresa() {
        doThrow(new NegocioException("CORREO_EN_USO_EMPRESA", "en uso")).when(vinculos)
                .exigirCorreoLibre(isNull(), eq(8L), eq("dueno@xyz.co"));
        assertEquals("CORREO_EN_USO_EMPRESA", assertThrows(NegocioException.class,
                () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null,
                        superNuevo("dueno@xyz.co", "dueno@xyz.co", "Clave#Super1234")))).getCodigo());
        sinCrearNada();
    }

    /** Un grupo inactivo da 409 sin alta. */
    @Test
    void elGrupoInactivoSeRechaza() {
        conGrupo(false);
        assertEquals("GRUPO_INACTIVO", assertThrows(NegocioException.class,
                () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null, null))).getCodigo());
        sinCrearNada();
    }

    /** Si falla asignar la sede, se relanza, se audita el fallo y la sede no se borra. */
    @Test
    void siFallaAsignarLaSedeSeAuditaYNoSeBorra() {
        conGrupo(true, superActivo("dueno@xyz.co"));
        doThrow(new NegocioException("CORREO_EN_USO_EMPRESA", "en uso")).when(grupoService).asignarEmpresa(20L, 3L);

        assertThrows(NegocioException.class, () -> service.agregar(8L, new AgregarSede(sede("pedro@xyz.co"), null, null)));

        var detalle = ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_SEDE_AGREGAR), eq(20L), eq(false),
                detalle.capture());
        assertTrue(detalle.getValue().contains("sede=20 creada") && detalle.getValue().contains("reparar en Grupos"));
        verify(auditoria, never()).registrar(anyLong(), any(), anyLong(), eq(true), anyString());
        verify(empresaService, never()).obtener(anyLong());
    }
}
