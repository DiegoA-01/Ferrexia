package com.proyecto.supply_core.grupo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.SuperAdminCrearRequest;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupoEmpresa;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.TrasladoGrupoRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.service.PlataformaAuditoriaService;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;

/** Grupos en la consola de la plataforma: crear, asignar empresas y crear al super administrador (spec 035). */
class GrupoPlataformaServiceTest {

    private final GrupoEmpresaRepository grupos = mock(GrupoEmpresaRepository.class);
    private final UsuarioGrupoRepository superAdmins = mock(UsuarioGrupoRepository.class);
    private final UsuarioGrupoEmpresaRepository vinculos = mock(UsuarioGrupoEmpresaRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final GrupoVinculoService vinculo = mock(GrupoVinculoService.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final TrasladoGrupoRepository traslados = mock(TrasladoGrupoRepository.class);
    private final com.proyecto.supply_core.usuario.service.CorreoGlobal correoGlobal =
            mock(com.proyecto.supply_core.usuario.service.CorreoGlobal.class);
    private final GrupoPlataformaService service = new GrupoPlataformaService(grupos, superAdmins, vinculos, empresas, traslados,
            vinculo, encoder, auditoria, correoGlobal);

    private GrupoEmpresa grupo;
    private Empresa a;
    private Empresa b;

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(PlataformaActual.ATRIBUTO, new PlataformaAutenticada(3L, "dueno@x.com", "Dueño"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        grupo = new GrupoEmpresa();
        grupo.setId(2L);
        grupo.setNombre("Ferrecentro");
        a = empresa(10L, null);
        b = empresa(11L, null);
        when(grupos.findById(2L)).thenReturn(Optional.of(grupo));
        when(grupos.saveAndFlush(any())).thenAnswer(i -> {
            GrupoEmpresa g = i.getArgument(0);
            g.setId(9L);
            return g;
        });
        when(grupos.save(any())).thenAnswer(i -> {
            GrupoEmpresa g = i.getArgument(0);
            g.setId(9L);
            return g;
        });
        when(empresas.findById(10L)).thenReturn(Optional.of(a));
        when(empresas.findById(11L)).thenReturn(Optional.of(b));
        when(superAdmins.saveAndFlush(any())).thenAnswer(i -> {
            UsuarioGrupo u = i.getArgument(0);
            u.setId(70L);
            return u;
        });
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static Empresa empresa(Long id, Long grupoId) {
        Empresa e = new Empresa();
        e.setId(id);
        e.setRazonSocial("Empresa " + id);
        e.setNombreComercial("Comercial " + id);
        e.setCodigoPublico("emp" + id);
        e.setGrupoId(grupoId);
        return e;
    }

    private static UsuarioGrupo superAdmin(Long id, String correo, boolean activo) {
        UsuarioGrupo u = new UsuarioGrupo();
        u.setId(id);
        u.setGrupoId(2L);
        u.setNombre("Super " + id);
        u.setCorreo(correo);
        u.setActivo(activo);
        return u;
    }

    @Test
    void crearUnGrupoLimpiaElNombreLoAudita() {
        var r = service.crear("  Ferre   Norte ");

        assertEquals("Ferre Norte", r.nombre());
        assertTrue(r.empresas().isEmpty());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_CREAR), isNull(), eq(true), anyString());
    }

    @Test
    void noSePuedeCrearUnGrupoConNombreRepetido() {
        when(grupos.existsByNombreIgnoreCase("Ferrecentro")).thenReturn(true);

        var ex = assertThrows(NegocioException.class, () -> service.crear("Ferrecentro"));

        assertEquals("GRUPO_DUPLICADO", ex.getCodigo());
        verify(grupos, never()).save(any());
    }

    @Test
    void alAsignarUnaEmpresaVinculaACadaSuperAdministradorActivo() {
        when(superAdmins.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(superAdmin(70L, "s1@g.com", true),
                superAdmin(71L, "s2@g.com", false)));

        var r = service.asignarEmpresa(10L, 2L);

        assertEquals(2L, r.grupoId());
        assertEquals(2L, a.getGrupoId());
        verify(vinculo).vincular(eq(70L), eq(10L), eq("Super 70"), eq("s1@g.com"));
        verify(vinculo, never()).vincular(eq(71L), anyLong(), anyString(), anyString());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_ASIGNAR_EMPRESA), eq(10L), eq(true), anyString());
    }

    @Test
    void siUnCorreoChocaConUnUsuarioDeLaEmpresaNoSeCambiaNada() {
        when(superAdmins.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(superAdmin(70L, "s1@g.com", true)));
        doThrow(new NegocioException("CORREO_EN_USO_EMPRESA", "choca")).when(vinculo).exigirCorreoLibre(70L, 10L,
                "s1@g.com");

        assertThrows(NegocioException.class, () -> service.asignarEmpresa(10L, 2L));

        assertNull(a.getGrupoId());
        verify(empresas, never()).save(any());
        verify(vinculo, never()).vincular(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    void alSacarUnaEmpresaDelGrupoSeDesactivanLosUsuariosVinculados() {
        a.setGrupoId(2L);
        when(superAdmins.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(superAdmin(70L, "s1@g.com", true),
                superAdmin(71L, "s2@g.com", false)));

        var r = service.asignarEmpresa(10L, null);

        assertEquals(9L, r.grupoId()); // nunca queda sin grupo (D74): pasa a uno propio nuevo, sin dueños
        assertEquals(9L, a.getGrupoId());
        ArgumentCaptor<GrupoEmpresa> propio = ArgumentCaptor.forClass(GrupoEmpresa.class);
        verify(grupos).saveAndFlush(propio.capture());
        assertEquals("Comercial 10", propio.getValue().getNombre());
        verify(vinculo).desvincular(70L, 10L);
        verify(vinculo).desvincular(71L, 10L);
        verify(vinculo, never()).vincular(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    void alCambiarDeGrupoSeDesvinculaDelAnteriorYSeVinculaAlNuevo() {
        a.setGrupoId(5L);
        GrupoEmpresa otro = new GrupoEmpresa();
        otro.setId(6L);
        otro.setNombre("Otro");
        when(grupos.findById(6L)).thenReturn(Optional.of(otro));
        UsuarioGrupo viejo = superAdmin(70L, "viejo@g.com", true);
        viejo.setGrupoId(5L);
        UsuarioGrupo nuevo = superAdmin(80L, "nuevo@g.com", true);
        nuevo.setGrupoId(6L);
        when(superAdmins.findByGrupoIdOrderByIdAsc(5L)).thenReturn(List.of(viejo));
        when(superAdmins.findByGrupoIdOrderByIdAsc(6L)).thenReturn(List.of(nuevo));

        service.asignarEmpresa(10L, 6L);

        verify(vinculo).desvincular(70L, 10L);
        verify(vinculo).vincular(eq(80L), eq(10L), anyString(), eq("nuevo@g.com"));
        assertEquals(6L, a.getGrupoId());
    }

    @Test
    void unaEmpresaOUnGrupoInexistentesDan404() {
        assertThrows(NoEncontradoException.class, () -> service.asignarEmpresa(99L, 2L));
        assertThrows(NoEncontradoException.class, () -> service.asignarEmpresa(10L, 99L));
        assertThrows(NoEncontradoException.class,
                () -> service.crearSuperAdmin(99L, new SuperAdminCrearRequest("Ana", "ana@g.com", "ClaveSegura1234", "ana@g.com", "ClaveSegura1234")));
    }

    @Test
    void crearAlSuperAdministradorGuardaLaClaveConHashYLoVinculaEnCadaEmpresaDelGrupo() {
        when(empresas.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(empresa(10L, 2L), empresa(11L, 2L)));

        var r = service.crearSuperAdmin(2L, new SuperAdminCrearRequest(" Ana Pérez ", " ANA@Grupo.com ", "ClaveSegura1234", "ANA@grupo.COM", "ClaveSegura1234"));

        ArgumentCaptor<UsuarioGrupo> captura = ArgumentCaptor.forClass(UsuarioGrupo.class);
        verify(superAdmins).saveAndFlush(captura.capture());
        UsuarioGrupo guardado = captura.getValue();
        assertEquals("ana@grupo.com", guardado.getCorreo());
        assertEquals("Ana Pérez", guardado.getNombre());
        assertNotEquals("ClaveSegura1234", guardado.getHashPassword());
        assertTrue(encoder.matches("ClaveSegura1234", guardado.getHashPassword()));
        assertFalse(guardado.isMfaActivo());
        assertEquals(70L, r.id());
        verify(vinculo).vincular(70L, 10L, "Ana Pérez", "ana@grupo.com");
        verify(vinculo).vincular(70L, 11L, "Ana Pérez", "ana@grupo.com");
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_SUPER_ADMIN_CREAR), isNull(), eq(true), anyString());
    }

    @Test
    void unCorreoYaUsadoPorOtroSuperAdministradorSeRechaza() {
        when(correoGlobal.enUso("ana@grupo.com", null)).thenReturn(true);

        var ex = assertThrows(NegocioException.class,
                () -> service.crearSuperAdmin(2L, new SuperAdminCrearRequest("Ana", "ana@grupo.com", "ClaveSegura1234", "ana@grupo.com", "ClaveSegura1234")));

        assertEquals("CORREO_DUPLICADO", ex.getCodigo());
        verify(superAdmins, never()).saveAndFlush(any());
    }

    @Test
    void siFallaElVinculoDeUnaEmpresaElSuperAdministradorQuedaDesactivadoYSinVinculos() {
        when(empresas.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(empresa(10L, 2L), empresa(11L, 2L)));
        doThrow(new IllegalStateException("falla")).when(vinculo).vincular(eq(70L), eq(11L), anyString(), anyString());
        when(vinculos.findByUsuarioGrupoId(70L)).thenReturn(List.of(new UsuarioGrupoEmpresa(70L, 10L, 500L)));

        assertThrows(IllegalStateException.class,
                () -> service.crearSuperAdmin(2L, new SuperAdminCrearRequest("Ana", "ana@grupo.com", "ClaveSegura1234", "ana@grupo.com", "ClaveSegura1234")));

        ArgumentCaptor<UsuarioGrupo> captura = ArgumentCaptor.forClass(UsuarioGrupo.class);
        verify(superAdmins, org.mockito.Mockito.atLeastOnce()).save(captura.capture());
        assertFalse(captura.getValue().isActivo());
        assertEquals(1, captura.getValue().getVersionSesion());
        verify(vinculo).desvincular(70L, 10L);
        verify(vinculo).desvincular(70L, 11L);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_SUPER_ADMIN_CREAR), isNull(), eq(false), anyString());
    }

    @Test
    void desactivarAlSuperAdministradorSubeSuVersionDeSesionYDesactivaSusUsuariosEnTodasLasEmpresasVinculadas() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", true);
        u.setVersionSesion(2);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));
        when(empresas.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(empresa(10L, 2L)));
        // vínculo con una empresa que ya salió del grupo: también se corta
        when(vinculos.findByUsuarioGrupoId(70L)).thenReturn(List.of(new UsuarioGrupoEmpresa(70L, 10L, 500L),
                new UsuarioGrupoEmpresa(70L, 12L, 501L)));

        var r = service.cambiarEstado(2L, 70L, false);

        assertFalse(r.activo());
        assertEquals(3, u.getVersionSesion());
        verify(vinculo).desvincular(70L, 10L);
        verify(vinculo).desvincular(70L, 12L);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_SUPER_ADMIN_ESTADO), isNull(), eq(true), anyString());
    }

    @Test
    void reactivarAlSuperAdministradorLoVuelveAVincularEnLasEmpresasDelGrupo() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", false);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));
        when(empresas.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(empresa(10L, 2L)));

        var r = service.cambiarEstado(2L, 70L, true);

        assertTrue(r.activo());
        verify(vinculo).vincular(70L, 10L, "Super 70", "ana@grupo.com");
    }

    @Test
    void unSuperAdministradorDeOtroGrupoNoSePuedeCambiarDesdeEste() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", true);
        u.setGrupoId(5L);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));

        assertThrows(NoEncontradoException.class, () -> service.cambiarEstado(2L, 70L, false));
        assertTrue(u.isActivo());
    }

    @Test
    void conTrasladosEnTransitoNoSeSacaUnaEmpresaDelGrupoNiSePasaAOtro() {
        a.setGrupoId(2L);
        GrupoEmpresa otro = new GrupoEmpresa();
        otro.setId(6L);
        otro.setNombre("Otro");
        when(grupos.findById(6L)).thenReturn(Optional.of(otro));
        when(traslados.hayEnTransito(10L)).thenReturn(true);

        NegocioException sacar = assertThrows(NegocioException.class, () -> service.asignarEmpresa(10L, null));
        NegocioException pasar = assertThrows(NegocioException.class, () -> service.asignarEmpresa(10L, 6L));

        assertEquals("TRASLADOS_EN_TRANSITO", sacar.getCodigo());
        assertEquals("TRASLADOS_EN_TRANSITO", pasar.getCodigo());
        assertEquals(2L, a.getGrupoId());
        verify(vinculo, never()).desvincular(anyLong(), anyLong());
        verify(empresas, never()).save(any());
    }

    @Test
    void conTrasladosEnTransitoSiSePuedeRepetirLaAsignacionAlMismoGrupo() {
        a.setGrupoId(2L);
        when(traslados.hayEnTransito(10L)).thenReturn(true);

        var r = service.asignarEmpresa(10L, 2L);

        assertEquals(2L, r.grupoId());
    }

    @Test
    void reiniciarElMfaBorraElSecretoCortaLasSesionesYLoAudita() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", true);
        u.setMfaSecreto("SECRETO");
        u.setMfaActivo(true);
        u.setMfaUltimoPaso(55L);
        u.setVersionSesion(4);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));

        var r = service.reiniciarMfa(2L, 70L);

        assertNull(u.getMfaSecreto());
        assertFalse(u.isMfaActivo());
        assertNull(u.getMfaUltimoPaso());
        assertEquals(5, u.getVersionSesion());
        assertFalse(r.mfaActivo());
        verify(superAdmins).save(u);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_SUPER_ADMIN_REINICIAR_MFA), isNull(), eq(true),
                anyString());
    }

    @Test
    void noSeReiniciaElMfaDeUnSuperAdministradorDeOtroGrupo() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", true);
        u.setGrupoId(5L);
        u.setMfaActivo(true);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));

        assertThrows(NoEncontradoException.class, () -> service.reiniciarMfa(2L, 70L));
        assertTrue(u.isMfaActivo());
        verify(auditoria, never()).registrar(anyLong(), eq(AccionPlataforma.GRUPO_SUPER_ADMIN_REINICIAR_MFA), any(),
                org.mockito.ArgumentMatchers.anyBoolean(), anyString());
    }

    @Test
    void renombrarLimpiaElNombreYAuditaElAntesYElDespues() {
        var r = service.renombrar(2L, "  Ferre   Norte ");

        assertEquals("Ferre Norte", r.nombre());
        assertEquals("Ferre Norte", grupo.getNombre());
        ArgumentCaptor<String> detalle = ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_RENOMBRAR), isNull(), eq(true), detalle.capture());
        assertTrue(detalle.getValue().contains("Ferrecentro") && detalle.getValue().contains("Ferre Norte"));
    }

    @Test
    void renombrarConElNombreDeOtroGrupoDa409YNoGuarda() {
        when(grupos.existsByNombreIgnoreCaseAndIdNot("Otro", 2L)).thenReturn(true);

        var ex = assertThrows(NegocioException.class, () -> service.renombrar(2L, "Otro"));

        assertEquals("GRUPO_DUPLICADO", ex.getCodigo());
        assertEquals("Ferrecentro", grupo.getNombre());
        verify(grupos, never()).save(any());
        verify(auditoria, never()).registrar(anyLong(), eq(AccionPlataforma.GRUPO_RENOMBRAR), any(),
                org.mockito.ArgumentMatchers.anyBoolean(), anyString());
    }

    @Test
    void renombrarUnGrupoInexistenteDa404() {
        assertThrows(NoEncontradoException.class, () -> service.renombrar(99L, "X"));
    }

    @Test
    void eliminarUnGrupoVacioLoBorraYLoAudita() {
        service.eliminar(2L);

        verify(grupos).delete(grupo);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_ELIMINAR), isNull(), eq(true), anyString());
    }

    @Test
    void noSeEliminaUnGrupoConEmpresas() {
        when(empresas.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(empresa(10L, 2L)));

        var ex = assertThrows(NegocioException.class, () -> service.eliminar(2L));

        assertEquals("GRUPO_CON_DATOS", ex.getCodigo());
        verify(grupos, never()).delete(any());
    }

    @Test
    void noSeEliminaUnGrupoConDuenosAunqueEstenDesactivados() {
        when(superAdmins.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(superAdmin(70L, "a@g.com", false)));

        var ex = assertThrows(NegocioException.class, () -> service.eliminar(2L));

        assertEquals("GRUPO_CON_DATOS", ex.getCodigo());
        verify(grupos, never()).delete(any());
    }

    @Test
    void noSeEliminaUnGrupoConTraslados() {
        when(traslados.existsByGrupoId(2L)).thenReturn(true);

        var ex = assertThrows(NegocioException.class, () -> service.eliminar(2L));

        assertEquals("GRUPO_CON_DATOS", ex.getCodigo());
        verify(grupos, never()).delete(any());
        verify(auditoria, never()).registrar(anyLong(), eq(AccionPlataforma.GRUPO_ELIMINAR), any(),
                org.mockito.ArgumentMatchers.anyBoolean(), anyString());
    }

    @Test
    void eliminarUnGrupoInexistenteDa404() {
        assertThrows(NoEncontradoException.class, () -> service.eliminar(99L));
    }

    @Test
    void listarDiceQueGruposTienenTraslados() {
        GrupoEmpresa otro = new GrupoEmpresa();
        otro.setId(3L);
        otro.setNombre("Otro");
        when(grupos.findAll()).thenReturn(List.of(grupo, otro));
        when(traslados.gruposConTraslados()).thenReturn(List.of(3L));

        var lista = service.listar();

        assertEquals(3L, lista.get(0).id());
        assertTrue(lista.stream().filter(g -> g.id() == 3L).findFirst().orElseThrow().tieneTraslados());
        assertFalse(lista.stream().filter(g -> g.id() == 2L).findFirst().orElseThrow().tieneTraslados());
    }

    @Test
    void siElCorreoOLaClaveDeConfirmacionNoCoincidenNoSeCreaNada() {
        var correo = assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.crearSuperAdmin(2L,
                        new SuperAdminCrearRequest("Ana", "ana@grupo.com", "ClaveSegura1234", "otra@grupo.com", "ClaveSegura1234")));
        var clave = assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.crearSuperAdmin(2L,
                        new SuperAdminCrearRequest("Ana", "ana@grupo.com", "ClaveSegura1234", "ana@grupo.com", "ClaveSegura9999")));

        assertEquals("CONFIRMACION_NO_COINCIDE", correo.getCodigo());
        assertEquals("CONFIRMACION_NO_COINCIDE", clave.getCodigo());
        verify(superAdmins, never()).saveAndFlush(any());
        verify(vinculo, never()).vincular(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    void renombrarDevuelveElGrupoCompletoConSusEmpresasDuenosYTraslados() {
        when(empresas.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(empresa(10L, 2L)));
        when(superAdmins.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(superAdmin(70L, "a@g.com", true)));
        when(traslados.existsByGrupoId(2L)).thenReturn(true);

        var r = service.renombrar(2L, "Nuevo");

        assertEquals(1, r.empresas().size());
        assertEquals(1, r.superAdmins().size());
        assertTrue(r.tieneTraslados());
    }

    @Test
    void siLaBaseRechazaElNombreRepetidoRenombrarDa409() {
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("uq")).when(grupos).flush();

        var ex = assertThrows(NegocioException.class, () -> service.renombrar(2L, "Otro"));

        assertEquals("GRUPO_DUPLICADO", ex.getCodigo());
        verify(auditoria, never()).registrar(anyLong(), eq(AccionPlataforma.GRUPO_RENOMBRAR), any(),
                org.mockito.ArgumentMatchers.anyBoolean(), anyString());
    }

    @Test
    void siUnaLlaveForaneaImpideBorrarElGrupoEliminarDa409() {
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("fk")).when(grupos).flush();

        var ex = assertThrows(NegocioException.class, () -> service.eliminar(2L));

        assertEquals("GRUPO_CON_DATOS", ex.getCodigo());
        verify(auditoria, never()).registrar(anyLong(), eq(AccionPlataforma.GRUPO_ELIMINAR), any(),
                org.mockito.ArgumentMatchers.anyBoolean(), anyString());
    }

    @Test
    void nombreLibreAgregaNumeroHastaQueNingunGrupoLoUse() {
        when(grupos.existsByNombreIgnoreCase("Ferre")).thenReturn(true);
        when(grupos.existsByNombreIgnoreCase("Ferre 2")).thenReturn(true);

        assertEquals("Ferre 3", service.nombreLibre("  Ferre  "));
        assertEquals("Otra", service.nombreLibre("Otra"));
    }

    @Test
    void nombreLibreRecortaA150YNoSePasaConElSufijo() {
        String largo = "X".repeat(200);
        when(grupos.existsByNombreIgnoreCase("X".repeat(150))).thenReturn(true);

        String nombre = service.nombreLibre(largo);

        assertEquals(150, nombre.length());
        assertTrue(nombre.endsWith(" 2"));
    }

    @Test
    void crearParaEmpresaReintentaUnaVezSiLaBaseRechazaElNombre() {
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("dup"))
                .doAnswer(i -> {
                    GrupoEmpresa g = i.getArgument(0);
                    g.setId(12L);
                    return g;
                }).when(grupos).saveAndFlush(any());

        assertEquals(12L, service.crearParaEmpresa("Ferre").getId());
    }

    @Test
    void crearParaEmpresaSeRindeAlSegundoChoqueConLaBase() {
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("dup"))
                .when(grupos).saveAndFlush(any());

        assertEquals("GRUPO_DUPLICADO", assertThrows(NegocioException.class, () -> service.crearParaEmpresa("Ferre")).getCodigo());
    }

    @Test
    void reactivarAUnDuenoConCorreoYaTomadoPorUnUsuarioDa409() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", false);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));
        when(empresas.findByGrupoIdOrderByIdAsc(2L)).thenReturn(List.of(empresa(10L, 2L)));
        when(correoGlobal.enUsoPorUsuario("ana@grupo.com")).thenReturn(true);

        assertEquals("CORREO_DUPLICADO", assertThrows(NegocioException.class, () -> service.cambiarEstado(2L, 70L, true)).getCodigo());
        assertFalse(u.isActivo());
    }

    @Test
    void restablecerLaClaveDelDuenoCambiaElHashSubeLaVersionYCortaLasSesionesDeTodasSusSedes() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", true);
        u.setIntentosFallidos(4);
        u.setMfaSecreto("S");
        u.setMfaActivo(true);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));
        when(vinculos.findByUsuarioGrupoId(70L)).thenReturn(List.of(new UsuarioGrupoEmpresa(70L, 10L, 500L),
                new UsuarioGrupoEmpresa(70L, 11L, 501L)));

        service.restablecerClave(2L, 70L, new com.proyecto.supply_core.grupo.dto.GrupoDtos.RestablecerDueno("Nueva1234", "Nueva1234", false));

        assertTrue(encoder.matches("Nueva1234", u.getHashPassword()));
        assertEquals(1, u.getVersionSesion());
        assertEquals(0, u.getIntentosFallidos());
        assertTrue(u.isMfaActivo()); // sin reiniciar el segundo factor
        verify(vinculo).cortarSesiones(70L, 10L);
        verify(vinculo).cortarSesiones(70L, 11L);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.GRUPO_DUENO_CLAVE), isNull(), eq(true),
                org.mockito.ArgumentMatchers.argThat(d -> !d.contains("Nueva1234") && d.contains("mfaReiniciado=false")));
    }

    @Test
    void restablecerLaClaveConReiniciarMfaBorraElSegundoFactor() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", true);
        u.setMfaSecreto("S");
        u.setMfaActivo(true);
        u.setMfaUltimoPaso(5L);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));

        service.restablecerClave(2L, 70L, new com.proyecto.supply_core.grupo.dto.GrupoDtos.RestablecerDueno("Nueva1234", "Nueva1234", true));

        assertNull(u.getMfaSecreto());
        assertFalse(u.isMfaActivo());
        assertNull(u.getMfaUltimoPaso());
    }

    @Test
    void restablecerLaClaveExigeConfirmacionYQueLaCuentaSeaDelGrupo() {
        UsuarioGrupo u = superAdmin(70L, "ana@grupo.com", true);
        when(superAdmins.findById(70L)).thenReturn(Optional.of(u));

        assertEquals("CONFIRMACION_NO_COINCIDE", assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.restablecerClave(2L, 70L,
                        new com.proyecto.supply_core.grupo.dto.GrupoDtos.RestablecerDueno("Nueva1234", "Otra12345", false))).getCodigo());
        assertThrows(NoEncontradoException.class, () -> service.restablecerClave(5L, 70L,
                new com.proyecto.supply_core.grupo.dto.GrupoDtos.RestablecerDueno("Nueva1234", "Nueva1234", false)));
        verify(superAdmins, never()).save(any());
    }
}
