package com.proyecto.supply_core.grupo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupoEmpresa;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.grupo.service.DuenoVinculos.SedeDeDueno;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.service.TotpService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.service.RecuperacionPasswordService;
import com.proyecto.supply_core.usuario.dto.CambioPasswordRequest;

/** Clave, segundo factor y recuperación de la cuenta del dueño (spec 065). */
class DuenoCuentaServiceTest {

    private final DuenoVinculos vinculos = mock(DuenoVinculos.class);
    private final UsuarioGrupoRepository cuentas = mock(UsuarioGrupoRepository.class);
    private final UsuarioGrupoEmpresaRepository enlaces = mock(UsuarioGrupoEmpresaRepository.class);
    private final GrupoEmpresaRepository grupos = mock(GrupoEmpresaRepository.class);
    private final GrupoVinculoService vinculoService = mock(GrupoVinculoService.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final TotpService totp = mock(TotpService.class);
    private final RecuperacionPasswordService recuperacion = mock(RecuperacionPasswordService.class);
    private final DuenoCuentaService service = new DuenoCuentaService(vinculos, cuentas, enlaces, grupos, vinculoService,
            encoder, auditoria, totp, recuperacion);

    private UsuarioGrupo cuenta;

    @BeforeEach
    void setUp() {
        cuenta = new UsuarioGrupo();
        cuenta.setId(7L);
        cuenta.setGrupoId(2L);
        cuenta.setNombre("Dora");
        cuenta.setCorreo("dueno@x.com");
        cuenta.setHashPassword(encoder.encode("ClaveVieja1234"));
        cuenta.setVersionSesion(3);
        cuenta.setIntentosFallidos(2);
        when(cuentas.findById(7L)).thenReturn(Optional.of(cuenta));
        when(cuentas.save(any())).thenAnswer(i -> i.getArgument(0));
        when(vinculos.cuentaDe(100L, 10L)).thenReturn(Optional.of(7L));
        UsuarioGrupoEmpresa v1 = new UsuarioGrupoEmpresa(7L, 10L, 100L);
        UsuarioGrupoEmpresa v2 = new UsuarioGrupoEmpresa(7L, 20L, 200L);
        when(enlaces.findByUsuarioGrupoId(7L)).thenReturn(List.of(v1, v2));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(100L, "dueno@x.com", "Dora", Set.of("ADMIN_SISTEMA"), null, 10L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        EmpresaContexto.fijar(10L);
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
        EmpresaContexto.limpiar();
    }

    // ------------------------------------------------------------------ clave propia

    @Test
    void cambiarLaClaveGuardaElHashSubeLaVersionYCortaLasSesionesDeTodasLasSedes() {
        service.cambiarClavePropia(new CambioPasswordRequest("ClaveVieja1234", "ClaveNueva5678!"));

        assertTrue(encoder.matches("ClaveNueva5678!", cuenta.getHashPassword()));
        assertEquals(4, cuenta.getVersionSesion());
        assertEquals(0, cuenta.getIntentosFallidos());
        verify(vinculoService).cortarSesiones(7L, 10L);
        verify(vinculoService).cortarSesiones(7L, 20L);
        verify(auditoria).exito(eq(AccionAuditoria.PASSWORD_CAMBIAR), eq(EntidadAuditada.USUARIO), eq(100L),
                org.mockito.ArgumentMatchers.argThat(d -> !d.contains("Clave")));
    }

    @Test
    void cambiarLaClaveConLaActualIncorrectaDa409YNoCambiaNada() {
        NegocioException ex = assertThrows(NegocioException.class,
                () -> service.cambiarClavePropia(new CambioPasswordRequest("Otra123456789", "ClaveNueva5678!")));

        assertEquals("PASSWORD_ACTUAL", ex.getCodigo());
        assertEquals(3, cuenta.getVersionSesion());
        verify(cuentas, never()).save(any());
        verify(vinculoService, never()).cortarSesiones(anyLong(), anyLong());
    }

    @Test
    void cambiarLaClaveAlaMismaDa409() {
        NegocioException ex = assertThrows(NegocioException.class,
                () -> service.cambiarClavePropia(new CambioPasswordRequest("ClaveVieja1234", "ClaveVieja1234")));

        assertEquals("PASSWORD_REPETIDA", ex.getCodigo());
    }

    @Test
    void laClaveNuevaDebeSerFuerteDeDoceOMas() {
        assertThrows(ParametroInvalidoException.class,
                () -> service.cambiarClavePropia(new CambioPasswordRequest("ClaveVieja1234", "Corta123")));

        verify(cuentas, never()).save(any());
    }

    @Test
    void sinVinculoAUnaCuentaNoHayClavePropiaDeDueno() {
        when(vinculos.cuentaDe(100L, 10L)).thenReturn(Optional.empty());

        assertFalse(service.esDueno());
        assertThrows(NoEncontradoException.class,
                () -> service.cambiarClavePropia(new CambioPasswordRequest("ClaveVieja1234", "ClaveNueva5678!")));
    }

    @Test
    void fijarClaveLevantaElBloqueoYCortaLasSesiones() {
        cuenta.setBloqueadoHasta(java.time.LocalDateTime.now().plusMinutes(5));

        service.fijarClave(7L, "ClaveNueva5678!");

        assertTrue(encoder.matches("ClaveNueva5678!", cuenta.getHashPassword()));
        assertNull(cuenta.getBloqueadoHasta());
        verify(vinculoService).cortarSesiones(7L, 10L);
        verify(vinculoService).cortarSesiones(7L, 20L);
    }

    // ------------------------------------------------------------------ segundo factor

    @Test
    void configurarMfaCreaElSecretoUnaVezYLoReusa() {
        when(totp.nuevoSecreto()).thenReturn("SECRETO");
        when(totp.uri("dueno@x.com", "SECRETO")).thenReturn("otpauth://x");

        assertEquals("SECRETO", service.configurarMfa().secretoMfa());
        assertEquals("SECRETO", service.configurarMfa().secretoMfa());
        verify(totp, org.mockito.Mockito.times(1)).nuevoSecreto();
    }

    @Test
    void configurarMfaYaActivoDa409() {
        cuenta.setMfaActivo(true);

        assertEquals("MFA_YA_ACTIVO", assertThrows(NegocioException.class, service::configurarMfa).getCodigo());
    }

    @Test
    void activarMfaSinConfigurarDa409() {
        assertEquals("MFA_SIN_CONFIGURAR",
                assertThrows(NegocioException.class, () -> service.activarMfa("123456")).getCodigo());
    }

    @Test
    void activarMfaConCodigoMaloDa409YConCodigoBuenoActiva() {
        cuenta.setMfaSecreto("SECRETO");
        when(totp.verificar(eq("SECRETO"), eq("000000"), any(), any(Instant.class))).thenReturn(OptionalLong.empty());
        when(totp.verificar(eq("SECRETO"), eq("123456"), any(), any(Instant.class))).thenReturn(OptionalLong.of(55L));

        assertEquals("CODIGO_MFA_INVALIDO",
                assertThrows(NegocioException.class, () -> service.activarMfa("000000")).getCodigo());
        assertFalse(cuenta.isMfaActivo());

        service.activarMfa("123456");

        assertTrue(cuenta.isMfaActivo());
        assertEquals(55L, cuenta.getMfaUltimoPaso());
        verify(auditoria).exito(eq(AccionAuditoria.MFA_ACTIVAR), eq(EntidadAuditada.USUARIO), eq(100L), anyString());
    }

    // ------------------------------------------------------------------ recuperación

    @Test
    void solicitarRecuperacionUsaLaPrimeraSedeConVinculoYElCorreoDeLaCuenta() {
        GrupoEmpresa grupo = new GrupoEmpresa();
        grupo.setActivo(true);
        when(cuentas.findByCorreoIgnoreCase("dueno@x.com")).thenReturn(Optional.of(cuenta));
        when(grupos.findById(2L)).thenReturn(Optional.of(grupo));
        when(vinculos.sedes(7L)).thenReturn(List.of(
                new SedeDeDueno(10L, 100L, "Norte", EstadoSuscripcion.SUSPENDIDA),
                new SedeDeDueno(20L, 200L, "Sur", EstadoSuscripcion.ACTIVA)));

        service.solicitarRecuperacion(" dueno@x.com ");

        verify(recuperacion).solicitarParaDueno(100L, "dueno@x.com", "Dora");
    }

    @Test
    void solicitarRecuperacionNoHaceNadaConCorreoDesconocidoCuentaInactivaOGrupoInactivo() {
        when(cuentas.findByCorreoIgnoreCase("nadie@x.com")).thenReturn(Optional.empty());
        service.solicitarRecuperacion("nadie@x.com");

        cuenta.setActivo(false);
        when(cuentas.findByCorreoIgnoreCase("dueno@x.com")).thenReturn(Optional.of(cuenta));
        service.solicitarRecuperacion("dueno@x.com");

        cuenta.setActivo(true);
        GrupoEmpresa inactivo = new GrupoEmpresa();
        inactivo.setActivo(false);
        when(grupos.findById(2L)).thenReturn(Optional.of(inactivo));
        service.solicitarRecuperacion("dueno@x.com");

        verify(recuperacion, never()).solicitarParaDueno(anyLong(), anyString(), anyString());
    }
}
