package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.plataforma.dto.EmpresaCambiosRequests;
import com.proyecto.supply_core.plataforma.dto.EmpresaCrearRequest;
import com.proyecto.supply_core.plataforma.entity.EmpresaModulo;
import com.proyecto.supply_core.plataforma.entity.Modulo;
import com.proyecto.supply_core.plataforma.entity.Plan;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.EmpresaModuloRepository;
import com.proyecto.supply_core.plataforma.repository.ModuloRepository;
import com.proyecto.supply_core.plataforma.repository.PlanRepository;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;
import com.proyecto.supply_core.security.repository.RefreshTokenRepository;
import com.proyecto.supply_core.usuario.repository.AdministradorVista;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;
import com.proyecto.supply_core.usuario.service.CorreoGlobal;
import com.proyecto.supply_core.usuario.service.UsuarioService;

class EmpresaPlataformaServiceTest {

    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final SuscripcionRepository suscripciones = mock(SuscripcionRepository.class);
    private final PlanRepository planes = mock(PlanRepository.class);
    private final ModuloRepository modulos = mock(ModuloRepository.class);
    private final EmpresaModuloRepository excepciones = mock(EmpresaModuloRepository.class);
    private final EmpresaAltaService alta = mock(EmpresaAltaService.class);
    private final AccesoEmpresaService acceso = mock(AccesoEmpresaService.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final RefreshTokenRepository refresh = mock(RefreshTokenRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final CorreoGlobal correoGlobal = mock(CorreoGlobal.class);
    private final GrupoEmpresaRepository grupos = mock(GrupoEmpresaRepository.class);
    private final UsuarioGrupoRepository usuariosGrupo = mock(UsuarioGrupoRepository.class);
    private final UsuarioService usuariosService = mock(UsuarioService.class);
    private final com.proyecto.supply_core.grupo.service.GrupoPlataformaService grupoService =
            mock(com.proyecto.supply_core.grupo.service.GrupoPlataformaService.class);
    private final EmpresaPlataformaService service = new EmpresaPlataformaService(empresas, suscripciones, planes,
            modulos, excepciones, alta, acceso, auditoria, refresh, usuarios, correoGlobal, grupos, usuariosGrupo, usuariosService, grupoService,
            Clock.fixed(Instant.parse("2026-12-10T15:00:00Z"), ZoneId.of("America/Bogota")));

    private Plan basico;
    private Plan pro;
    private Empresa empresa;
    private Suscripcion suscripcion;

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(PlataformaActual.ATRIBUTO, new PlataformaAutenticada(3L, "dueno@x.com", "Dueño"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        basico = plan(1L, "BASICO", "INVENTARIO", "COMPRAS");
        pro = plan(2L, "PROFESIONAL", "INVENTARIO", "COMPRAS", "REPORTES");
        when(planes.findByCodigoIgnoreCase("BASICO")).thenReturn(Optional.of(basico));
        when(planes.findByCodigoIgnoreCase("PROFESIONAL")).thenReturn(Optional.of(pro));
        empresa = new Empresa();
        empresa.setId(8L);
        empresa.setRazonSocial("Ferretería El Tornillo");
        empresa.setNit("900456789-1");
        empresa.setCodigoPublico("el-tornillo");
        suscripcion = new Suscripcion();
        suscripcion.setEmpresaId(8L);
        suscripcion.setPlan(basico);
        suscripcion.setEstado(EstadoSuscripcion.ACTIVA);
        when(empresas.findById(8L)).thenReturn(Optional.of(empresa));
        when(suscripciones.findByEmpresaId(8L)).thenReturn(Optional.of(suscripcion));
        when(suscripciones.bloquearPorEmpresa(8L)).thenReturn(Optional.of(suscripcion));
        when(excepciones.findByEmpresaId(8L)).thenReturn(List.of());
        List<Modulo> catalogo = List.of(modulo("COMPRAS"), modulo("INVENTARIO"), modulo("REPORTES"));
        when(modulos.findAllByOrderByCodigoAsc()).thenReturn(catalogo);
        when(modulos.existsById(anyString())).thenAnswer(i -> Set.of("COMPRAS", "INVENTARIO", "REPORTES").contains(i.getArgument(0)));
        GrupoEmpresa propio = new GrupoEmpresa();
        propio.setId(5L);
        propio.setNombre("Ferrecentro");
        when(grupoService.crearParaEmpresa(anyString())).thenReturn(propio);
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void elDetalleMuestraQuienAdministraLaEmpresaConSoloNombreYCorreo() {
        AdministradorVista admin = mock(AdministradorVista.class);
        when(admin.getNombre()).thenReturn("Laura Gómez");
        when(admin.getCorreo()).thenReturn("laura@eltornillo.co");
        when(usuarios.administradorDe(8L)).thenReturn(List.of(admin));

        var d = service.obtener(8L);

        assertEquals("Laura Gómez", d.administrador().nombre());
        assertEquals("laura@eltornillo.co", d.administrador().correo());
        assertEquals("Ferretería El Tornillo", d.empresa().razonSocial());
        assertEquals("900456789-1", d.empresa().nit());
    }

    @Test
    void sinAdministradorElDetalleNoFalla() {
        when(usuarios.administradorDe(8L)).thenReturn(List.of());

        assertEquals(null, service.obtener(8L).administrador());
    }

    @Test
    void elCodigoSeGuardaComoSeEscribioSinEspaciosDeMas() {
        assertEquals("Ferretería DON Martín 2", EmpresaAltaService.normalizarCodigo("  Ferretería   DON\tMartín 2 "));
        assertEquals("demo", EmpresaAltaService.normalizarCodigo("demo"));
    }

    @Test
    void listaLasEmpresasConSuPlanYEstadoSinTocarDatosDeNegocio() {
        when(empresas.findAll()).thenReturn(List.of(empresa));
        when(suscripciones.findAllByOrderByEmpresaIdDesc()).thenReturn(List.of(suscripcion));

        var lista = service.listar();

        assertEquals(1, lista.size());
        assertEquals("BASICO", lista.get(0).plan());
        assertEquals(EstadoSuscripcion.ACTIVA, lista.get(0).estado());
    }

    /** Spec 024: sin planes, todo módulo está habilitado salvo los que la plataforma apagó (el plan BASICO no cuenta). */
    @Test
    void elDetalleMuestraTodosLosModulosHabilitadosMenosLosApagados() {
        when(excepciones.findByEmpresaId(8L)).thenReturn(List.of(excepcion("REPORTES", true), excepcion("COMPRAS", false)));

        var d = service.obtener(8L);

        var porCodigo = d.modulos().stream().collect(java.util.stream.Collectors.toMap(m -> m.codigo(), m -> m));
        assertTrue(porCodigo.get("INVENTARIO").activo());
        assertFalse(porCodigo.get("COMPRAS").activo());     // apagado por la plataforma
        assertEquals(Boolean.FALSE, porCodigo.get("COMPRAS").excepcion());
        assertTrue(porCodigo.get("REPORTES").activo());     // el plan BASICO no lo traía: ya no importa
        assertEquals(null, porCodigo.get("REPORTES").excepcion());
        assertThrows(NoEncontradoException.class, () -> service.obtener(99L));
    }

    /** Spec 024: en el alta se eligen los módulos; los demás quedan apagados. Sin plan, se guarda el de por defecto. */
    @Test
    void elAltaApagaLosModulosQueNoSeEligieronYSinPlanUsaElDePorDefecto() {
        Plan empresarial = plan(3L, "EMPRESARIAL", "INVENTARIO");
        when(planes.findByCodigoIgnoreCase("EMPRESARIAL")).thenReturn(Optional.of(empresarial));
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), any(), eq(empresarial), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(conModulos(null, List.of("compras", " INVENTARIO ")));

        var guardadas = org.mockito.ArgumentCaptor.forClass(EmpresaModulo.class);
        verify(excepciones).save(guardadas.capture());
        assertEquals("REPORTES", guardadas.getValue().getModuloCodigo());
        assertFalse(guardadas.getValue().isHabilitado());
        assertEquals(9L, guardadas.getValue().getEmpresaId());
    }

    /** Sin lista de módulos (como antes) quedan todos; una lista vacía o con un módulo inventado se rechaza. */
    @Test
    void elAltaSinListaHabilitaTodoYConListaVaciaOInventadaSeRechaza() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), any(), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(solicitud("901223114-5", null, "BASICO", null));
        verify(excepciones, never()).save(any());

        assertEquals("SIN_MODULOS", codigo(() -> service.crear(conModulos("BASICO", List.of()))));
        assertEquals("MODULO_INEXISTENTE", codigo(() -> service.crear(conModulos("BASICO", List.of("COMPRAS", "NADA")))));
    }

    @Test
    void altaCreaElGrupoLaEmpresaYElDuenoYAudita() {
        Empresa nueva = new Empresa();
        nueva.setId(9L);
        nueva.setRazonSocial("Ferrecentro");
        nueva.setNit("901223114-5");
        nueva.setCodigoPublico("ferrecentro");
        Suscripcion s = new Suscripcion();
        s.setEmpresaId(9L);
        s.setPlan(pro);
        s.setEstado(EstadoSuscripcion.PRUEBA);
        when(alta.crearEmpresa(any(), eq("ferrecentro"), eq(pro), eq(EstadoSuscripcion.PRUEBA), any(), any(), any())).thenReturn(nueva);
        when(empresas.findById(9L)).thenReturn(Optional.of(nueva));
        when(suscripciones.findByEmpresaId(9L)).thenReturn(Optional.of(s));
        when(excepciones.findByEmpresaId(9L)).thenReturn(List.of());

        var r = service.crear(solicitud("901223114-5", "ferrecentro", "PROFESIONAL", null));

        assertEquals(9L, r.empresa().id());
        assertEquals("PROFESIONAL", r.empresa().plan());
        verify(alta).sembrarEmpresa("Sin dirección");
        org.mockito.InOrder orden = org.mockito.Mockito.inOrder(grupoService, alta);
        orden.verify(grupoService).crearParaEmpresa("Ferrecentro S.A.S.");
        orden.verify(alta).sembrarEmpresa(anyString());
        orden.verify(grupoService).asignarEmpresa(9L, 5L);
        // la normalización del correo la hace el servicio de grupos
        orden.verify(grupoService).crearDueno(5L, "Laura Gómez", "Laura@Ferrecentro.co", "Clave12345");
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_CREAR), eq(9L), eq(true),
                org.mockito.ArgumentMatchers.argThat(d -> d.contains("grupo=5") && d.contains("dueno=laura@ferrecentro.co")
                        && !d.contains("Clave12345")));
    }

    /** El correo del dueño ya registrado como usuario o como dueño: 409 y no se crea ni el grupo ni la empresa. */
    @Test
    void elAltaConUnCorreoYaRegistradoDa409SinCrearNada() {
        when(correoGlobal.enUso("Laura@Ferrecentro.co", null)).thenReturn(true);

        assertEquals("CORREO_DUPLICADO", codigo(() -> service.crear(solicitud("901223114-5", "ferrecentro", "BASICO", null))));

        verifyNoInteractions(grupoService);
        verify(alta, never()).crearEmpresa(any(), any(), any(), any(), any(), any(), any());
    }

    /** Si falla el dueño, la empresa queda en su grupo y la auditoría dice que se repara desde Grupos. */
    @Test
    void siFallaLaCuentaDelDuenoLaEmpresaQuedaEnSuGrupoYSeAudita() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), any(), eq(basico), any(), any(), any(), any())).thenReturn(nueva);
        doThrow(new IllegalStateException("falla")).when(grupoService).crearDueno(anyLong(), anyString(), anyString(), anyString());

        assertThrows(IllegalStateException.class, () -> service.crear(solicitud("901223114-5", null, "BASICO", null)));

        verify(grupoService).asignarEmpresa(9L, 5L);
        verify(alta, never()).deshacer(anyLong());
        verify(grupoService, never()).eliminar(anyLong());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_CREAR), eq(9L), eq(true),
                org.mockito.ArgumentMatchers.argThat(d -> d.contains("reparar en Grupos")));
    }

    /** La sede no crea grupo ni dueño: solo la empresa con su sede principal. */
    @Test
    void crearSedeNoCreaGrupoNiDueno() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), any(), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        var r = service.crearSede(solicitud("901223114-5", null, "BASICO", null), null);

        assertEquals(9L, r.empresa().id());
        verify(alta).sembrarEmpresa(anyString());
        verifyNoInteractions(grupoService);
        verify(correoGlobal, never()).enUso(anyString(), any());
    }

    @Test
    void elAltaSeRechazaConPlanInvalidoEstadoInvalidoNitOCodigoRepetidos() {
        assertEquals("PLAN_INVALIDO", codigo(() -> service.crear(solicitud("901000111", "nueva", "NOEXISTE", null))));
        basico.setActivo(false);
        assertEquals("PLAN_INVALIDO", codigo(() -> service.crear(solicitud("901000111", "nueva", "BASICO", null))));
        basico.setActivo(true);
        assertEquals("ESTADO_INICIAL_INVALIDO", codigo(() -> service.crear(
                solicitud("901000111", "nueva", "BASICO", EstadoSuscripcion.SUSPENDIDA))));
        when(empresas.findByNitIgnoreCase("901000111")).thenReturn(List.of(empresa));
        assertEquals("NIT_DUPLICADO", codigo(() -> service.crear(solicitud("901000111", "nueva", "BASICO", null))));
        when(empresas.findByNitIgnoreCase("901000111")).thenReturn(List.of());
        when(empresas.idPorCodigoPublico("nueva")).thenReturn(Optional.of(5L));
        assertEquals("CODIGO_DUPLICADO", codigo(() -> service.crear(solicitud("901000111", "nueva", "BASICO", null))));
        verify(alta, never()).crearEmpresa(any(), any(), any(), any(), any(), any(), any());
    }

    /** @return empresa recién creada con su suscripción en BASICO, lista para el detalle */
    private Empresa nuevaEmpresa() {
        Empresa nueva = new Empresa();
        nueva.setId(9L);
        nueva.setRazonSocial("Ferrecentro S.A.S.");
        nueva.setNit("901223114-5");
        Suscripcion s = new Suscripcion();
        s.setEmpresaId(9L);
        s.setPlan(basico);
        s.setEstado(EstadoSuscripcion.PRUEBA);
        when(empresas.findById(9L)).thenReturn(Optional.of(nueva));
        when(suscripciones.findByEmpresaId(9L)).thenReturn(Optional.of(s));
        when(excepciones.findByEmpresaId(9L)).thenReturn(List.of());
        return nueva;
    }

    @Test
    void sinCodigoSeGeneraDesdeLaRazonSocial() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), eq("ferrecentro"), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(solicitud("901223114-5", null, "BASICO", null));

        verify(alta).crearEmpresa(any(), eq("ferrecentro"), eq(basico), any(), any(), any(), any());
    }

    @Test
    void unCodigoEnBlancoTambienSeGenera() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), eq("ferrecentro"), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(solicitud("901223114-5", "   ", "BASICO", null));

        verify(alta).crearEmpresa(any(), eq("ferrecentro"), eq(basico), any(), any(), any(), any());
    }

    @Test
    void siElCodigoGeneradoExisteSeLeAgregaUnNumero() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico("ferrecentro")).thenReturn(Optional.of(1L));
        when(empresas.idPorCodigoPublico("ferrecentro-2")).thenReturn(Optional.of(2L));
        when(empresas.idPorCodigoPublico("ferrecentro-3")).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), eq("ferrecentro-3"), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(solicitud("901223114-5", null, "BASICO", null));

        verify(alta).crearEmpresa(any(), eq("ferrecentro-3"), eq(basico), any(), any(), any(), any());
    }

    @Test
    void siDosAltasChocanConElMismoCodigoSeIntentaConElSiguiente() {
        Empresa nueva = nuevaEmpresa();
        // la primera consulta lo ve libre; al guardar, otra alta lo tomó; la segunda ya lo ve ocupado
        when(empresas.idPorCodigoPublico("ferrecentro")).thenReturn(Optional.empty(), Optional.of(7L));
        when(empresas.idPorCodigoPublico("ferrecentro-2")).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), eq("ferrecentro"), eq(basico), any(), any(), any(), any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("Duplicate entry"));
        when(alta.crearEmpresa(any(), eq("ferrecentro-2"), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(solicitud("901223114-5", null, "BASICO", null));

        verify(alta).crearEmpresa(any(), eq("ferrecentro-2"), eq(basico), any(), any(), any(), any());
    }

    @Test
    void unCodigoEscritoSeRespetaTalCual() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico("Ferrecentro Norte")).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), eq("Ferrecentro Norte"), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(solicitud("901223114-5", "  Ferrecentro   Norte ", "BASICO", null));

        verify(alta).crearEmpresa(any(), eq("Ferrecentro Norte"), eq(basico), any(), any(), any(), any());
    }

    @Test
    void siFallaElSembradoSeDeshaceLaEmpresaYElGrupoYQuedaElFalloAuditado() {
        Empresa nueva = new Empresa();
        nueva.setId(9L);
        when(alta.crearEmpresa(any(), any(), eq(basico), any(), any(), any(), any())).thenReturn(nueva);
        doThrow(new IllegalStateException("falta el rol")).when(alta).sembrarEmpresa(anyString());

        assertThrows(IllegalStateException.class, () -> service.crear(solicitud("901000111", "nueva", "BASICO", null)));

        verify(alta).deshacer(9L);
        verify(grupoService).eliminar(5L); // el grupo vacío recién creado también se borra
        verify(grupoService, never()).crearDueno(anyLong(), anyString(), anyString(), anyString());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_CREAR), isNull(), eq(false), anyString());
    }

    @Test
    void cambiarDePlanLimpiaLaMemoriaYAudita() {
        var r = service.cambiarPlan(8L, "PROFESIONAL");

        assertEquals("PROFESIONAL", r.empresa().plan());
        assertTrue(r.modulos().stream().filter(m -> m.codigo().equals("REPORTES")).findFirst().orElseThrow().activo());
        verify(acceso).invalidar(8L);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_CAMBIAR_PLAN), eq(8L), eq(true), anyString());
        assertEquals("PLAN_INVALIDO", codigo(() -> service.cambiarPlan(8L, "NOEXISTE")));
    }

    /** Spec 024: apagar guarda una fila en {@code false}; prender la borra (sin fila = habilitado). */
    @Test
    void apagarGuardaElModuloYPrenderloBorraLaFila() {
        service.excepcionDeModulo(8L, "reportes", true);   // ya estaba habilitado: no guarda nada
        verify(excepciones, never()).save(any(EmpresaModulo.class));

        service.excepcionDeModulo(8L, "reportes", false);
        var guardada = org.mockito.ArgumentCaptor.forClass(EmpresaModulo.class);
        verify(excepciones).save(guardada.capture());
        assertEquals("REPORTES", guardada.getValue().getModuloCodigo());
        assertFalse(guardada.getValue().isHabilitado());

        EmpresaModulo existente = excepcion("REPORTES", false);
        when(excepciones.findByEmpresaIdAndModuloCodigo(8L, "REPORTES")).thenReturn(Optional.of(existente));
        service.excepcionDeModulo(8L, "REPORTES", true);
        verify(excepciones).delete(existente);
        verify(acceso, org.mockito.Mockito.times(3)).invalidar(8L);
        assertEquals("MODULO_INEXISTENTE", codigo(() -> service.excepcionDeModulo(8L, "NOEXISTE", true)));
    }

    @Test
    void suspenderExigeMotivoRevocaLasSesionesYLimpiaLaMemoria() {
        assertThrows(ParametroInvalidoException.class, () -> service.cambiarEstado(8L, EstadoSuscripcion.SUSPENDIDA, "  "));

        var r = service.cambiarEstado(8L, EstadoSuscripcion.SUSPENDIDA, "No pagó el plan");
        verify(suscripciones, org.mockito.Mockito.atLeastOnce()).bloquearPorEmpresa(8L);

        assertEquals(EstadoSuscripcion.SUSPENDIDA, r.empresa().estado());
        assertEquals("No pagó el plan", suscripcion.getMotivoEstado());
        verify(refresh).revocarDeEmpresa(eq(8L), any());
        verify(acceso).invalidar(8L);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_ESTADO), eq(8L), eq(true), anyString());
    }

    @Test
    void marcarMorosaNoCortaLasSesionesYReactivarNoPideMotivo() {
        service.cambiarEstado(8L, EstadoSuscripcion.MOROSA, "Debe 2 meses");
        verify(refresh, never()).revocarDeEmpresa(any(), any());

        var r = service.cambiarEstado(8L, EstadoSuscripcion.ACTIVA, null);
        assertEquals(EstadoSuscripcion.ACTIVA, r.empresa().estado());
        assertEquals(null, suscripcion.getMotivoEstado());
    }

    @Test
    void unaCancelacionEsFinalYNoSeVuelveAPrueba() {
        service.cambiarEstado(8L, EstadoSuscripcion.CANCELADA, "Cerró el negocio");

        assertEquals("TRANSICION_INVALIDA", codigo(() -> service.cambiarEstado(8L, EstadoSuscripcion.ACTIVA, null)));
        suscripcion.setEstado(EstadoSuscripcion.ACTIVA);
        assertEquals("TRANSICION_INVALIDA", codigo(() -> service.cambiarEstado(8L, EstadoSuscripcion.PRUEBA, null)));
    }

    @Test
    void reactivarAManoUnaEmpresaVencidaPideUnPagoOUnVencimiento() {
        suscripcion.setEstado(EstadoSuscripcion.SUSPENDIDA);
        suscripcion.setSuspensionAutomatica(true);
        suscripcion.setVenceEn(LocalDate.of(2026, 12, 10));

        assertEquals("SUSCRIPCION_VENCIDA", codigo(() -> service.cambiarEstado(8L, EstadoSuscripcion.ACTIVA, null)));
        assertEquals(EstadoSuscripcion.SUSPENDIDA, suscripcion.getEstado());
    }

    @Test
    void reactivarConVencimientoFuturoDejaActivaYSinMarcaAutomatica() {
        suscripcion.setEstado(EstadoSuscripcion.SUSPENDIDA);
        suscripcion.setSuspensionAutomatica(true);
        suscripcion.setVenceEn(LocalDate.of(2026, 12, 11));

        service.cambiarEstado(8L, EstadoSuscripcion.ACTIVA, null);

        assertEquals(EstadoSuscripcion.ACTIVA, suscripcion.getEstado());
        assertFalse(suscripcion.isSuspensionAutomatica());
    }

    @Test
    void suspenderAManoNoEsSuspensionAutomatica() {
        suscripcion.setSuspensionAutomatica(true);

        service.cambiarEstado(8L, EstadoSuscripcion.SUSPENDIDA, "Acuerdo");

        assertFalse(suscripcion.isSuspensionAutomatica());
    }

    // ----------------------------------------------------------------- apoyo

    private String codigo(Runnable accion) {
        return assertThrows(NegocioException.class, accion::run).getCodigo();
    }

    // ------------------------------------------------------------- spec 060: editar y ajustar prueba

    private static EmpresaCambiosRequests.EditarEmpresa edicion(String nit, String subdominio) {
        return new EmpresaCambiosRequests.EditarEmpresa("El Tornillo Norte", "Ferretería El Tornillo", nit,
                "info@tornillo.co", "3001234567", null, subdominio, "Calle 9 # 8-7");
    }

    /** Editar con el NIT de una empresa de otro grupo da 409; con el de una del mismo grupo pasa. */
    @Test
    void editarSoloRepiteElNitDentroDelGrupo() {
        empresa.setGrupoId(5L);
        Empresa fuera = new Empresa();
        fuera.setId(30L);
        fuera.setGrupoId(6L);
        Empresa hermana = new Empresa();
        hermana.setId(31L);
        hermana.setGrupoId(5L);
        when(empresas.findByNitIgnoreCase("900111222-3")).thenReturn(List.of(fuera));
        assertEquals("NIT_DUPLICADO", codigo(() -> service.editar(8L, edicion("900111222-3", null))));

        when(empresas.findByNitIgnoreCase("900111222-3")).thenReturn(List.of(hermana, empresa));
        assertEquals("900111222-3", service.editar(8L, edicion("900111222-3", null)).empresa().nit());
    }

    /** Una empresa que salió de su grupo conserva el NIT de sus antiguas sedes y se le puede editar otro campo. */
    @Test
    void editarEmpresaQueSalioDeSuGrupoConNitCompartidoNoValidaElNit() {
        empresa.setGrupoId(null);
        empresa.setNit("900111222-3");
        Empresa antigua = new Empresa();
        antigua.setId(30L);
        antigua.setGrupoId(5L);
        when(empresas.findByNitIgnoreCase("900111222-3")).thenReturn(List.of(antigua, empresa));
        assertEquals("900111222-3", service.editar(8L, edicion("900111222-3", null)).empresa().nit());
        // si cambia el NIT por uno que ya usa otra empresa fuera de su grupo, sí da 409
        when(empresas.findByNitIgnoreCase("900999888-1")).thenReturn(List.of(antigua));
        assertEquals("NIT_DUPLICADO", codigo(() -> service.editar(8L, edicion("900999888-1", null))));
    }

    /** El subdominio de otra empresa da 409; un reservado, 400. */
    @Test
    void editarRechazaSubdominioOcupadoOReservado() {
        when(empresas.existsBySubdominioAndIdNot("xyz", 8L)).thenReturn(true);
        assertEquals("SUBDOMINIO_DUPLICADO", codigo(() -> service.editar(8L, edicion("900456789-1", " XYZ "))));
        assertThrows(ParametroInvalidoException.class, () -> service.editar(8L, edicion("900456789-1", "api")));
    }

    /** La auditoría guarda solo los campos que cambiaron, con antes y después. */
    @Test
    void editarAuditaSoloLoQueCambio() {
        empresa.setNombreComercial("Ferretería El Tornillo");
        empresa.setCorreoEmpresa("info@tornillo.co");
        empresa.setTelefonoAdmin("3001234567");
        empresa.setDireccionPrincipal("Calle 9 # 8-7");
        service.editar(8L, edicion("900456789-1", "tornillo"));

        var detalle = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_EDITAR), eq(8L), eq(true), detalle.capture());
        assertEquals("nombreComercial: Ferretería El Tornillo -> El Tornillo Norte; subdominio: null -> tornillo",
                detalle.getValue());
        assertEquals("tornillo", empresa.getSubdominio());
        verify(empresas).saveAndFlush(empresa);
    }

    /** Fuera de PRUEBA no se ajusta; en PRUEBA Java recalcula el fin. */
    @Test
    void ajustarPruebaSoloEnPruebaYRecalculaElFin() {
        var req = new EmpresaCambiosRequests.AjustarPrueba(LocalDate.of(2026, 12, 10), 7);
        assertEquals("NO_ESTA_EN_PRUEBA", codigo(() -> service.ajustarPrueba(8L, req)));

        suscripcion.setEstado(EstadoSuscripcion.PRUEBA);
        var r = service.ajustarPrueba(8L, req);

        assertEquals(LocalDate.of(2026, 12, 17), r.empresa().venceEn());
        assertEquals(7, r.empresa().diasPrueba());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_PRUEBA), eq(8L), eq(true), anyString());
        assertThrows(ParametroInvalidoException.class, () -> service.ajustarPrueba(8L,
                new EmpresaCambiosRequests.AjustarPrueba(LocalDate.of(2027, 6, 1), 7)));
    }

    // ------------------------------------------------------------- spec 060: restablecer al administrador

    /** Con confirmación distinta responde 400 sin entrar a la empresa; con datos buenos delega y audita sin la clave. */
    @Test
    void restablecerAdminConfirmaDelegaYAuditaSinLaClave() {
        var mala = new EmpresaCambiosRequests.RestablecerAdmin("adm@x.com", "Clave#Nueva1234", "Clave#Nueva12345", true);
        assertEquals("CONFIRMACION_NO_COINCIDE", assertThrows(ParametroInvalidoException.class,
                () -> service.restablecerAdmin(8L, mala)).getCodigo());
        verify(usuariosService, never()).restablecerPorPlataforma(anyString(), anyString(), org.mockito.ArgumentMatchers.anyBoolean());

        service.restablecerAdmin(8L, new EmpresaCambiosRequests.RestablecerAdmin(" ADM@x.com", "Clave#Nueva1234",
                "Clave#Nueva1234", true));

        verify(usuariosService).restablecerPorPlataforma("adm@x.com", "Clave#Nueva1234", true);
        var detalle = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_ADMIN_CLAVE), eq(8L), eq(true), detalle.capture());
        assertEquals("admin=adm@x.com; mfaReiniciado=true", detalle.getValue());
        assertFalse(detalle.getValue().contains("Clave#"));
    }

    /** Si el servicio de usuarios falla (404, 409, clave débil) se audita el fallo y se relanza. */
    @Test
    void restablecerAdminAuditaElFalloYRelanza() {
        org.mockito.Mockito.doThrow(new NoEncontradoException("Administrador", "otro@x.com")).when(usuariosService)
                .restablecerPorPlataforma(anyString(), anyString(), org.mockito.ArgumentMatchers.anyBoolean());

        assertThrows(NoEncontradoException.class, () -> service.restablecerAdmin(8L,
                new EmpresaCambiosRequests.RestablecerAdmin("otro@x.com", "Clave#Nueva1234", "Clave#Nueva1234", false)));

        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_ADMIN_CLAVE), eq(8L), eq(false), anyString());
        assertThrows(NoEncontradoException.class, () -> service.restablecerAdmin(99L,
                new EmpresaCambiosRequests.RestablecerAdmin("otro@x.com", "Clave#Nueva1234", "Clave#Nueva1234", false)));
    }

    // ------------------------------------------------------------- spec 060: alta con datos nuevos

    /** Alta con todos los datos de la spec 060; los parámetros son lo que cada prueba necesita variar. */
    private static EmpresaCrearRequest completa(String nit, String subdominio, EstadoSuscripcion estado,
            LocalDate inicio, Integer dias, String correoConfirmacion, String claveConfirmacion) {
        return new EmpresaCrearRequest("Ferrecentro S.A.S.", "Ferrecentro", nit, "info@ferrecentro.co", "Calle 1 # 2-3",
                subdominio, null, null, "BASICO", estado, "Laura Gómez", "3001234567", "laura@ferrecentro.co",
                correoConfirmacion, "Clave12345", claveConfirmacion, inicio, dias, null);
    }

    /** Alta en PRUEBA sin inicio ni días: hoy (reloj fijo) y 15 días; el subdominio se guarda en minúsculas. */
    @Test
    void altaEnPruebaSinFechasUsaHoyY15DiasYNormalizaElSubdominio() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), any(), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(completa("901223114-5", " FerreXYZ ", EstadoSuscripcion.PRUEBA, null, null,
                "LAURA@ferrecentro.co", "Clave12345"));

        verify(alta).crearEmpresa(any(), any(), eq(basico), eq(EstadoSuscripcion.PRUEBA), eq("ferrexyz"),
                eq(LocalDate.of(2026, 12, 10)), eq(15));
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.EMPRESA_CREAR), eq(9L), eq(true),
                org.mockito.ArgumentMatchers.contains("diasPrueba=15"));
    }

    /** Alta ACTIVA: sin días de prueba (y por tanto sin vencimiento); respeta un inicio escrito. */
    @Test
    void altaActivaNoLlevaDiasDePrueba() {
        Empresa nueva = nuevaEmpresa();
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        when(alta.crearEmpresa(any(), any(), eq(basico), any(), any(), any(), any())).thenReturn(nueva);

        service.crear(completa("901223114-5", null, EstadoSuscripcion.ACTIVA, LocalDate.of(2026, 12, 1), 30,
                "laura@ferrecentro.co", "Clave12345"));

        verify(alta).crearEmpresa(any(), any(), eq(basico), eq(EstadoSuscripcion.ACTIVA), isNull(),
                eq(LocalDate.of(2026, 12, 1)), isNull());
    }

    /** Correo o clave de confirmación distintos: 400 y no se crea nada. */
    @Test
    void conConfirmacionDistintaSeRechazaSinCrearNada() {
        var correo = assertThrows(ParametroInvalidoException.class, () -> service.crear(completa("901223114-5", null,
                null, null, null, "otro@ferrecentro.co", "Clave12345")));
        assertEquals("CONFIRMACION_NO_COINCIDE", correo.getCodigo());
        var clave = assertThrows(ParametroInvalidoException.class, () -> service.crear(completa("901223114-5", null,
                null, null, null, "laura@ferrecentro.co", "Clave12346")));
        assertEquals("CONFIRMACION_NO_COINCIDE", clave.getCodigo());
        verify(alta, never()).crearEmpresa(any(), any(), any(), any(), any(), any(), any());
    }

    /** Subdominio ocupado: 409; reservado o con inicio fuera de rango: 400; nada se crea. */
    @Test
    void subdominioOcupadoReservadoOInicioFueraDeRangoSeRechazan() {
        when(empresas.existsBySubdominio("ferrexyz")).thenReturn(true);
        assertEquals("SUBDOMINIO_DUPLICADO", codigo(() -> service.crear(completa("901223114-5", "FerreXYZ", null, null,
                null, "laura@ferrecentro.co", "Clave12345"))));
        assertEquals("SUBDOMINIO_RESERVADO", assertThrows(ParametroInvalidoException.class,
                () -> service.crear(completa("901223114-5", "www", null, null, null, "laura@ferrecentro.co",
                        "Clave12345"))).getCodigo());
        assertEquals("INICIO_FUERA_DE_RANGO", assertThrows(ParametroInvalidoException.class,
                () -> service.crear(completa("901223114-5", null, null, LocalDate.of(2027, 3, 11), null,
                        "laura@ferrecentro.co", "Clave12345"))).getCodigo());
        verify(alta, never()).crearEmpresa(any(), any(), any(), any(), any(), any(), any());
    }

    /** El NIT repetido pasa solo con {@code NitCompartido} que cubra a quien lo usa; el alta normal da 409. */
    @Test
    void elNitRepetidoSoloPasaDentroDelGrupoOConLaEmpresaDeOrigen() {
        Empresa origen = new Empresa();
        origen.setId(8L);
        origen.setGrupoId(null);
        Empresa hermana = new Empresa();
        hermana.setId(20L);
        hermana.setGrupoId(5L);
        when(empresas.findByNitIgnoreCase("901223114-5")).thenReturn(List.of(origen));
        when(empresas.idPorCodigoPublico(anyString())).thenReturn(Optional.empty());
        Empresa nueva = nuevaEmpresa();
        when(alta.crearEmpresa(any(), any(), eq(basico), any(), any(), any(), any())).thenReturn(nueva);
        var req = completa("901223114-5", null, null, null, null, "laura@ferrecentro.co", "Clave12345");

        assertEquals("NIT_DUPLICADO", codigo(() -> service.crear(req)));
        assertEquals("NIT_DUPLICADO", codigo(() -> service.crearSede(req,
                new EmpresaPlataformaService.NitCompartido(5L, 99L))));
        service.crearSede(req, new EmpresaPlataformaService.NitCompartido(null, 8L));
        when(empresas.findByNitIgnoreCase("901223114-5")).thenReturn(List.of(origen, hermana));
        service.crearSede(req, new EmpresaPlataformaService.NitCompartido(5L, 8L));
        verify(alta, org.mockito.Mockito.times(2)).crearEmpresa(any(), any(), any(), any(), any(), any(), any());
    }

    private static EmpresaCrearRequest conModulos(String plan, List<String> habilitados) {
        return new EmpresaCrearRequest("Ferrecentro S.A.S.", "901223114-5", null, plan, null, "Laura Gómez",
                "Laura@Ferrecentro.co", "Clave12345", habilitados);
    }

    private static EmpresaCrearRequest solicitud(String nit, String codigo, String plan, EstadoSuscripcion estado) {
        return new EmpresaCrearRequest("Ferrecentro S.A.S.", nit, codigo, plan, estado, "Laura Gómez",
                "Laura@Ferrecentro.co", "Clave12345");
    }

    private static Plan plan(Long id, String codigo, String... modulos) {
        Plan p = new Plan();
        p.setId(id);
        p.setCodigo(codigo);
        p.setNombre(codigo);
        p.getModulos().addAll(Set.of(modulos));
        return p;
    }

    private static Modulo modulo(String codigo) {
        Modulo m = mock(Modulo.class);
        when(m.getCodigo()).thenReturn(codigo);
        when(m.getNombre()).thenReturn(codigo);
        return m;
    }

    private static EmpresaModulo excepcion(String modulo, boolean habilitado) {
        EmpresaModulo e = new EmpresaModulo();
        e.setEmpresaId(8L);
        e.setModuloCodigo(modulo);
        e.setHabilitado(habilitado);
        return e;
    }
}
