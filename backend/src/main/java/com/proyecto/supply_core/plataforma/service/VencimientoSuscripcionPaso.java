package com.proyecto.supply_core.plataforma.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.TipoAvisoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.AvisoSuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.repository.RefreshTokenRepository;

/**
 * Revisión diaria del vencimiento de UNA empresa (spec 061). Debe llamarse dentro de
 * {@code EmpresaContexto.como(empresaId, ...)}: el aviso a los administradores de la empresa se entrega en su propio
 * contexto (la consola nunca lee tablas de negocio). Es idempotente: cada aviso se anota en {@code aviso_suscripcion}
 * con un único (empresa, vencimiento, tipo, día), así que correrlo dos veces el mismo día no repite nada. Bloquea la
 * suscripción y recalcula la acción bajo bloqueo (pudo pagar mientras tanto).
 */
@Service
public class VencimientoSuscripcionPaso {

    private static final Logger log = LoggerFactory.getLogger(VencimientoSuscripcionPaso.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SuscripcionRepository suscripcionRepository;
    private final AvisoSuscripcionRepository avisoRepository;
    private final NotificacionService notificacionService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccesoEmpresaService accesoEmpresa;
    private final PlataformaAuditoriaService auditoria;
    private final Clock reloj;

    /**
     * @param suscripcionRepository  suscripciones (con bloqueo)
     * @param avisoRepository        avisos ya enviados
     * @param notificacionService    bandeja y correo de los administradores
     * @param refreshTokenRepository sesiones renovables que se cortan al suspender
     * @param accesoEmpresa          memoria de acceso que se limpia al suspender
     * @param auditoria              auditoría global
     */
    @Autowired
    public VencimientoSuscripcionPaso(SuscripcionRepository suscripcionRepository,
            AvisoSuscripcionRepository avisoRepository, NotificacionService notificacionService,
            RefreshTokenRepository refreshTokenRepository, AccesoEmpresaService accesoEmpresa,
            PlataformaAuditoriaService auditoria) {
        this(suscripcionRepository, avisoRepository, notificacionService, refreshTokenRepository, accesoEmpresa,
                auditoria, Clock.systemDefaultZone());
    }

    /**
     * Igual que el constructor público, con el reloj a la vista para las pruebas.
     *
     * @param suscripcionRepository  suscripciones
     * @param avisoRepository        avisos
     * @param notificacionService    notificaciones
     * @param refreshTokenRepository sesiones renovables
     * @param accesoEmpresa          memoria de acceso
     * @param auditoria              auditoría global
     * @param reloj                  reloj para la hora de la suspensión
     */
    VencimientoSuscripcionPaso(SuscripcionRepository suscripcionRepository,
            AvisoSuscripcionRepository avisoRepository, NotificacionService notificacionService,
            RefreshTokenRepository refreshTokenRepository, AccesoEmpresaService accesoEmpresa,
            PlataformaAuditoriaService auditoria, Clock reloj) {
        this.suscripcionRepository = suscripcionRepository;
        this.avisoRepository = avisoRepository;
        this.notificacionService = notificacionService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.accesoEmpresa = accesoEmpresa;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /**
     * Revisa el vencimiento de la empresa y hace lo que toque hoy: avisar antes de vencer, avisar cada día de gracia o
     * suspender por falta de pago. Nunca suspende sin un aviso de gracia previo.
     *
     * @param empresaId empresa (el contexto de empresa ya debe estar fijado)
     * @param hoy       día que se revisa
     * @return lo que se hizo ({@link Accion#NADA} si no había nada que hacer o ya estaba hecho)
     */
    @Transactional
    public Accion revisar(Long empresaId, LocalDate hoy) {
        Suscripcion s = suscripcionRepository.bloquearPorEmpresa(empresaId).orElse(null);
        if (s == null || s.getVenceEn() == null) {
            return Accion.NADA;
        }
        LocalDate vence = s.getVenceEn();
        boolean previo = avisoRepository.existsByEmpresaIdAndVenceEnAndTipo(empresaId, vence,
                TipoAvisoSuscripcion.POR_VENCER);
        LocalDate primerGracia = avisoRepository.primerDia(empresaId, vence, TipoAvisoSuscripcion.GRACIA).orElse(null);
        boolean graciaHoy = avisoRepository.existsByEmpresaIdAndVenceEnAndTipoAndDia(empresaId, vence,
                TipoAvisoSuscripcion.GRACIA, hoy);
        Accion accion = ReglaVencimiento.accion(s.getEstado(), vence, hoy, previo, primerGracia, graciaHoy);
        switch (accion) {
            case AVISO_PREVIO -> {
                return avisar(s, hoy, TipoAvisoSuscripcion.POR_VENCER, EventoNotificacion.SUSCRIPCION_POR_VENCER,
                        textoPrevio(s)) ? accion : Accion.NADA;
            }
            case AVISO_GRACIA -> {
                LocalDate primero = primerGracia == null ? hoy : primerGracia;
                return avisar(s, hoy, TipoAvisoSuscripcion.GRACIA, EventoNotificacion.SUSCRIPCION_EN_GRACIA,
                        textoGracia(s, primero)) ? accion : Accion.NADA;
            }
            case SUSPENDER -> {
                return suspender(s, hoy) ? accion : Accion.NADA;
            }
            default -> {
                return Accion.NADA;
            }
        }
    }

    /**
     * Anota el aviso y, si era nuevo, lo entrega a los administradores de la empresa.
     *
     * @param s       suscripción bloqueada
     * @param hoy     día del aviso
     * @param tipo    tipo de aviso
     * @param evento  evento de notificación
     * @param mensaje texto del aviso
     * @return {@code true} si se envió; {@code false} si otra instancia ya lo había anotado
     */
    private boolean avisar(Suscripcion s, LocalDate hoy, TipoAvisoSuscripcion tipo, EventoNotificacion evento,
            String mensaje) {
        Long empresaId = s.getEmpresaId();
        if (avisoRepository.anotarSiNoExiste(empresaId, s.getVenceEn(), tipo.name(), hoy) == 0) {
            return false;
        }
        int destinatarios = notificacionService.notificarRol(Roles.ADMIN_SISTEMA, evento, mensaje);
        avisoRepository.fijarDestinatarios(empresaId, s.getVenceEn(), tipo.name(), hoy, destinatarios);
        auditoria.registrar(null, AccionPlataforma.SUSCRIPCION_AVISO, empresaId, true,
                "tipo=" + tipo + "; vence=" + s.getVenceEn() + "; destinatarios=" + destinatarios);
        return true;
    }

    /**
     * Suspende la empresa por falta de pago: estado, marca automática, sesiones cortadas, aviso a los administradores
     * y auditoría sin usuario.
     *
     * @param s   suscripción bloqueada
     * @param hoy día de la suspensión
     * @return {@code true} si suspendió; {@code false} si otra instancia ya lo había hecho
     */
    private boolean suspender(Suscripcion s, LocalDate hoy) {
        Long empresaId = s.getEmpresaId();
        if (avisoRepository.anotarSiNoExiste(empresaId, s.getVenceEn(), TipoAvisoSuscripcion.SUSPENSION.name(),
                hoy) == 0) {
            return false;
        }
        LocalDateTime ahora = LocalDateTime.now(reloj);
        EstadoSuscripcion antes = s.getEstado();
        s.setEstado(EstadoSuscripcion.SUSPENDIDA);
        s.setMotivoEstado("Suspendida por falta de pago: venció el " + FECHA.format(s.getVenceEn()));
        s.setSuspensionAutomatica(true);
        s.setActualizadaEn(ahora);
        suscripcionRepository.save(s);
        refreshTokenRepository.revocarDeEmpresa(empresaId, ahora);
        int destinatarios = notificacionService.notificarRol(Roles.ADMIN_SISTEMA,
                EventoNotificacion.SUSCRIPCION_SUSPENDIDA, "Suspendimos el servicio de tu empresa por falta de pago. "
                        + "Comunícate con Ferrexia para reactivarlo.");
        avisoRepository.fijarDestinatarios(empresaId, s.getVenceEn(), TipoAvisoSuscripcion.SUSPENSION.name(), hoy,
                destinatarios);
        invalidarDespuesDelCommit(empresaId);
        auditoria.registrar(null, AccionPlataforma.SUSCRIPCION_SUSPENDER_AUTO, empresaId, true,
                antes + " -> SUSPENDIDA; vence=" + s.getVenceEn() + "; destinatarios=" + destinatarios);
        log.info("Empresa {} suspendida por falta de pago (venció el {})", empresaId, s.getVenceEn());
        return true;
    }

    /**
     * @param s suscripción
     * @return texto del aviso previo ("prueba" si todavía está en prueba)
     */
    private static String textoPrevio(Suscripcion s) {
        String fecha = FECHA.format(s.getVenceEn());
        return s.getEstado() == EstadoSuscripcion.PRUEBA
                ? "Tu periodo de prueba en Ferrexia termina el " + fecha
                        + ". Registra tu pago antes de esa fecha para no perder el servicio."
                : "Tu suscripción a Ferrexia vence el " + fecha
                        + ". Registra tu pago antes de esa fecha para no perder el servicio.";
    }

    /**
     * @param s              suscripción
     * @param primerAvisoDia día del primer aviso de gracia (hoy si es el primero)
     * @return texto del aviso de gracia, con el último día para pagar y el día de la suspensión
     */
    private static String textoGracia(Suscripcion s, LocalDate primerAvisoDia) {
        LocalDate suspende = ReglaVencimiento.limiteSuspension(s.getVenceEn(), primerAvisoDia);
        String que = s.getEstado() == EstadoSuscripcion.PRUEBA ? "Tu periodo de prueba terminó el "
                : "Tu suscripción venció el ";
        return que + FECHA.format(s.getVenceEn()) + ". Tienes hasta el " + FECHA.format(suspende.minusDays(1))
                + " para pagar; el " + FECHA.format(suspende) + " se suspende el servicio.";
    }

    /**
     * Limpia la memoria de acceso cuando la transacción ya terminó (si no hay transacción, en el acto).
     *
     * @param empresaId empresa
     */
    private void invalidarDespuesDelCommit(Long empresaId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accesoEmpresa.invalidar(empresaId);
                }
            });
        } else {
            accesoEmpresa.invalidar(empresaId);
        }
    }
}
