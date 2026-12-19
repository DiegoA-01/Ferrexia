package com.proyecto.supply_core.grupo.service;

import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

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
import com.proyecto.supply_core.plataforma.service.TotpService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.security.dto.ConfiguracionMfaResponse;
import com.proyecto.supply_core.security.service.RecuperacionPasswordService;
import com.proyecto.supply_core.usuario.dto.CambioPasswordRequest;
import com.proyecto.supply_core.usuario.validation.ReglasCredencial;

/**
 * La cuenta del dueño en el perfil y en la recuperación (spec 065): su clave, su segundo factor y el correo de "Olvidé mi
 * contraseña". El dueño es la cuenta de {@code usuario_grupo}; su usuario interno en cada sede no tiene clave propia, así
 * que todo lo que cambia la clave o el segundo factor se escribe en la cuenta y corta las sesiones de <b>todas</b> sus
 * sedes.
 * <p>No es transaccional a propósito: recorre sedes con {@code EmpresaContexto.como} y, con {@code open-in-view: false},
 * una transacción abierta se queda en la empresa con la que nació. Cada escritura de la cuenta es su propia transacción y
 * el corte de sesiones va después, fuera de ella. Nunca se audita ni se registra una clave, un secreto ni un código.</p>
 */
@Service
public class DuenoCuentaService {

    /** Mensaje de una cuenta que no existe, no está vinculada o ya no está vigente. */
    static final String CUENTA_NO_EXISTE = "La empresa indicada no existe";

    private final DuenoVinculos vinculos;
    private final UsuarioGrupoRepository cuentaRepository;
    private final UsuarioGrupoEmpresaRepository vinculoRepository;
    private final GrupoEmpresaRepository grupoRepository;
    private final GrupoVinculoService vinculoService;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;
    private final TotpService totpService;
    private final RecuperacionPasswordService recuperacionService;

    /**
     * @param vinculos            vínculos del usuario de la sesión con su cuenta de dueño
     * @param cuentaRepository    cuentas de dueño
     * @param vinculoRepository   vínculos de la cuenta con sus sedes
     * @param grupoRepository     grupos (la recuperación exige el grupo activo)
     * @param vinculoService      corte de sesiones del usuario interno de cada sede
     * @param passwordEncoder     hash BCrypt de la clave
     * @param auditoriaService    auditoría de la empresa de la sesión
     * @param totpService         secreto y verificación de los códigos
     * @param recuperacionService token de recuperación de clave
     */
    public DuenoCuentaService(DuenoVinculos vinculos, UsuarioGrupoRepository cuentaRepository,
            UsuarioGrupoEmpresaRepository vinculoRepository, GrupoEmpresaRepository grupoRepository,
            GrupoVinculoService vinculoService, PasswordEncoder passwordEncoder, AuditoriaService auditoriaService,
            TotpService totpService, RecuperacionPasswordService recuperacionService) {
        this.vinculos = vinculos;
        this.cuentaRepository = cuentaRepository;
        this.vinculoRepository = vinculoRepository;
        this.grupoRepository = grupoRepository;
        this.vinculoService = vinculoService;
        this.passwordEncoder = passwordEncoder;
        this.auditoriaService = auditoriaService;
        this.totpService = totpService;
        this.recuperacionService = recuperacionService;
    }

    /**
     * Indica si el usuario de la sesión es el usuario interno de una cuenta de dueño (decide qué camino toman el perfil,
     * el segundo factor y la clave propia).
     *
     * @return {@code true} si está vinculado a una cuenta de dueño
     */
    public boolean esDueno() {
        UsuarioAutenticado s = SesionActual.usuario();
        return vinculos.cuentaDe(s.id(), EmpresaContexto.requerida()).isPresent();
    }

    /**
     * El dueño de la sesión cambia su clave: debe demostrar la actual, la nueva debe ser distinta y fuerte (12 a 72
     * caracteres con mayúscula, minúscula, número y símbolo, P4). Sube la versión de sesión de la cuenta y corta las
     * sesiones de todas sus sedes.
     *
     * @param req clave actual y nueva
     * @throws NoEncontradoException  si el usuario de la sesión no está vinculado a una cuenta
     * @throws NegocioException       {@code PASSWORD_ACTUAL} si la actual no coincide; {@code PASSWORD_REPETIDA} si es igual
     * @throws ParametroInvalidoException si la nueva no es una clave fuerte
     */
    public void cambiarClavePropia(CambioPasswordRequest req) {
        UsuarioGrupo cuenta = cuentaDeLaSesion();
        if (!passwordEncoder.matches(req.passwordActual(), cuenta.getHashPassword())) {
            throw new NegocioException("PASSWORD_ACTUAL", "La contraseña actual no es correcta");
        }
        if (req.passwordActual().equals(req.passwordNueva())) {
            throw new NegocioException("PASSWORD_REPETIDA", "La nueva contraseña debe ser distinta a la actual");
        }
        if (!ReglasCredencial.esFuerte(req.passwordNueva())) {
            throw new ParametroInvalidoException(ReglasCredencial.MENSAJE_FUERTE);
        }
        ponerClave(cuenta, req.passwordNueva());
        cortarSesionesEnTodas(cuenta.getId());
        auditoriaService.exito(AccionAuditoria.PASSWORD_CAMBIAR, EntidadAuditada.USUARIO, SesionActual.usuario().id(),
                "cuenta de dueño");
    }

    /**
     * Fija la clave de una cuenta de dueño (recuperación con el token de un solo uso; la regla fuerte ya la exigió quien
     * llama) y corta las sesiones de todas sus sedes.
     *
     * @param usuarioGrupoId cuenta de dueño del token (nunca un id del request)
     * @param nueva          clave nueva ya validada
     * @throws NoEncontradoException si la cuenta ya no existe
     */
    public void fijarClave(Long usuarioGrupoId, String nueva) {
        UsuarioGrupo cuenta = cuentaRepository.findById(usuarioGrupoId)
                .orElseThrow(() -> new NoEncontradoException(CUENTA_NO_EXISTE));
        ponerClave(cuenta, nueva);
        cortarSesionesEnTodas(cuenta.getId());
    }

    /**
     * El dueño de la sesión pide el secreto para vincular su app de autenticación.
     *
     * @return secreto y dirección del código QR
     * @throws NegocioException {@code MFA_YA_ACTIVO} si ya tiene el segundo factor activo
     */
    public ConfiguracionMfaResponse configurarMfa() {
        UsuarioGrupo cuenta = cuentaDeLaSesion();
        if (cuenta.isMfaActivo()) {
            throw new NegocioException("MFA_YA_ACTIVO", "El segundo factor ya está activo");
        }
        if (cuenta.getMfaSecreto() == null) {
            cuenta.setMfaSecreto(totpService.nuevoSecreto());
            cuenta = cuentaRepository.save(cuenta);
        }
        return new ConfiguracionMfaResponse(cuenta.getMfaSecreto(), totpService.uri(cuenta.getCorreo(), cuenta.getMfaSecreto()));
    }

    /**
     * El dueño de la sesión confirma con un código que su app quedó vinculada.
     *
     * @param codigo código de 6 dígitos que muestra la app
     * @throws NegocioException {@code MFA_YA_ACTIVO}, {@code MFA_SIN_CONFIGURAR} o {@code CODIGO_MFA_INVALIDO}
     */
    public void activarMfa(String codigo) {
        UsuarioGrupo cuenta = cuentaDeLaSesion();
        if (cuenta.isMfaActivo()) {
            throw new NegocioException("MFA_YA_ACTIVO", "El segundo factor ya está activo");
        }
        if (cuenta.getMfaSecreto() == null) {
            throw new NegocioException("MFA_SIN_CONFIGURAR", "Primero pide el secreto para vincular tu app");
        }
        OptionalLong paso = totpService.verificar(cuenta.getMfaSecreto(), codigo, cuenta.getMfaUltimoPaso(), Instant.now());
        if (paso.isEmpty()) {
            throw new NegocioException("CODIGO_MFA_INVALIDO", "El código no es correcto; revisa la hora de tu teléfono");
        }
        cuenta.setMfaUltimoPaso(paso.getAsLong());
        cuenta.setMfaActivo(true);
        cuentaRepository.save(cuenta);
        auditoriaService.exito(AccionAuditoria.MFA_ACTIVAR, EntidadAuditada.USUARIO, SesionActual.usuario().id(),
                "cuenta de dueño");
    }

    /**
     * "Olvidé mi contraseña" de un dueño: crea el token en la primera sede con vínculo activo (cualquier estado de
     * suscripción) y lo manda al correo de la cuenta. Si el correo no es de una cuenta activa con grupo activo, o no tiene
     * ninguna sede, no hace nada (quien llama responde siempre lo mismo para no revelar quién tiene cuenta).
     *
     * @param correo correo escrito por quien olvidó la clave
     */
    public void solicitarRecuperacion(String correo) {
        UsuarioGrupo cuenta = cuentaRepository.findByCorreoIgnoreCase(correo.trim()).orElse(null);
        if (cuenta == null || !cuenta.isActivo()
                || !grupoRepository.findById(cuenta.getGrupoId()).map(GrupoEmpresa::isActivo).orElse(false)) {
            return;
        }
        List<SedeDeDueno> sedes = vinculos.sedes(cuenta.getId());
        if (sedes.isEmpty()) {
            return;
        }
        SedeDeDueno sede = sedes.get(0);
        EmpresaContexto.como(sede.empresaId(),
                () -> recuperacionService.solicitarParaDueno(sede.usuarioId(), cuenta.getCorreo(), cuenta.getNombre()));
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Cuenta de dueño del usuario de la sesión.
     *
     * @return la cuenta
     * @throws NoEncontradoException si el usuario no está vinculado o la cuenta no existe
     */
    private UsuarioGrupo cuentaDeLaSesion() {
        UsuarioAutenticado s = SesionActual.usuario();
        Long id = vinculos.cuentaDe(s.id(), EmpresaContexto.requerida())
                .orElseThrow(() -> new NoEncontradoException(CUENTA_NO_EXISTE));
        return cuentaRepository.findById(id).orElseThrow(() -> new NoEncontradoException(CUENTA_NO_EXISTE));
    }

    /**
     * Guarda la clave nueva, sube la versión de sesión y levanta intentos y bloqueo.
     *
     * @param cuenta cuenta de dueño
     * @param nueva  clave nueva en claro
     */
    private void ponerClave(UsuarioGrupo cuenta, String nueva) {
        cuenta.setHashPassword(passwordEncoder.encode(nueva));
        cuenta.setVersionSesion(cuenta.getVersionSesion() + 1);
        cuenta.setIntentosFallidos(0);
        cuenta.setBloqueadoHasta(null);
        cuentaRepository.save(cuenta);
    }

    /**
     * Corta las sesiones del usuario interno de la cuenta en cada una de sus sedes (versión de sesión y refresh tokens).
     *
     * @param usuarioGrupoId cuenta de dueño
     */
    private void cortarSesionesEnTodas(Long usuarioGrupoId) {
        for (UsuarioGrupoEmpresa v : vinculoRepository.findByUsuarioGrupoId(usuarioGrupoId)) {
            EmpresaContexto.como(v.getEmpresaId(), () -> vinculoService.cortarSesiones(usuarioGrupoId, v.getEmpresaId()));
        }
    }
}
