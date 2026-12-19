package com.proyecto.supply_core.grupo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NoAutenticadoException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.DuenoVinculos.SedeDeDueno;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.dto.ElegirSedeRequest;
import com.proyecto.supply_core.security.dto.LoginResponse;
import com.proyecto.supply_core.security.jwt.JwtProperties;
import com.proyecto.supply_core.security.jwt.JwtUtil;
import com.proyecto.supply_core.security.service.AuthService;

/** Entrar, elegir y cambiar de sede de un dueño (spec 065). */
class DuenoSedesServiceTest {

    private final DuenoVinculos vinculos = mock(DuenoVinculos.class);
    private final UsuarioGrupoRepository cuentas = mock(UsuarioGrupoRepository.class);
    private final GrupoEmpresaRepository grupos = mock(GrupoEmpresaRepository.class);
    private final JwtUtil jwt = new JwtUtil(new JwtProperties("clave-de-prueba-de-al-menos-32-caracteres!!", 15));
    private final AuthService auth = mock(AuthService.class);
    private final DuenoSedesService service = new DuenoSedesService(vinculos, cuentas, grupos, jwt, auth);

    private UsuarioGrupo cuenta;
    private GrupoEmpresa grupo;
    private final SedeDeDueno sede10 = new SedeDeDueno(10L, 100L, "Sede Norte", EstadoSuscripcion.ACTIVA);
    private final SedeDeDueno sede20 = new SedeDeDueno(20L, 200L, "Sede Sur", EstadoSuscripcion.MOROSA);
    private final LoginResponse sesion10 = new LoginResponse("jwt10", "Bearer", 900, null, "ref10");
    private final LoginResponse sesion20 = new LoginResponse("jwt20", "Bearer", 900, null, "ref20");

    @BeforeEach
    void setUp() {
        cuenta = new UsuarioGrupo();
        cuenta.setId(7L);
        cuenta.setGrupoId(2L);
        cuenta.setVersionSesion(3);
        grupo = new GrupoEmpresa();
        grupo.setId(2L);
        when(cuentas.findById(7L)).thenReturn(Optional.of(cuenta));
        when(grupos.findById(2L)).thenReturn(Optional.of(grupo));
        when(vinculos.sedes(7L)).thenReturn(List.of(sede10, sede20));
        when(auth.iniciarSesionDeGrupo(100L, 7L)).thenAnswer(i -> {
            assertEquals(10L, EmpresaContexto.requerida()); // abre la sesión dentro de la empresa de la sede
            return sesion10;
        });
        when(auth.iniciarSesionDeGrupo(200L, 7L)).thenAnswer(i -> {
            assertEquals(20L, EmpresaContexto.requerida());
            return sesion20;
        });
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
        EmpresaContexto.limpiar();
    }

    /** Simula la petición de un usuario de la sede {@code empresa} (la que fijaría el filtro). */
    private void sesion(Long usuarioId, Long empresa) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(usuarioId, "dueno@x.com", "Dueño", Set.of("ADMIN_SISTEMA"), null, empresa));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        EmpresaContexto.fijar(empresa);
    }

    // ------------------------------------------------------------------ abrir

    @Test
    void conUnaSolaSedeEntraDirectoDentroDeSuEmpresa() {
        when(vinculos.sedes(7L)).thenReturn(List.of(sede10));

        LoginResponse r = service.abrir(7L);

        assertSame(sesion10, r);
        assertNull(r.eleccionSede());
    }

    @Test
    void conVariasSedesDaElComprobanteYLaListaSinAbrirSesion() {
        LoginResponse r = service.abrir(7L);

        assertNull(r.token());
        assertNotNull(r.eleccionSede());
        assertEquals(2, r.eleccionSede().sedes().size());
        assertEquals("Sede Norte", r.eleccionSede().sedes().get(0).nombreComercial());
        assertEquals("MOROSA", r.eleccionSede().sedes().get(1).estado());
        assertEquals(7L, jwt.validarEleccionSede(r.eleccionSede().comprobante()).usuarioGrupoId());
        assertEquals(3, jwt.validarEleccionSede(r.eleccionSede().comprobante()).versionSesion());
        verify(auth, never()).iniciarSesionDeGrupo(anyLong(), anyLong());
    }

    @Test
    void lasSedesSuspendidasNoCuentanYSiNingunaDejaEntrarEsUn403() {
        when(vinculos.sedes(7L)).thenReturn(List.of(sede10, new SedeDeDueno(30L, 300L, "Cerrada", EstadoSuscripcion.SUSPENDIDA)));
        assertSame(sesion10, service.abrir(7L)); // queda una sola: entra directo

        when(vinculos.sedes(7L)).thenReturn(List.of(new SedeDeDueno(30L, 300L, "Cerrada", EstadoSuscripcion.CANCELADA),
                new SedeDeDueno(31L, 301L, "Sin plan", null)));
        AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () -> service.abrir(7L));
        assertEquals("SUSCRIPCION_SUSPENDIDA", ex.getCodigo());
    }

    // ------------------------------------------------------------------ elegir

    @Test
    void elegirConUnComprobanteBuenoAbreLaSedeEscogida() {
        String comprobante = jwt.generarEleccionSede(7L, 3);

        assertSame(sesion20, service.elegir(new ElegirSedeRequest(comprobante, 20L)));
    }

    @Test
    void elegirConComprobanteAlteradoOUnaSesionEsUn401() {
        String comprobante = jwt.generarEleccionSede(7L, 3);

        assertThrows(NoAutenticadoException.class, () -> service.elegir(new ElegirSedeRequest(comprobante + "x", 10L)));
        assertThrows(NoAutenticadoException.class, () -> service.elegir(new ElegirSedeRequest(jwt.generar(
                new UsuarioAutenticado(100L, "a@x.com", "A", Set.of("ADMIN_SISTEMA"), null, 10L)), 10L)));
    }

    @Test
    void elegirConOtraVersionDeSesionOCuentaInactivaOGrupoInactivoEsUn401() {
        String comprobante = jwt.generarEleccionSede(7L, 2); // la cuenta ya va por la 3: cambió su clave

        assertThrows(NoAutenticadoException.class, () -> service.elegir(new ElegirSedeRequest(comprobante, 10L)));

        String bueno = jwt.generarEleccionSede(7L, 3);
        cuenta.setActivo(false);
        assertThrows(NoAutenticadoException.class, () -> service.elegir(new ElegirSedeRequest(bueno, 10L)));
        cuenta.setActivo(true);
        grupo.setActivo(false);
        assertThrows(NoAutenticadoException.class, () -> service.elegir(new ElegirSedeRequest(bueno, 10L)));
        verify(auth, never()).iniciarSesionDeGrupo(anyLong(), anyLong());
    }

    @Test
    void elegirUnaSedeAjenaOSuspendidaEsUn404() {
        String comprobante = jwt.generarEleccionSede(7L, 3);
        when(vinculos.sedes(7L)).thenReturn(List.of(sede10, sede20, new SedeDeDueno(30L, 300L, "Cerrada", EstadoSuscripcion.SUSPENDIDA)));

        assertThrows(NoEncontradoException.class, () -> service.elegir(new ElegirSedeRequest(comprobante, 99L))); // de otro grupo
        assertThrows(NoEncontradoException.class, () -> service.elegir(new ElegirSedeRequest(comprobante, 30L))); // suspendida
        verify(auth, never()).iniciarSesionDeGrupo(anyLong(), anyLong());
    }

    // ------------------------------------------------------------------ misSedes y cambiar

    @Test
    void misSedesDevuelveLasEntrablesDeLaCuentaDeLaSesion() {
        sesion(100L, 10L);
        when(vinculos.cuentaDe(100L, 10L)).thenReturn(Optional.of(7L));

        var sedes = service.misSedes();

        assertEquals(List.of(10L, 20L), sedes.stream().map(s -> s.id()).toList());
    }

    @Test
    void unUsuarioSinVinculoEsUn404EnMisSedesYEnCambiar() {
        sesion(55L, 10L);
        when(vinculos.cuentaDe(55L, 10L)).thenReturn(Optional.empty());

        assertThrows(NoEncontradoException.class, service::misSedes);
        assertThrows(NoEncontradoException.class, () -> service.cambiar(20L, "ref"));
        verify(auth, never()).iniciarSesionDeGrupo(anyLong(), anyLong());
    }

    @Test
    void conLaCuentaOElGrupoInactivosEsUn404() {
        sesion(100L, 10L);
        when(vinculos.cuentaDe(100L, 10L)).thenReturn(Optional.of(7L));
        cuenta.setActivo(false);
        assertThrows(NoEncontradoException.class, service::misSedes);

        cuenta.setActivo(true);
        grupo.setActivo(false);
        assertThrows(NoEncontradoException.class, () -> service.cambiar(20L, "ref"));
    }

    @Test
    void cambiarAUnaSedeAjenaSuspendidaOLaMismaEsUn404() {
        sesion(100L, 10L);
        when(vinculos.cuentaDe(100L, 10L)).thenReturn(Optional.of(7L));
        when(vinculos.sedes(7L)).thenReturn(List.of(sede10, sede20, new SedeDeDueno(30L, 300L, "Cerrada", EstadoSuscripcion.SUSPENDIDA)));

        assertThrows(NoEncontradoException.class, () -> service.cambiar(99L, "ref")); // de otro grupo
        assertThrows(NoEncontradoException.class, () -> service.cambiar(30L, "ref")); // suspendida
        assertThrows(NoEncontradoException.class, () -> service.cambiar(10L, "ref")); // la actual
        verify(auth, never()).iniciarSesionDeGrupo(anyLong(), anyLong());
        verify(auth, never()).cerrarSesion(org.mockito.ArgumentMatchers.anyString(), anyLong());
    }

    @Test
    void cambiarAbreLaSedeNuevaYDespuesCierraElRefreshAnterior() {
        sesion(100L, 10L);
        when(vinculos.cuentaDe(100L, 10L)).thenReturn(Optional.of(7L));

        LoginResponse r = service.cambiar(20L, "ref-anterior");

        assertSame(sesion20, r);
        InOrder orden = inOrder(auth);
        orden.verify(auth).iniciarSesionDeGrupo(200L, 7L);
        orden.verify(auth).cerrarSesion("ref-anterior", 100L);
        assertEquals(10L, EmpresaContexto.requerida()); // el contexto vuelve a la sede de la sesión
    }

    @Test
    void siLaSedeNuevaFallaLaSesionActualNoSeCierra() {
        sesion(100L, 10L);
        when(vinculos.cuentaDe(100L, 10L)).thenReturn(Optional.of(7L));
        org.mockito.Mockito.doThrow(new AccesoDenegadoException("SUSCRIPCION_SUSPENDIDA", "x")).when(auth)
                .iniciarSesionDeGrupo(200L, 7L);

        assertThrows(AccesoDenegadoException.class, () -> service.cambiar(20L, "ref-anterior"));
        verify(auth, never()).cerrarSesion(org.mockito.ArgumentMatchers.anyString(), anyLong());
    }
}
