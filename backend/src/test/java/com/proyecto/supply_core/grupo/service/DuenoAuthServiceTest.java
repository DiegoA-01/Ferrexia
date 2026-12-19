package com.proyecto.supply_core.grupo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.proyecto.supply_core.common.exception.NoAutenticadoException;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.service.PlataformaAuditoriaService;
import com.proyecto.supply_core.plataforma.service.TotpService;
import com.proyecto.supply_core.security.dto.LoginRequest;
import com.proyecto.supply_core.security.jwt.JwtProperties;
import com.proyecto.supply_core.security.jwt.JwtUtil;
import com.proyecto.supply_core.security.jwt.SesionProperties;

/** Ingreso de la cuenta de dueño por el login de siempre (spec 065, D68). */
class DuenoAuthServiceTest {

    private final PasswordEncoder encoder = spy(new BCryptPasswordEncoder(4)); // costo bajo: prueba rápida
    private final UsuarioGrupoRepository repo = mock(UsuarioGrupoRepository.class);
    private final GrupoEmpresaRepository grupos = mock(GrupoEmpresaRepository.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final TotpService totp = new TotpService();
    private final JwtUtil jwt = new JwtUtil(new JwtProperties("clave-de-prueba-de-al-menos-32-caracteres!!", 15));
    private DuenoAuthService service;
    private UsuarioGrupo dueno;
    private GrupoEmpresa grupo;

    @BeforeEach
    void setUp() {
        service = nuevo(true);
        grupo = new GrupoEmpresa();
        grupo.setId(2L);
        grupo.setNombre("Ferrecentro");
        dueno = new UsuarioGrupo();
        dueno.setId(7L);
        dueno.setGrupoId(2L);
        dueno.setCorreo("dueno@grupo.com");
        dueno.setNombre("Dueño");
        dueno.setVersionSesion(3);
        dueno.setHashPassword(encoder.encode("ClaveSegura1234"));
        when(repo.findByCorreoIgnoreCase("dueno@grupo.com")).thenReturn(Optional.of(dueno));
        when(repo.findById(7L)).thenReturn(Optional.of(dueno));
        when(grupos.findById(2L)).thenReturn(Optional.of(grupo));
        org.mockito.Mockito.clearInvocations(encoder);
    }

    private DuenoAuthService nuevo(boolean mfaObligatorio) {
        return new DuenoAuthService(repo, grupos, encoder, jwt, totp, auditoria, new SesionProperties(7, 3, 15, 20),
                mfaObligatorio);
    }

    @Test
    void conElMfaObligatorioLaPrimeraVezEntregaElSecretoYUnDesafioDeDueno() {
        var r = service.login(new LoginRequest(" DUENO@grupo.com ", "ClaveSegura1234"));

        assertNull(r.usuarioGrupoId());
        var d = r.desafio();
        assertFalse(d.mfaConfigurado());
        assertNotNull(d.secretoMfa());
        assertEquals(dueno.getMfaSecreto(), d.secretoMfa());
        assertNotNull(d.otpauthUri());
        assertEquals(7L, jwt.validarDesafioMfaGrupo(d.desafioMfa()));
        verify(auditoria).registrar(isNull(), eq(AccionPlataforma.GRUPO_LOGIN), isNull(), eq(true), anyString());
    }

    @Test
    void conElMfaYaConfiguradoNoVuelveARevelarElSecreto() {
        dueno.setMfaSecreto(totp.nuevoSecreto());
        dueno.setMfaActivo(true);

        var d = service.login(new LoginRequest("dueno@grupo.com", "ClaveSegura1234")).desafio();

        assertTrue(d.mfaConfigurado());
        assertNull(d.secretoMfa());
        assertNull(d.otpauthUri());
    }

    @Test
    void conElMfaVoluntarioYSinActivarEntraDirectoYLimpiaLosIntentos() {
        service = nuevo(false);
        dueno.setIntentosFallidos(2);

        var r = service.login(new LoginRequest("dueno@grupo.com", "ClaveSegura1234"));

        assertEquals(7L, r.usuarioGrupoId());
        assertNull(r.desafio());
        assertEquals(0, dueno.getIntentosFallidos());
        assertNotNull(dueno.getUltimoAcceso());
        assertNull(dueno.getMfaSecreto());
    }

    @Test
    void conElMfaVoluntarioPeroYaActivoPideElCodigo() {
        service = nuevo(false);
        dueno.setMfaSecreto(totp.nuevoSecreto());
        dueno.setMfaActivo(true);

        var r = service.login(new LoginRequest("dueno@grupo.com", "ClaveSegura1234"));

        assertNull(r.usuarioGrupoId());
        assertTrue(r.desafio().mfaConfigurado());
    }

    @Test
    void claveMalaCorreoInexistenteBloqueoCuentaOGrupoInactivoRespondenIgualYHacenUnSoloBcrypt() {
        var malaClave = assertThrows(NoAutenticadoException.class,
                () -> service.login(new LoginRequest("dueno@grupo.com", "otra")));
        var sinCorreo = assertThrows(NoAutenticadoException.class,
                () -> service.login(new LoginRequest("nadie@grupo.com", "ClaveSegura1234")));
        dueno.setBloqueadoHasta(LocalDateTime.now().plusMinutes(5));
        var bloqueada = assertThrows(NoAutenticadoException.class,
                () -> service.login(new LoginRequest("dueno@grupo.com", "ClaveSegura1234")));
        dueno.setBloqueadoHasta(null);
        grupo.setActivo(false);
        var grupoInactivo = assertThrows(NoAutenticadoException.class,
                () -> service.login(new LoginRequest("dueno@grupo.com", "ClaveSegura1234")));
        grupo.setActivo(true);
        dueno.setActivo(false);
        var inactiva = assertThrows(NoAutenticadoException.class,
                () -> service.login(new LoginRequest("dueno@grupo.com", "ClaveSegura1234")));

        assertEquals(DuenoAuthService.CREDENCIALES_INVALIDAS, malaClave.getMessage());
        assertEquals("Credenciales inválidas", malaClave.getMessage());
        assertEquals(malaClave.getMessage(), sinCorreo.getMessage());
        assertEquals(malaClave.getMessage(), bloqueada.getMessage());
        assertEquals(malaClave.getMessage(), grupoInactivo.getMessage());
        assertEquals(malaClave.getMessage(), inactiva.getMessage());
        verify(encoder, times(5)).matches(anyString(), anyString()); // exactamente uno por intento
    }

    @Test
    void tresClavesMalasBloqueanLaCuentaAunqueLaSiguienteSeaCorrecta() {
        for (int i = 0; i < 3; i++) {
            assertThrows(NoAutenticadoException.class, () -> service.login(new LoginRequest("dueno@grupo.com", "mala")));
        }
        assertTrue(dueno.getBloqueadoHasta().isAfter(LocalDateTime.now()));

        var ex = assertThrows(NoAutenticadoException.class,
                () -> service.login(new LoginRequest("dueno@grupo.com", "ClaveSegura1234")));
        assertEquals(DuenoAuthService.CREDENCIALES_INVALIDAS, ex.getMessage());
    }

    @Test
    void conElCodigoCorrectoDevuelveLaCuentaYConfirmaElMfa() {
        dueno.setMfaSecreto(totp.nuevoSecreto());
        String desafio = jwt.generarDesafioMfaGrupo(7L);
        String codigo = totp.codigo(dueno.getMfaSecreto(), totp.paso(Instant.now()));

        Long cuenta = service.verificarMfa(desafio, codigo);

        assertEquals(7L, cuenta);
        assertTrue(dueno.isMfaActivo());
        assertNotNull(dueno.getMfaUltimoPaso());
        assertNotNull(dueno.getUltimoAcceso());
    }

    @Test
    void unCodigoNoSeAceptaDosVecesNiUnoIncorrecto() {
        dueno.setMfaSecreto(totp.nuevoSecreto());
        String desafio = jwt.generarDesafioMfaGrupo(7L);
        String codigo = totp.codigo(dueno.getMfaSecreto(), totp.paso(Instant.now()));
        service.verificarMfa(desafio, codigo);

        assertThrows(NoAutenticadoException.class, () -> service.verificarMfa(desafio, codigo));
        assertThrows(NoAutenticadoException.class, () -> service.verificarMfa(desafio, "000000"));
        assertEquals(2, dueno.getIntentosFallidos());
    }

    @Test
    void unDesafioQueNoEsDeDuenoNoSirve() {
        dueno.setMfaSecreto(totp.nuevoSecreto());
        String codigo = totp.codigo(dueno.getMfaSecreto(), totp.paso(Instant.now()));

        assertThrows(NoAutenticadoException.class, () -> service.verificarMfa(jwt.generarDesafioMfa(7L), codigo));
        assertThrows(NoAutenticadoException.class, () -> service.verificarMfa(jwt.generarDesafioMfaEmpresa(7L, 1L), codigo));
        assertThrows(NoAutenticadoException.class, () -> service.verificarMfa(jwt.generarEleccionSede(7L, 3), codigo));
    }

    @Test
    void conElGrupoOLaCuentaDesactivadosElCodigoNoDaCuenta() {
        dueno.setMfaSecreto(totp.nuevoSecreto());
        String desafio = jwt.generarDesafioMfaGrupo(7L);
        String codigo = totp.codigo(dueno.getMfaSecreto(), totp.paso(Instant.now()));
        grupo.setActivo(false);

        assertThrows(NoAutenticadoException.class, () -> service.verificarMfa(desafio, codigo));
        grupo.setActivo(true);
        dueno.setActivo(false);
        assertThrows(NoAutenticadoException.class, () -> service.verificarMfa(desafio, codigo));
        verify(auditoria, times(2)).registrar(isNull(), eq(AccionPlataforma.GRUPO_MFA), isNull(), eq(false), anyString());
        verify(repo, times(0)).save(any());
    }
}
