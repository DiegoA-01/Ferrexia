package com.proyecto.supply_core.security.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NoAutenticadoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.grupo.service.DuenoVinculos;
import com.proyecto.supply_core.notificacion.email.EmailClient;
import com.proyecto.supply_core.security.entity.RecuperacionPassword;
import com.proyecto.supply_core.security.repository.RecuperacionPasswordRepository;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Recuperación de una contraseña olvidada con un token de un solo uso enviado por correo.
 * <p>El valor del token es aleatorio (256 bits) y en la base solo queda su hash. Pedirlo nunca revela si el correo
 * existe: responde igual en todos los casos. Al usarlo se cambia la clave, se levanta el bloqueo de la cuenta y se
 * cortan todas sus sesiones. Un token nuevo deja sin efecto los anteriores.</p>
 */
@Service
public class RecuperacionPasswordService {

    private static final Logger log = LoggerFactory.getLogger(RecuperacionPasswordService.class);
    /** Mensaje único para cualquier token que no sirva (no se explica el motivo). */
    public static final String TOKEN_INVALIDO ="El enlace de recuperación no es válido o ya venció";
    /** Segundos mínimos entre dos pedidos de un mismo usuario (frena el correo masivo a un tercero). */
    private static final long ESPERA_ENTRE_PEDIDOS_SEGUNDOS = 60;

    private final RecuperacionPasswordRepository repository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final SesionUsuarioService sesiones;
    private final AuditoriaService auditoriaService;
    private final EmailClient emailClient;
    private final DuenoVinculos duenoVinculos;
    private final PlatformTransactionManager transactionManager;
    private final long vigenciaMinutos;
    private final SecureRandom azar = new SecureRandom();

    /**
     * @param repository         tokens de recuperación
     * @param usuarioRepository  usuarios de la empresa del contexto
     * @param passwordEncoder    hash BCrypt de la clave nueva
     * @param sesiones           corte de las sesiones al cambiar la clave
     * @param auditoriaService   registro de lo pedido y lo usado
     * @param emailClient        envío del token
     * @param duenoVinculos      si el usuario del token es el interno de un dueño (spec 065)
     * @param transactionManager transacciones para el job de limpieza
     * @param vigenciaMinutos    minutos que sirve un token ({@code app.sesion.recuperacion-minutos})
     */
    public RecuperacionPasswordService(RecuperacionPasswordRepository repository, UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder, SesionUsuarioService sesiones, AuditoriaService auditoriaService,
            EmailClient emailClient, DuenoVinculos duenoVinculos, PlatformTransactionManager transactionManager,
            @Value("${app.sesion.recuperacion-minutos:30}") long vigenciaMinutos) {
        this.repository = repository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.sesiones = sesiones;
        this.auditoriaService = auditoriaService;
        this.emailClient = emailClient;
        this.duenoVinculos = duenoVinculos;
        this.transactionManager = transactionManager;
        this.vigenciaMinutos = vigenciaMinutos;
    }

    /**
     * Crea el token y lo envía por correo si el usuario existe y está activo. No dice si existe: quien llama
     * responde siempre lo mismo. Debe correr dentro de la empresa del código recibido.
     *
     * @param correo correo escrito por quien olvidó la clave
     */
    @Transactional
    public void solicitar(String correo) {
        String limpio = correo.trim().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(limpio).orElse(null);
        LocalDateTime ahora = LocalDateTime.now();
        if (usuario == null || !usuario.isActivo()) {
            auditoriaService.fallo(null, AccionAuditoria.PASSWORD_RECUPERAR_PEDIR, EntidadAuditada.USUARIO, null,
                    "correo=" + limpio + "; motivo=" + (usuario == null ? "correo no registrado" : "cuenta inactiva"));
            return;
        }
        if (usuarioRepository.contarVinculosDeGrupo(usuario.getId()) > 0) {
            // el usuario interno de un dueño no tiene clave propia: su recuperación va por la cuenta de dueño (spec 065)
            auditoriaService.fallo(null, AccionAuditoria.PASSWORD_RECUPERAR_PEDIR, EntidadAuditada.USUARIO, usuario.getId(),
                    "correo=" + limpio + "; motivo=usuario interno de un dueño");
            return;
        }
        if (usuario.getTipoCredencial() == com.proyecto.supply_core.usuario.enums.TipoCredencial.PIN) {
            // el PIN del personal lo restablece su jefe (spec 022, D10): no se manda correo
            auditoriaService.fallo(null, AccionAuditoria.PASSWORD_RECUPERAR_PEDIR, EntidadAuditada.USUARIO, usuario.getId(),
                    "correo=" + limpio + "; motivo=entra con PIN");
            return;
        }
        if (repository.existsByUsuarioIdAndCreadoEnAfter(usuario.getId(),
                ahora.minusSeconds(ESPERA_ENTRE_PEDIDOS_SEGUNDOS))) {
            return; // acaba de pedirlo: no se manda otro correo
        }
        repository.cerrarPendientes(usuario.getId(), ahora);

        byte[] bytes = new byte[32];
        azar.nextBytes(bytes);
        String valor = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RecuperacionPassword r = new RecuperacionPassword();
        r.setUsuarioId(usuario.getId());
        r.setTokenHash(RefreshTokenService.hash(valor));
        r.setExpiraEn(ahora.plusMinutes(vigenciaMinutos));
        repository.save(r);
        auditoriaService.exitoDe(usuario.getId(), AccionAuditoria.PASSWORD_RECUPERAR_PEDIR, EntidadAuditada.USUARIO,
                usuario.getId(), "correo=" + limpio);

        String destino = usuario.getCorreo();
        String texto = "Hola " + usuario.getNombreCompleto() + ", recibimos una solicitud para restablecer tu "
                + "contraseña de Supply-Core. Tu código de recuperación (sirve una sola vez y vence en "
                + vigenciaMinutos + " minutos) es: " + valor + " . Si no fuiste tú, ignora este mensaje: "
                + "tu contraseña sigue igual.";
        despuesDelCommit(() -> enviar(destino, texto));
    }

    /**
     * "Olvidé mi contraseña" de un dueño (spec 065): crea el token con el usuario interno de la sede (que es el que lleva
     * la empresa) y lo manda al correo de la cuenta de dueño. La cuenta ya la verificó quien llama (existe, está activa y
     * su grupo también). Guarda la misma espera entre pedidos que {@link #solicitar}. Debe correr dentro de la empresa de
     * esa sede.
     *
     * @param usuarioInternoId usuario interno del dueño en la sede (dueño del token)
     * @param correo           correo de la cuenta de dueño (destino del mensaje)
     * @param nombre           nombre de la cuenta de dueño (para el saludo)
     */
    @Transactional
    public void solicitarParaDueno(Long usuarioInternoId, String correo, String nombre) {
        LocalDateTime ahora = LocalDateTime.now();
        if (repository.existsByUsuarioIdAndCreadoEnAfter(usuarioInternoId,
                ahora.minusSeconds(ESPERA_ENTRE_PEDIDOS_SEGUNDOS))) {
            return; // acaba de pedirlo: no se manda otro correo
        }
        repository.cerrarPendientes(usuarioInternoId, ahora);
        byte[] bytes = new byte[32];
        azar.nextBytes(bytes);
        String valor = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RecuperacionPassword r = new RecuperacionPassword();
        r.setUsuarioId(usuarioInternoId);
        r.setTokenHash(RefreshTokenService.hash(valor));
        r.setExpiraEn(ahora.plusMinutes(vigenciaMinutos));
        repository.save(r);
        auditoriaService.exitoDe(usuarioInternoId, AccionAuditoria.PASSWORD_RECUPERAR_PEDIR, EntidadAuditada.USUARIO,
                usuarioInternoId, "correo=" + correo + "; cuenta de dueño");
        String texto = "Hola " + nombre + ", recibimos una solicitud para restablecer tu "
                + "contraseña de Supply-Core. Tu código de recuperación (sirve una sola vez y vence en "
                + vigenciaMinutos + " minutos) es: " + valor + " . Si no fuiste tú, ignora este mensaje: "
                + "tu contraseña sigue igual.";
        despuesDelCommit(() -> enviar(correo, texto));
    }

    /**
     * Cambia la clave con el token recibido por correo. Debe correr dentro de la empresa del código recibido. Si el
     * token es de un dueño (su usuario interno está vinculado a una cuenta), valida y consume el token pero <b>no</b> toca
     * la clave del usuario interno (no tiene): devuelve el id de la cuenta para que quien llama fije su clave y corte
     * las sesiones de todas sus sedes, fuera de esta transacción.
     *
     * @param token         valor recibido por correo
     * @param passwordNueva contraseña nueva ya validada
     * @return el id de la cuenta de dueño si el token era de un dueño; {@code null} si era de un usuario normal
     * @throws NoAutenticadoException si el token no existe, ya se usó, venció o la cuenta está inactiva
     */
    @Transactional
    public Long restablecer(String token, String passwordNueva) {
        LocalDateTime ahora = LocalDateTime.now();
        RecuperacionPassword r = repository.findByTokenHash(RefreshTokenService.hash(token.trim()))
                .orElseThrow(() -> new NoAutenticadoException(TOKEN_INVALIDO));
        if (r.getUsadoEn() != null || r.getExpiraEn().isBefore(ahora)) {
            throw new NoAutenticadoException(TOKEN_INVALIDO);
        }
        Usuario usuario = usuarioRepository.findWithRolesById(r.getUsuarioId()).orElse(null);
        if (usuario == null || !usuario.isActivo()) {
            throw new NoAutenticadoException(TOKEN_INVALIDO);
        }
        Long cuentaDueno = duenoVinculos.cuentaDe(usuario.getId(), usuario.getEmpresaId()).orElse(null);
        if (cuentaDueno != null) {
            if (!com.proyecto.supply_core.usuario.validation.ReglasCredencial.esFuerte(passwordNueva)) {
                throw new com.proyecto.supply_core.common.exception.ParametroInvalidoException(
                        com.proyecto.supply_core.usuario.validation.ReglasCredencial.MENSAJE_FUERTE);
            }
            repository.cerrarPendientes(usuario.getId(), ahora);
            auditoriaService.exitoDe(usuario.getId(), AccionAuditoria.PASSWORD_RECUPERAR_USAR, EntidadAuditada.USUARIO,
                    usuario.getId(), "correo=" + usuario.getCorreo() + "; cuenta de dueño");
            return cuentaDueno;
        }
        if (com.proyecto.supply_core.usuario.validation.ReglasCredencial.administra(usuario.codigosRoles(), usuario.getId(),
                usuario.getEmpresaId()) && !com.proyecto.supply_core.usuario.validation.ReglasCredencial.esFuerte(passwordNueva)) {
            throw new com.proyecto.supply_core.common.exception.ParametroInvalidoException(
                    com.proyecto.supply_core.usuario.validation.ReglasCredencial.MENSAJE_FUERTE);
        }
        usuario.setHashPassword(passwordEncoder.encode(passwordNueva));
        usuario.setTipoCredencial(com.proyecto.supply_core.usuario.enums.TipoCredencial.CLAVE);
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        repository.cerrarPendientes(usuario.getId(), ahora);
        sesiones.revocarSesiones(usuario);
        // nunca se audita la contraseña ni el token, solo el hecho
        auditoriaService.exitoDe(usuario.getId(), AccionAuditoria.PASSWORD_RECUPERAR_USAR, EntidadAuditada.USUARIO,
                usuario.getId(), "correo=" + usuario.getCorreo());
        return null;
    }

    /** Borra cada noche los tokens vencidos hace más de un día. */
    @Scheduled(cron = "0 45 3 * * *")
    public void limpiarVencidos() {
        // los tokens llevan empresa pero el job barre todas: trabaja sin empresa
        int borrados = EmpresaContexto.sinEmpresa(() -> new TransactionTemplate(transactionManager)
                .execute(estado -> repository.borrarVencidos(LocalDateTime.now().minusDays(1))));
        if (borrados > 0) {
            log.info("Tokens de recuperación vencidos eliminados: {}", borrados);
        }
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Ejecuta la acción al confirmarse la transacción (si no hay transacción, de inmediato).
     *
     * @param accion acción a ejecutar
     */
    private static void despuesDelCommit(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /** Envía al confirmar la transacción. */
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });
        } else {
            accion.run();
        }
    }

    /**
     * Envía el correo; si falla solo queda en el log, para no revelar nada a quien lo pidió.
     *
     * @param destino correo del usuario
     * @param texto   cuerpo
     */
    private void enviar(String destino, String texto) {
        try {
            emailClient.enviar(destino, "Supply-Core: recupera tu contraseña", texto);
        } catch (RuntimeException e) {
            log.error("No se pudo enviar el correo de recuperación a {}: {}", destino, e.getMessage());
        }
    }
}
