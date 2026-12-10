package com.proyecto.supply_core.plataforma.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.FijarVencimiento;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.SuscripcionResponse;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.Situacion;
import com.proyecto.supply_core.plataforma.repository.PagoSuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.security.context.PlataformaActual;

/**
 * Suscripción de una empresa vista desde la consola: su vencimiento, su situación y el vencimiento fijado a mano
 * (spec 061). Solo toca tablas de la plataforma.
 */
@Service
public class SuscripcionPlataformaService {

    private final SuscripcionRepository suscripcionRepository;
    private final PagoSuscripcionRepository pagoRepository;
    private final EmpresaRepository empresaRepository;
    private final PlataformaAuditoriaService auditoria;
    private final Clock reloj;

    /**
     * @param suscripcionRepository suscripciones
     * @param pagoRepository        pagos (último recibido)
     * @param empresaRepository     empresas (existencia)
     * @param auditoria             auditoría global
     */
    @Autowired
    public SuscripcionPlataformaService(SuscripcionRepository suscripcionRepository,
            PagoSuscripcionRepository pagoRepository, EmpresaRepository empresaRepository,
            PlataformaAuditoriaService auditoria) {
        this(suscripcionRepository, pagoRepository, empresaRepository, auditoria, Clock.systemDefaultZone());
    }

    /**
     * Igual que el constructor público, con el reloj a la vista para las pruebas.
     *
     * @param suscripcionRepository suscripciones
     * @param pagoRepository        pagos
     * @param empresaRepository     empresas
     * @param auditoria             auditoría global
     * @param reloj                 reloj para "hoy"
     */
    SuscripcionPlataformaService(SuscripcionRepository suscripcionRepository,
            PagoSuscripcionRepository pagoRepository, EmpresaRepository empresaRepository,
            PlataformaAuditoriaService auditoria, Clock reloj) {
        this.suscripcionRepository = suscripcionRepository;
        this.pagoRepository = pagoRepository;
        this.empresaRepository = empresaRepository;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /**
     * Suscripción de la empresa con su situación frente al vencimiento.
     *
     * @param empresaId empresa
     * @return estado, fechas, situación, último día de gracia y días que faltan
     * @throws NoEncontradoException 404 si la empresa o su suscripción no existen
     */
    @Transactional(readOnly = true)
    public SuscripcionResponse obtener(Long empresaId) {
        empresaRepository.findById(empresaId).orElseThrow(() -> new NoEncontradoException("Empresa", empresaId));
        Suscripcion s = suscripcionRepository.findByEmpresaId(empresaId)
                .orElseThrow(() -> new NoEncontradoException("Suscripción de la empresa", empresaId));
        return respuesta(s);
    }

    /**
     * Fija el vencimiento a mano (acuerdos, cortesías, empresas antiguas). No cambia el estado de la suscripción.
     *
     * @param empresaId empresa
     * @param req       nuevo vencimiento y motivo
     * @return suscripción actualizada
     * @throws NoEncontradoException 404 si la empresa o su suscripción no existen
     * @throws NegocioException      409 {@code SUSCRIPCION_CANCELADA} si la suscripción está cancelada
     */
    @Transactional
    public SuscripcionResponse fijarVencimiento(Long empresaId, FijarVencimiento req) {
        empresaRepository.findById(empresaId).orElseThrow(() -> new NoEncontradoException("Empresa", empresaId));
        Suscripcion s = suscripcionRepository.bloquearPorEmpresa(empresaId)
                .orElseThrow(() -> new NoEncontradoException("Suscripción de la empresa", empresaId));
        if (s.getEstado() == EstadoSuscripcion.CANCELADA) {
            throw new NegocioException("SUSCRIPCION_CANCELADA", "No se fija el vencimiento de una suscripción cancelada");
        }
        LocalDate antes = s.getVenceEn();
        s.setVenceEn(req.venceEn());
        s.setActualizadaEn(LocalDateTime.now(reloj));
        suscripcionRepository.save(s);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.SUSCRIPCION_VENCIMIENTO, empresaId, true,
                "vence " + antes + " -> " + req.venceEn() + "; motivo=" + req.motivo().trim());
        return respuesta(s);
    }

    /**
     * @param s suscripción
     * @return respuesta con la situación calculada con el reloj
     */
    private SuscripcionResponse respuesta(Suscripcion s) {
        LocalDate hoy = LocalDate.now(reloj);
        Situacion situacion = ReglaVencimiento.situacion(s.getEstado(), s.getVenceEn(), hoy);
        LocalDate gracia = s.getVenceEn() == null ? null : ReglaVencimiento.graciaHasta(s.getVenceEn());
        Long dias = s.getVenceEn() == null ? null : ChronoUnit.DAYS.between(hoy, s.getVenceEn());
        LocalDate ultimoPago = pagoRepository
                .findTopByEmpresaIdAndEstadoOrderByRecibidoEnDescIdDesc(s.getEmpresaId(), EstadoPagoSuscripcion.RECIBIDO)
                .map(p -> p.getFechaPago()).orElse(null);
        return new SuscripcionResponse(s.getEstado(), s.getInicioPeriodo(), s.getDiasPrueba(), s.getVenceEn(), situacion,
                gracia, dias, s.isSuspensionAutomatica(), ultimoPago);
    }
}
