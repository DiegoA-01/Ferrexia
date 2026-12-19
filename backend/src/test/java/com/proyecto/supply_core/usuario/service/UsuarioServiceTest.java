package com.proyecto.supply_core.usuario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.tenant.EmpresaDePrueba;
import com.proyecto.supply_core.empresa.service.CentroCostoGeneral;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.service.MfaUsuarioService;
import com.proyecto.supply_core.security.service.SesionUsuarioService;
import com.proyecto.supply_core.usuario.dto.CambioPasswordRequest;
import com.proyecto.supply_core.usuario.dto.RestablecerPasswordRequest;
import com.proyecto.supply_core.usuario.dto.UsuarioRequest;
import com.proyecto.supply_core.usuario.dto.UsuarioUpdateRequest;
import com.proyecto.supply_core.usuario.entity.Permiso;
import com.proyecto.supply_core.usuario.entity.Rol;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.RolRepository;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

@ExtendWith(EmpresaDePrueba.class)
class UsuarioServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long GENERAL_ID = 100L;

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final RolRepository roles = mock(RolRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final SesionUsuarioService sesiones = mock(SesionUsuarioService.class);
    private final MfaUsuarioService mfa = mock(MfaUsuarioService.class);
    private final CorreoGlobal correoGlobal = mock(CorreoGlobal.class);
    private final CentroCostoGeneral general = mock(CentroCostoGeneral.class);
    private final com.proyecto.supply_core.grupo.service.DuenoVinculos duenoVinculos =
            mock(com.proyecto.supply_core.grupo.service.DuenoVinculos.class);
    private final CentroCostoUsuario centroCostoUsuario = new CentroCostoUsuario(general, mock(JdbcTemplate.class));
    private final UsuarioService service = new UsuarioService(usuarios, roles, encoder, auditoria, sesiones, mfa, correoGlobal,
            centroCostoUsuario, duenoVinculos);
    private Usuario admin;

    @BeforeEach
    void setUp() {
        when(general.id()).thenReturn(GENERAL_ID);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(ADMIN_ID, "admin@x.com", "Admin", Set.of("ADMIN_SISTEMA"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));

        admin = usuario(ADMIN_ID, "admin@x.com", rol("ADMIN_SISTEMA"));
        admin.setHashPassword(encoder.encode("ClaveActual1"));
        when(usuarios.findWithRolesById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(usuarios.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void creaUsuarioConCorreoNormalizadoYClaveHasheada() {
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rol("COMPRADOR")));

        var r = service.crear(new UsuarioRequest("Ana", "  ANA@Demo.com ", "Secreta123",
                Set.of("comprador"), null, null));

        assertEquals("ana@demo.com", r.correo());
        assertEquals(Set.of("COMPRADOR"), r.roles());
        verify(auditoria).exito(eq(AccionAuditoria.USUARIO_CREAR), eq(EntidadAuditada.USUARIO), any(),
                argThat(d -> d.contains("ana@demo.com") && !d.contains("Secreta123")));
    }

    @Test
    void elCompradorSinCentroQuedaEnGeneral() {
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rolQueSolicita("COMPRADOR")));

        var r = service.crear(new UsuarioRequest("Ana", "ana@demo.com", "Secreta123", Set.of("COMPRADOR"), null, null));

        assertEquals(GENERAL_ID, r.centroCostoId());
    }

    @Test
    void elCompradorConOtroCentroLoConserva() {
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rolQueSolicita("COMPRADOR")));

        var r = service.crear(new UsuarioRequest("Ana", "ana@demo.com", "Secreta123", Set.of("COMPRADOR"), 9L, null));

        assertEquals(9L, r.centroCostoId());
    }

    @Test
    void elCajeroQuedaSinCentroAunqueSeleccioneUno() {
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rol("CAJERO")));

        var r = service.crear(new UsuarioRequest("Ana", "ana@demo.com", "Secreta123", Set.of("CAJERO"), 9L, null));

        assertEquals(null, r.centroCostoId());
    }

    @Test
    void elSolicitanteSinCentroYaNoDaError() {
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rolQueSolicita("SOLICITANTE")));

        var r = service.crear(new UsuarioRequest("Ana", "ana@demo.com", "Secreta123", Set.of("SOLICITANTE"), null, null));

        assertEquals(GENERAL_ID, r.centroCostoId());
    }

    @Test
    void editarQuitandoElUltimoRolQueSolicitaDejaSinCentroYLoAudita() {
        Usuario ana = usuario(5L, "ana@demo.com", rolQueSolicita("COMPRADOR"));
        ana.setCentroCostoId(GENERAL_ID);
        when(usuarios.findWithRolesById(5L)).thenReturn(Optional.of(ana));
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rol("CAJERO")));

        var r = service.actualizar(5L, new UsuarioUpdateRequest("Ana", "ana@demo.com", Set.of("CAJERO"), GENERAL_ID, null));

        assertEquals(null, r.centroCostoId());
        verify(auditoria).exito(eq(AccionAuditoria.USUARIO_EDITAR), eq(EntidadAuditada.USUARIO), eq(5L),
                argThat(d -> d.contains("centroCostoId=" + GENERAL_ID + ",") && d.contains("centroCostoId=null")));
    }

    /** Rol de prueba que da el permiso de solicitar (spec 063). */
    private static Rol rolQueSolicita(String codigo) {
        Rol r = rol(codigo);
        Permiso p = new Permiso();
        p.setCodigo(Permisos.SOLICITUD_GESTIONAR);
        r.getPermisos().add(p);
        return r;
    }

    @Test
    void editarConCorreoDeOtroUsuarioSeRechaza() {
        when(correoGlobal.enUso("ana@demo.com", ADMIN_ID)).thenReturn(true);
        var ex = assertThrows(NegocioException.class, () -> service.actualizar(ADMIN_ID,
                new UsuarioUpdateRequest("Admin", "ana@demo.com", Set.of("ADMIN_SISTEMA"), null, null)));
        assertEquals("CORREO_DUPLICADO", ex.getCodigo());
    }

    @Test
    void noPuedeDesactivarseASiMismo() {
        var ex = assertThrows(NegocioException.class, () -> service.desactivar(ADMIN_ID));
        assertEquals("AUTO_DESACTIVACION", ex.getCodigo());
        verifyNoInteractions(auditoria); // lo rechazado no se audita como éxito
    }

    @Test
    void noDejaSinAdministradorActivo() {
        Usuario otroAdmin = usuario(2L, "otro@x.com", rol("ADMIN_SISTEMA"));
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(otroAdmin));
        when(usuarios.countByActivoTrueAndRoles_Codigo("ADMIN_SISTEMA")).thenReturn(1L);
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rol("COMPRADOR")));

        assertEquals("ULTIMO_ADMIN",
                assertThrows(NegocioException.class, () -> service.desactivar(2L)).getCodigo());
        assertEquals("ULTIMO_ADMIN", assertThrows(NegocioException.class, () -> service.actualizar(2L,
                new UsuarioUpdateRequest("Otro", "otro@x.com", Set.of("COMPRADOR"), null, null))).getCodigo());
    }

    @Test
    void desactivaCuandoHayOtrosAdmins() {
        Usuario otroAdmin = usuario(2L, "otro@x.com", rol("ADMIN_SISTEMA"));
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(otroAdmin));
        when(usuarios.countByActivoTrueAndRoles_Codigo("ADMIN_SISTEMA")).thenReturn(2L);

        assertFalse(service.desactivar(2L).activo());
        verify(sesiones).revocarSesiones(otroAdmin);
        verify(auditoria).exito(eq(AccionAuditoria.USUARIO_DESACTIVAR), eq(EntidadAuditada.USUARIO), eq(2L),
                anyString());
    }

    @Test
    void cambioDePasswordExigeLaActualYUnaDistinta() {
        assertEquals("PASSWORD_ACTUAL", assertThrows(NegocioException.class,
                () -> service.cambiarPasswordPropia(new CambioPasswordRequest("mala", "NuevaClave1")))
                .getCodigo());
        assertEquals("PASSWORD_REPETIDA", assertThrows(NegocioException.class,
                () -> service.cambiarPasswordPropia(new CambioPasswordRequest("ClaveActual1", "ClaveActual1")))
                .getCodigo());

        verify(sesiones, never()).revocarSesiones(any()); // un cambio rechazado no corta nada

        // spec 022: quien administra usuarios necesita clave fuerte
        assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.cambiarPasswordPropia(new CambioPasswordRequest("ClaveActual1", "NuevaClave1")));

        service.cambiarPasswordPropia(new CambioPasswordRequest("ClaveActual1", "Ferreteria#2026"));
        assertTrue(encoder.matches("Ferreteria#2026", admin.getHashPassword()));
        verify(sesiones).revocarSesiones(admin);
    }

    @Test
    void elPersonalConPinNoCambiaSuClave() {
        admin.setTipoCredencial(com.proyecto.supply_core.usuario.enums.TipoCredencial.PIN);
        assertEquals("PIN_ASIGNADO", assertThrows(NegocioException.class,
                () -> service.cambiarPasswordPropia(new CambioPasswordRequest("ClaveActual1", "NuevaClave1"))).getCodigo());
    }

    @Test
    void alPersonalSeLeDaUnPinYNuncaSeAuditaElValor() {
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rol("CAJERO")));
        var creado = service.crear(new UsuarioRequest("Caja", "caja@demo.com", "482913", Set.of("CAJERO"), null, null));
        assertEquals(com.proyecto.supply_core.usuario.enums.TipoCredencial.PIN, creado.tipoCredencial());

        Usuario otro = usuario(2L, "otro@x.com", rol("CAJERO"));
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(otro));
        service.restablecerPassword(2L, new RestablecerPasswordRequest("771204"));
        assertTrue(encoder.matches("771204", otro.getHashPassword()));
        assertEquals(com.proyecto.supply_core.usuario.enums.TipoCredencial.PIN, otro.getTipoCredencial());
        verify(auditoria).exito(eq(AccionAuditoria.USUARIO_RESTABLECER_PASSWORD), eq(EntidadAuditada.USUARIO), eq(2L),
                argThat(d -> d.contains("tipo=PIN") && !d.contains("771204")));
    }

    @Test
    void unAdministradorNoPuedeQuedarConPin() {
        Usuario otro = usuario(2L, "otro@x.com", rol("CAJERO"));
        otro.setTipoCredencial(com.proyecto.supply_core.usuario.enums.TipoCredencial.PIN);
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(otro));
        when(roles.findByCodigoIn(anyCollection())).thenReturn(List.of(rol("ADMINISTRADOR")));
        assertEquals("CLAVE_FUERTE_REQUERIDA", assertThrows(NegocioException.class, () -> service.actualizar(2L,
                new UsuarioUpdateRequest("Otro", "otro@x.com", Set.of("ADMINISTRADOR"), null, null))).getCodigo());
        // y si se le restablece, con PIN no: necesita clave fuerte
        otro.getRoles().clear();
        otro.getRoles().add(rol("ADMINISTRADOR"));
        assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.restablecerPassword(2L, new RestablecerPasswordRequest("123456")));
    }

    @Test
    void elAdminQueRestableceLaClaveDeOtroLeCortaLasSesiones() {
        Usuario otro = usuario(2L, "otro@x.com", rol("COMPRADOR"));
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(otro));

        service.restablecerPassword(2L, new RestablecerPasswordRequest("ClaveNueva12"));

        assertTrue(encoder.matches("ClaveNueva12", otro.getHashPassword()));
        verify(sesiones).revocarSesiones(otro);
    }

    @Test
    void reiniciarElMfaSeDelegaEnElServicioDeMfa() {
        service.reiniciarMfa(2L);

        verify(mfa).reiniciar(2L);
    }

    /** El Dueño vinculado a un super administrador no se toca desde la empresa (USUARIO_DE_GRUPO). */
    @Test
    void elUsuarioVinculadoAUnSuperAdministradorNoSeModifica() {
        Usuario otro = usuario(2L, "otro@x.com", rol("ADMIN_SISTEMA"));
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(otro));
        when(usuarios.contarVinculosDeGrupo(2L)).thenReturn(1L);
        String hash = otro.getHashPassword();

        var e = assertThrows(com.proyecto.supply_core.common.exception.NegocioException.class,
                () -> service.restablecerPassword(2L, new RestablecerPasswordRequest("ClaveNueva12")));
        assertEquals("USUARIO_DE_GRUPO", e.getCodigo());
        assertThrows(com.proyecto.supply_core.common.exception.NegocioException.class, () -> service.activar(2L));
        assertThrows(com.proyecto.supply_core.common.exception.NegocioException.class, () -> service.desactivar(2L));
        assertThrows(com.proyecto.supply_core.common.exception.NegocioException.class, () -> service.reiniciarMfa(2L));
        assertEquals(hash, otro.getHashPassword());
        verify(mfa, org.mockito.Mockito.never()).reiniciar(2L);
        verify(sesiones, org.mockito.Mockito.never()).revocarSesiones(otro);
    }

    // ------------------------------------------------------------- spec 060: restablecer desde la plataforma

    /** Un correo sin ADMIN_SISTEMA (o que no existe en la empresa) da 404 y no cambia nada. */
    @Test
    void laPlataformaSoloRestableceAdministradores() {
        Usuario cajero = usuario(5L, "caja@x.com", rol("CAJERO"));
        when(usuarios.findByCorreoIgnoreCase("caja@x.com")).thenReturn(Optional.of(cajero));
        String hash = cajero.getHashPassword();

        assertThrows(com.proyecto.supply_core.common.exception.NoEncontradoException.class,
                () -> service.restablecerPorPlataforma("caja@x.com", "Clave#Nueva1234", false));
        assertThrows(com.proyecto.supply_core.common.exception.NoEncontradoException.class,
                () -> service.restablecerPorPlataforma("nadie@x.com", "Clave#Nueva1234", false));
        assertEquals(hash, cajero.getHashPassword());
        verifyNoInteractions(sesiones);
    }

    /** El usuario interno del super administrador da 409 {@code USUARIO_DE_GRUPO}. */
    @Test
    void laPlataformaNoRestableceAlUsuarioInternoDelGrupo() {
        Usuario interno = usuario(6L, "dueno@x.com", rol("ADMIN_SISTEMA"));
        when(usuarios.findByCorreoIgnoreCase("dueno@x.com")).thenReturn(Optional.of(interno));
        when(usuarios.contarVinculosDeGrupo(6L)).thenReturn(1L);

        assertEquals("USUARIO_DE_GRUPO", assertThrows(NegocioException.class,
                () -> service.restablecerPorPlataforma("dueno@x.com", "Clave#Nueva1234", false)).getCodigo());
        verify(sesiones, never()).revocarSesiones(interno);
    }

    /** La clave débil da 400 aunque llegue desde la plataforma (D10). */
    @Test
    void laPlataformaExigeClaveFuerte() {
        Usuario otro = usuario(7L, "adm@x.com", rol("ADMIN_SISTEMA"));
        when(usuarios.findByCorreoIgnoreCase("adm@x.com")).thenReturn(Optional.of(otro));
        String hash = otro.getHashPassword();

        assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.restablecerPorPlataforma("adm@x.com", "ClaveNueva12", false));
        assertEquals(hash, otro.getHashPassword());
    }

    /** Cambia la clave, limpia intentos y bloqueo, corta sesiones y audita sin la clave; sin MFA no lo reinicia. */
    @Test
    void laPlataformaRestableceLaClaveYCortaLasSesiones() {
        Usuario otro = usuario(7L, "adm@x.com", rol("ADMIN_SISTEMA"));
        otro.setIntentosFallidos(4);
        otro.setBloqueadoHasta(java.time.LocalDateTime.now().plusHours(1));
        when(usuarios.findByCorreoIgnoreCase("adm@x.com")).thenReturn(Optional.of(otro));

        service.restablecerPorPlataforma(" adm@x.com ", "Clave#Nueva1234", false);

        assertTrue(encoder.matches("Clave#Nueva1234", otro.getHashPassword()));
        assertEquals(0, otro.getIntentosFallidos());
        assertEquals(null, otro.getBloqueadoHasta());
        verify(sesiones).revocarSesiones(otro);
        verify(mfa, never()).vaciar(any());
        verify(auditoria).exito(eq(AccionAuditoria.USUARIO_RESTABLECER_PASSWORD), eq(EntidadAuditada.USUARIO), eq(7L),
                argThat(d -> d.contains("por la plataforma") && !d.contains("Clave#Nueva1234")));
    }

    /** Con la marca, también reinicia el segundo factor y lo audita. */
    @Test
    void laPlataformaPuedeReiniciarElMfa() {
        Usuario otro = usuario(7L, "adm@x.com", rol("ADMIN_SISTEMA"));
        when(usuarios.findByCorreoIgnoreCase("adm@x.com")).thenReturn(Optional.of(otro));

        service.restablecerPorPlataforma("adm@x.com", "Clave#Nueva1234", true);

        verify(mfa).vaciar(otro);
        verify(auditoria).exito(eq(AccionAuditoria.MFA_DESACTIVAR), eq(EntidadAuditada.USUARIO), eq(7L),
                argThat(d -> d.contains("por la plataforma")));
    }

    private static Rol rol(String codigo) {
        Rol r = new Rol();
        r.setCodigo(codigo);
        return r;
    }

    private static Usuario usuario(Long id, String correo, Rol rol) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmpresaId(1L);
        u.setCorreo(correo);
        u.setNombreCompleto(correo);
        u.getRoles().add(rol);
        return u;
    }

    // ------------------------------------------------------------- spec 065: marca "Dueño" y protección

    /** Editar a un usuario interno de un dueño da 409 antes de tocar nada. */
    @Test
    void elUsuarioInternoDeUnDuenoNoSeEdita() {
        Usuario interno = usuario(2L, "dueno@x.com", rol("ADMIN_SISTEMA"));
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(interno));
        when(usuarios.contarVinculosDeGrupo(2L)).thenReturn(1L);

        var e = assertThrows(NegocioException.class, () -> service.actualizar(2L,
                new com.proyecto.supply_core.usuario.dto.UsuarioUpdateRequest("Otro", "otro@x.com", Set.of("ADMIN_SISTEMA"),
                        null, null)));

        assertEquals("USUARIO_DE_GRUPO", e.getCodigo());
        verify(usuarios, never()).save(any());
    }

    /** {@code obtener} marca al usuario interno de un dueño; los demás no llevan la marca. */
    @Test
    void obtenerMarcaAlDuenoYNoAlResto() {
        Usuario interno = usuario(2L, "dueno@x.com", rol("ADMIN_SISTEMA"));
        Usuario otro = usuario(3L, "otro@x.com", rol("CAJERO"));
        when(usuarios.findWithRolesById(2L)).thenReturn(Optional.of(interno));
        when(usuarios.findWithRolesById(3L)).thenReturn(Optional.of(otro));
        when(duenoVinculos.usuariosDuenos(1L)).thenReturn(Set.of(2L));

        assertTrue(service.obtener(2L).dueno());
        assertFalse(service.obtener(3L).dueno());
    }

    /** El perfil del dueño trae el segundo factor de su cuenta, no el de su usuario interno. */
    @Test
    void elPerfilDelDuenoTraeElMfaDeSuCuenta() {
        when(duenoVinculos.usuariosDuenos(1L)).thenReturn(Set.of(ADMIN_ID));
        when(duenoVinculos.cuentaDe(ADMIN_ID, 1L)).thenReturn(Optional.of(7L));
        when(duenoVinculos.mfaActivoDeCuenta(7L)).thenReturn(true);

        var perfil = service.perfil();

        assertTrue(perfil.dueno());
        assertTrue(perfil.mfaActivo());
    }
}
