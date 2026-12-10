package com.proyecto.supply_core.plataforma.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion;

/**
 * Proceso diario de vencimientos (spec 061): cada madrugada (06:30 por defecto) recorre las suscripciones con
 * vencimiento en PRUEBA, ACTIVA o MOROSA y deja que {@link VencimientoSuscripcionPaso} avise o suspenda. Las empresas
 * sin vencimiento quedan fuera. La hora se cambia con {@code app.plataforma.vencimientos-cron}; {@code "-"} lo apaga.
 */
@Component
public class VencimientoSuscripcionJob {

    private static final Logger log = LoggerFactory.getLogger(VencimientoSuscripcionJob.class);
    private static final Set<EstadoSuscripcion> ESTADOS_QUE_ENTRAN = Set.of(EstadoSuscripcion.PRUEBA,
            EstadoSuscripcion.ACTIVA, EstadoSuscripcion.MOROSA);

    private final SuscripcionRepository suscripcionRepository;
    private final VencimientoSuscripcionPaso paso;
    private final Clock reloj;

    /**
     * @param suscripcionRepository suscripciones a recorrer
     * @param paso                  revisión de una empresa
     */
    @Autowired
    public VencimientoSuscripcionJob(SuscripcionRepository suscripcionRepository, VencimientoSuscripcionPaso paso) {
        this(suscripcionRepository, paso, Clock.systemDefaultZone());
    }

    /**
     * Igual que el constructor público, con el reloj a la vista para las pruebas.
     *
     * @param suscripcionRepository suscripciones
     * @param paso                  revisión de una empresa
     * @param reloj                 reloj para "hoy"
     */
    VencimientoSuscripcionJob(SuscripcionRepository suscripcionRepository, VencimientoSuscripcionPaso paso,
            Clock reloj) {
        this.suscripcionRepository = suscripcionRepository;
        this.paso = paso;
        this.reloj = reloj;
    }

    /**
     * Revisa cada empresa con su propio contexto. Un error en una empresa se registra y no impide revisar las demás.
     */
    @Scheduled(cron = "${app.plataforma.vencimientos-cron:0 30 6 * * *}")
    public void revisar() {
        List<Suscripcion> suscripciones;
        try {
            suscripciones = EmpresaContexto
                    .sinEmpresa(() -> suscripcionRepository.findByVenceEnIsNotNullAndEstadoIn(ESTADOS_QUE_ENTRAN));
        } catch (RuntimeException e) {
            log.error("No se pudo listar las suscripciones para revisar vencimientos: {}", e.getMessage(), e);
            return;
        }
        LocalDate hoy = LocalDate.now(reloj);
        int avisadas = 0;
        int suspendidas = 0;
        for (Long empresaId : suscripciones.stream().map(Suscripcion::getEmpresaId).toList()) {
            try {
                Accion hecha = EmpresaContexto.como(empresaId, () -> paso.revisar(empresaId, hoy));
                if (hecha == Accion.SUSPENDER) {
                    suspendidas++;
                } else if (hecha != Accion.NADA) {
                    avisadas++;
                }
            } catch (RuntimeException e) {
                log.error("Falló la revisión de vencimiento de la empresa {}: {}", empresaId, e.getMessage(), e);
            }
        }
        if (avisadas + suspendidas > 0) {
            log.info("Vencimientos de suscripción: {} aviso(s), {} suspensión(es)", avisadas, suspendidas);
        }
    }
}
