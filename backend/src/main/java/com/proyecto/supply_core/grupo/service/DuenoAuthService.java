package com.proyecto.supply_core.grupo.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.OptionalLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.exception.NoAutenticadoException;
import com.proyecto.supply_core.grupo.entity.GrupoEmpresa;
import com.proyecto.supply_core.grupo.entity.UsuarioGrupo;
import com.proyecto.supply_core.grupo.repository.GrupoEmpresaRepository;
import com.proyecto.supply_core.grupo.repository.UsuarioGrupoRepository;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.service.PlataformaAuditoriaService;
import com.proyecto.supply_core.plataforma.service.TotpService;
import com.proyecto.supply_core.security.dto.LoginRequest;
import com.proyecto.supply_core.security.dto.LoginResponse;
import com.proyecto.supply_core.security.jwt.JwtUtil;
import com.proyecto.supply_core.security.jwt.SesionProperties;

/**
 * Ingreso de la cuenta de dueño por {@code /api/auth/login} (spec 065, D68): clave y, si corresponde, código del segundo
 * factor. La cuenta de dueño es la de {@code usuario_grupo}; con ella se entra a las sedes (ver {@link DuenoSedesService}).
 * <p>El segundo factor es obligatorio mientras {@code app.sesion.mfa-admin-obligatorio} sea {@code true} (D68, como para
 * el administrador); si se apaga, solo lo exige quien ya lo activó. Un correo inexistente, una clave mala, una cuenta
 * bloqueada o inactiva o un grupo inactivo responden igual y tardan igual (un solo BCrypt); los fallos suman a un
 * contador que bloquea la cuenta. Todo queda en la auditoría global (el dueño va en el detalle). Es transaccional sin
 * empresa: la ruta es pública y no llama a {@code EmpresaContexto.como}.</p>
 */
@Service
public class DuenoAuthService {

    private static final Logger log = LoggerFactory.getLogger(DuenoAuthService.class);
    /** Mensaje único para correo inexistente, clave errada, cuenta bloqueada o grupo inactivo (igual al del login de usuarios). */
    static final String CREDENCIALES_INVALIDAS = "Credenciales inválidas";
    /** Mensaje para un código de MFA que no sirve. */
    static final String CODIGO_INVALIDO = "Código inválido";

    private final UsuarioGrupoRepository usuarioRepository;
    private final GrupoEmpresaRepository grupoRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final TotpService totpService;
    private final PlataformaAuditoriaService auditoria;
    private final SesionProperties sesionProperties;
    private final boolean mfaObligatorio;
    /** Hash de relleno: se compara aunque el correo no exista para que ambos casos tarden igual. */
    private final String hashFicticio;

    /**
     * Resultado del primer paso del ingreso del dueño.
     *
     * @param usuarioGrupoId cuenta que quedó autenticada (sin segundo factor pendiente), o {@code null} si falta el código
     * @param desafio        desafío de segundo factor, o {@code null} si la cuenta ya quedó autenticada
     */
    public record ResultadoDueno(Long usuarioGrupoId, LoginResponse desafio) {
    }

    /**
     * @param usuarioRepository cuentas de dueño
     * @param grupoRepository   grupos
     * @param passwordEncoder   verificador BCrypt
     * @param jwtUtil           emisor de desafíos
     * @param totpService       códigos de un solo uso
     * @param auditoria         auditoría global
     * @param sesionProperties  intentos máximos y duración del bloqueo
     * @param mfaObligatorio    {@code app.sesion.mfa-admin-obligatorio}: segundo factor obligatorio para el dueño (D68)
     */
    public DuenoAuthService(UsuarioGrupoRepository usuarioRepository, GrupoEmpresaRepository grupoRepository,
            PasswordEncoder passwordEncoder, JwtUtil jwtUtil, TotpService totpService,
            PlataformaAuditoriaService auditoria, SesionProperties sesionProperties,
            @Value("${app.sesion.mfa-admin-obligatorio:true}") boolean mfaObligatorio) {
        this.usuarioRepository = usuarioRepository;
        this.grupoRepository = grupoRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.totpService = totpService;
        this.auditoria = auditoria;
        this.sesionProperties = sesionProperties;
        this.mfaObligatorio = mfaObligatorio;
        this.hashFicticio = passwordEncoder.encode("supply-core-relleno-de-tiempo-dueno");
    }

    /**
     * Primer paso: verifica la clave. Con segundo factor entrega el desafío (y, la primera vez, el secreto para vincular
     * la app); sin él, deja la cuenta autenticada.
     *
     * @param req correo y clave ya validados en formato
     * @return desafío o cuenta lista
     * @throws NoAutenticadoException si las credenciales no sirven o la cuenta está bloqueada o inactiva
     */
    @Transactional(noRollbackFor = NoAutenticadoException.class) // el contador de fallos debe quedar guardado
    public ResultadoDueno login(LoginRequest req) {
        String correo = req.correo().trim().toLowerCase(Locale.ROOT);
        UsuarioGrupo u = usuarioRepository.findByCorreoIgnoreCase(correo).orElse(null);
        LocalDateTime ahora = LocalDateTime.now();
        boolean claveCorrecta = passwordEncoder.matches(req.password(), u == null ? hashFicticio : u.getHashPassword());
        boolean grupoActivo = u != null && grupoRepository.findById(u.getGrupoId()).map(GrupoEmpresa::isActivo).orElse(false);

        if (u == null || !claveCorrecta || estaBloqueado(u, ahora) || !u.isActivo() || !grupoActivo) {
            Long id = u == null ? null : u.getId();
            String motivo = u == null ? "correo no registrado" : !claveCorrecta ? "contraseña incorrecta"
                    : estaBloqueado(u, ahora) ? "cuenta bloqueada" : !u.isActivo() ? "cuenta inactiva" : "grupo inactivo";
            log.info("Login de dueño fallido para {} ({})", correo, motivo);
            auditoria.registrar(null, AccionPlataforma.GRUPO_LOGIN, null, false,
                    "usuarioGrupo=" + id + "; correo=" + correo + "; motivo=" + motivo);
            if (u != null && !claveCorrecta && !estaBloqueado(u, ahora)) {
                registrarFallo(u, ahora);
            }
            throw new NoAutenticadoException(CREDENCIALES_INVALIDAS);
        }
        if (mfaObligatorio || u.isMfaActivo()) {
            boolean configurado = u.isMfaActivo();
            if (u.getMfaSecreto() == null) {
                u.setMfaSecreto(totpService.nuevoSecreto());
            }
            auditoria.registrar(null, AccionPlataforma.GRUPO_LOGIN, null, true,
                    "usuarioGrupo=" + u.getId() + "; correo=" + correo + "; mfaConfigurado=" + configurado);
            String desafio = jwtUtil.generarDesafioMfaGrupo(u.getId());
            LoginResponse respuesta = configurado ? LoginResponse.conDesafio(desafio, true, null, null)
                    : LoginResponse.conDesafio(desafio, false, u.getMfaSecreto(),
                            totpService.uri(u.getCorreo(), u.getMfaSecreto()));
            return new ResultadoDueno(null, respuesta);
        }
        u.setUltimoAcceso(ahora);
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        auditoria.registrar(null, AccionPlataforma.GRUPO_LOGIN, null, true,
                "usuarioGrupo=" + u.getId() + "; correo=" + correo + "; sin segundo factor");
        return new ResultadoDueno(u.getId(), null);
    }

    /**
     * Segundo paso: verifica el código del segundo factor. El primer código válido confirma el segundo factor; un código
     * no se acepta dos veces.
     *
     * @param desafio desafío del primer paso
     * @param codigo  código de 6 dígitos
     * @return id de la cuenta de dueño autenticada
     * @throws NoAutenticadoException si el desafío o el código no sirven, o la cuenta o el grupo no están disponibles
     */
    @Transactional(noRollbackFor = NoAutenticadoException.class)
    public Long verificarMfa(String desafio, String codigo) {
        Long id = jwtUtil.validarDesafioMfaGrupo(desafio);
        UsuarioGrupo u = usuarioRepository.findById(id).orElse(null);
        LocalDateTime ahora = LocalDateTime.now();
        GrupoEmpresa grupo = u == null ? null : grupoRepository.findById(u.getGrupoId()).orElse(null);
        if (u == null || !u.isActivo() || grupo == null || !grupo.isActivo() || estaBloqueado(u, ahora)
                || u.getMfaSecreto() == null) {
            auditoria.registrar(null, AccionPlataforma.GRUPO_MFA, null, false,
                    "usuarioGrupo=" + id + "; motivo=cuenta no disponible");
            throw new NoAutenticadoException(CODIGO_INVALIDO);
        }
        OptionalLong paso = totpService.verificar(u.getMfaSecreto(), codigo, u.getMfaUltimoPaso(), Instant.now());
        if (paso.isEmpty()) {
            auditoria.registrar(null, AccionPlataforma.GRUPO_MFA, null, false,
                    "usuarioGrupo=" + id + "; motivo=código incorrecto o ya usado");
            registrarFallo(u, ahora);
            throw new NoAutenticadoException(CODIGO_INVALIDO);
        }
        u.setMfaUltimoPaso(paso.getAsLong());
        u.setMfaActivo(true);
        u.setUltimoAcceso(ahora);
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        auditoria.registrar(null, AccionPlataforma.GRUPO_MFA, null, true,
                "usuarioGrupo=" + id + "; correo=" + u.getCorreo());
        return u.getId();
    }

    /**
     * Indica si la cuenta sigue bloqueada.
     *
     * @param u     cuenta de dueño
     * @param ahora momento actual
     * @return {@code true} si el bloqueo no ha terminado
     */
    private static boolean estaBloqueado(UsuarioGrupo u, LocalDateTime ahora) {
        return u.getBloqueadoHasta() != null && u.getBloqueadoHasta().isAfter(ahora);
    }

    /**
     * Suma un fallo (de clave o de código) y bloquea la cuenta al llegar al máximo de intentos seguidos.
     *
     * @param u     cuenta que falló
     * @param ahora momento del intento
     */
    private void registrarFallo(UsuarioGrupo u, LocalDateTime ahora) {
        int fallos = u.getIntentosFallidos() + 1;
        if (fallos >= sesionProperties.maxIntentos()) {
            u.setIntentosFallidos(0);
            u.setBloqueadoHasta(ahora.plusMinutes(sesionProperties.bloqueoMinutos()));
            auditoria.registrar(null, AccionPlataforma.GRUPO_LOGIN, null, false,
                    "usuarioGrupo=" + u.getId() + "; cuenta bloqueada " + sesionProperties.bloqueoMinutos()
                            + " min tras " + fallos + " intentos");
        } else {
            u.setIntentosFallidos(fallos);
        }
    }
}
