package com.proyecto.supply_core.security.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.common.exception.NoAutenticadoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.grupo.service.DuenoAuthService;
import com.proyecto.supply_core.grupo.service.DuenoCuentaService;
import com.proyecto.supply_core.grupo.service.DuenoSedesService;
import com.proyecto.supply_core.grupo.service.DuenoVinculos;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.dto.ActivarMfaRequest;
import com.proyecto.supply_core.security.dto.ConfiguracionMfaResponse;
import com.proyecto.supply_core.security.dto.ElegirSedeRequest;
import com.proyecto.supply_core.security.dto.LoginRequest;
import com.proyecto.supply_core.security.dto.LoginResponse;
import com.proyecto.supply_core.security.dto.MensajeResponse;
import com.proyecto.supply_core.security.dto.MfaCodigoRequest;
import com.proyecto.supply_core.security.dto.RecuperarPasswordRequest;
import com.proyecto.supply_core.security.dto.RefreshRequest;
import com.proyecto.supply_core.security.dto.SedeDuenoResponse;
import com.proyecto.supply_core.security.dto.ReiniciarPasswordRequest;
import com.proyecto.supply_core.security.dto.UsuarioSesionResponse;
import com.proyecto.supply_core.security.jwt.DesafioMfaEmpresa;
import com.proyecto.supply_core.security.jwt.JwtUtil;
import com.proyecto.supply_core.security.service.AuthService;
import com.proyecto.supply_core.security.service.MfaUsuarioService;
import com.proyecto.supply_core.security.service.RefreshTokenService;
import com.proyecto.supply_core.security.service.RecuperacionPasswordService;
import com.proyecto.supply_core.usuario.service.CorreoGlobal;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;

/** Endpoints de autenticación. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final CorreoGlobal correoGlobal;
    private final RecuperacionPasswordService recuperacionService;
    private final MfaUsuarioService mfaService;
    private final DuenoVinculos duenoVinculos;
    private final DuenoAuthService duenoAuth;
    private final DuenoCuentaService duenoCuenta;
    private final DuenoSedesService duenoSedes;
    private final JwtUtil jwtUtil;

    /**
     * @param authService         lógica de login
     * @param correoGlobal        encuentra la empresa de un correo (único en todo el sistema)
     * @param recuperacionService recuperación de la contraseña olvidada
     * @param mfaService          segundo factor de los usuarios de empresa
     * @param duenoVinculos       marca de dueño de la sesión (spec 065)
     */
    public AuthController(AuthService authService, CorreoGlobal correoGlobal,
            RecuperacionPasswordService recuperacionService, MfaUsuarioService mfaService,
            DuenoVinculos duenoVinculos, DuenoAuthService duenoAuth, DuenoCuentaService duenoCuenta,
            DuenoSedesService duenoSedes, JwtUtil jwtUtil) {
        this.duenoVinculos = duenoVinculos;
        this.duenoAuth = duenoAuth;
        this.duenoCuenta = duenoCuenta;
        this.duenoSedes = duenoSedes;
        this.jwtUtil = jwtUtil;
        this.mfaService = mfaService;
        this.authService = authService;
        this.correoGlobal = correoGlobal;
        this.recuperacionService = recuperacionService;
    }

    /**
     * Inicia sesión (ruta pública). El correo es único en todo el sistema (spec 037): primero se busca su empresa
     * (esa consulta no filtra por empresa) y el login completo corre dentro de ella. Si el correo no es de un usuario de
     * empresa se prueba como cuenta de dueño (spec 065): con segundo factor responde el desafío; si no, entra a su
     * única sede o devuelve la elección de sede. Un correo desconocido responde igual que una clave mala.
     *
     * @param request correo y contraseña
     * @return token JWT y datos de sesión, un desafío de segundo factor o la elección de sede de un dueño
     */
    @PostMapping("/login")
    @SecurityRequirements // Swagger no pide token aquí
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        Long empresaId = correoGlobal.empresaDe(request.correo()).orElse(null);
        if (empresaId == null) {
            // no es un usuario de empresa: puede ser la cuenta de un dueño (spec 065); si tampoco, 401 igual que una clave mala
            DuenoAuthService.ResultadoDueno dueno = duenoAuth.login(request);
            return dueno.desafio() != null ? dueno.desafio() : duenoSedes.abrir(dueno.usuarioGrupoId());
        }
        return EmpresaContexto.como(empresaId, () -> authService.login(request));
    }

    /**
     * Pide el correo de recuperación de una contraseña olvidada (ruta pública). Responde siempre lo mismo, exista o no
     * el correo, para no revelar quién tiene cuenta.
     *
     * @param request correo
     * @return aviso genérico
     */
    @PostMapping("/recuperar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @SecurityRequirements
    public MensajeResponse recuperar(@Valid @RequestBody RecuperarPasswordRequest request) {
        Long empresaId = correoGlobal.empresaDe(request.correo()).orElse(null);
        if (empresaId != null) {
            EmpresaContexto.como(empresaId, () -> {
                recuperacionService.solicitar(request.correo());
                return null;
            });
        } else {
            duenoCuenta.solicitarRecuperacion(request.correo()); // si el correo es de un dueño (spec 065); si no, no hace nada
        }
        return new MensajeResponse("Si la cuenta existe, te enviamos un correo con las instrucciones");
    }

    /**
     * Cambia la contraseña con el token recibido por correo (ruta pública). El token sirve una sola vez y corta todas
     * las sesiones abiertas del usuario.
     *
     * @param request token y contraseña nueva
     * @return aviso de que ya puede iniciar sesión
     */
    @PostMapping("/restablecer")
    @SecurityRequirements
    public MensajeResponse restablecer(@Valid @RequestBody ReiniciarPasswordRequest request) {
        Long empresaId = correoGlobal.empresaDeRecuperacion(RefreshTokenService.hash(request.token().trim()))
                .orElseThrow(() -> new NoAutenticadoException(RecuperacionPasswordService.TOKEN_INVALIDO));
        Long cuentaDueno = EmpresaContexto.como(empresaId,
                () -> recuperacionService.restablecer(request.token(), request.passwordNueva()));
        if (cuentaDueno != null) {
            // el token era de un dueño: la clave vive en su cuenta y se fija fuera de la transacción de la empresa (spec 065)
            duenoCuenta.fijarClave(cuentaDueno, request.passwordNueva());
        }
        return new MensajeResponse("Contraseña actualizada: ya puedes iniciar sesión");
    }

    /**
     * Renueva la sesión (ruta pública: el refresh token es la credencial). Cada token sirve una sola vez.
     *
     * @param request refresh token vigente
     * @return JWT nuevo y refresh token nuevo
     */
    @PostMapping("/refresh")
    @SecurityRequirements
    public LoginResponse refrescar(@Valid @RequestBody RefreshRequest request) {
        return authService.refrescar(request.refreshToken());
    }

    /**
     * Segundo paso del login de quien usa MFA (ruta pública: el desafío es la credencial). Verifica el código dentro de
     * la empresa del desafío y abre la sesión.
     *
     * @param request desafío del primer paso y código de 6 dígitos
     * @return token JWT y datos de sesión
     */
    @PostMapping("/mfa")
    @SecurityRequirements
    public LoginResponse verificarMfa(@Valid @RequestBody MfaCodigoRequest request) {
        if (jwtUtil.esDesafioDueno(request.desafio())) {
            return duenoSedes.abrir(duenoAuth.verificarMfa(request.desafio(), request.codigo()));
        }
        DesafioMfaEmpresa desafio = authService.leerDesafio(request.desafio());
        return EmpresaContexto.como(desafio.empresaId(),
                () -> authService.verificarMfa(desafio.usuarioId(), request.codigo()));
    }

    /**
     * Segundo paso del ingreso de un dueño con varias sedes (ruta pública: el comprobante es la credencial): canjea el
     * comprobante y la sede escogida por la sesión de esa sede (spec 065).
     *
     * @param request comprobante recibido al ingresar y sede escogida
     * @return token JWT y datos de sesión de la sede
     */
    @PostMapping("/sedes/elegir")
    @SecurityRequirements
    public LoginResponse elegirSede(@Valid @RequestBody ElegirSedeRequest request) {
        return duenoSedes.elegir(request);
    }

    /**
     * Sedes a las que puede entrar el dueño de la sesión (para la barra y el tablero). Es una ruta de sesión, como
     * {@code /me}: no lleva {@code @RequierePermiso} porque ningún permiso del catálogo expresa "es dueño" (un
     * administrador sin vínculo tiene los mismos permisos); la regla real es el vínculo con una cuenta de dueño activa,
     * que el servicio exige y responde 404. Bajo {@code /api/auth/**} tampoco rige el "solo lectura" de una sede morosa.
     *
     * @return sedes del dueño
     */
    @GetMapping("/sedes")
    public List<SedeDuenoResponse> sedes() {
        return duenoSedes.misSedes();
    }

    /**
     * Cambia de sede sin volver a escribir la clave: abre la sesión de la otra sede y cierra la actual. Ruta de sesión sin
     * {@code @RequierePermiso} por la misma razón que {@link #sedes()}; el 404 sale del servicio si no es dueño o la sede
     * no es suya.
     *
     * @param empresaId sede a la que cambia
     * @param request   refresh token de la sesión que se deja
     * @return sesión de la sede nueva
     */
    @PostMapping("/sedes/{empresaId}/entrar")
    public LoginResponse entrarASede(@PathVariable Long empresaId, @Valid @RequestBody RefreshRequest request) {
        return duenoSedes.cambiar(empresaId, request.refreshToken());
    }

    /**
     * El usuario de la sesión pide el secreto para vincular su app de autenticación (MFA voluntario).
     *
     * @return secreto y dirección del código QR
     */
    @PostMapping("/mfa/configurar")
    public ConfiguracionMfaResponse configurarMfa() {
        if (duenoCuenta.esDueno()) {
            return duenoCuenta.configurarMfa(); // el segundo factor del dueño vive en su cuenta (spec 065)
        }
        return mfaService.configurar();
    }

    /**
     * El usuario de la sesión confirma con un código que su app quedó vinculada: desde ahí el login lo exige.
     *
     * @param request código de 6 dígitos
     */
    @PostMapping("/mfa/activar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void activarMfa(@Valid @RequestBody ActivarMfaRequest request) {
        if (duenoCuenta.esDueno()) {
            duenoCuenta.activarMfa(request.codigo());
            return;
        }
        mfaService.activar(request.codigo());
    }

    /**
     * Cierra la sesión del dispositivo (revoca su refresh token).
     *
     * @param request refresh token de esa sesión
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrarSesion(@Valid @RequestBody RefreshRequest request) {
        authService.cerrarSesion(request.refreshToken(), SesionActual.usuario().id());
    }

    /** Cierra todas las sesiones del usuario en todos sus dispositivos. */
    @PostMapping("/logout-todo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrarTodas() {
        authService.cerrarTodas(SesionActual.usuario().id());
    }

    /**
     * Devuelve el dueño del token (Angular lo usa para recuperar la sesión al recargar).
     *
     * @return datos de sesión
     */
    @GetMapping("/me")
    public UsuarioSesionResponse me() {
        UsuarioAutenticado sesion = SesionActual.usuario();
        return UsuarioSesionResponse.of(sesion, duenoVinculos.esDuenoActivo(sesion.id(), sesion.empresaId()));
    }
}
