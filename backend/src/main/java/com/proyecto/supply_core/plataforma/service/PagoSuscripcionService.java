package com.proyecto.supply_core.plataforma.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.AnularPago;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.CambioEstadoPago;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.PagoNuevo;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.PagoResponse;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.ResumenPagos;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.TotalEstado;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.VistaPrevia;
import com.proyecto.supply_core.plataforma.entity.PagoSuscripcion;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.entity.UsuarioPlataforma;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.MetodoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.PagoSuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.PagoSuscripcionRepository.TotalPorEstado;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.UsuarioPlataformaRepository;
import com.proyecto.supply_core.security.context.PlataformaActual;

/**
 * Pagos de la suscripción de las empresas (spec 061). Solo se registran (no hay pasarela). Un pago no se edita: se
 * anula con motivo. Solo un pago RECIBIDO extiende {@code suscripcion.vence_en}; Java calcula las fechas
 * ({@link CalculoPeriodo}) y los totales ({@link BigDecimal}).
 * <p>Registrar, recibir y anular bloquean la fila de {@code suscripcion} de la empresa antes de leer el vencimiento,
 * en ese mismo orden, para que dos pagos o el proceso diario no se pisen. Todo queda en la auditoría global.</p>
 */
@Service
public class PagoSuscripcionService {

    private static final Set<EstadoPagoSuscripcion> ESTADOS_AL_REGISTRAR = Set.of(EstadoPagoSuscripcion.PENDIENTE,
            EstadoPagoSuscripcion.EN_PROCESO, EstadoPagoSuscripcion.RECIBIDO);

    private final PagoSuscripcionRepository pagoRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final EmpresaRepository empresaRepository;
    private final UsuarioPlataformaRepository usuarioPlataformaRepository;
    private final AccesoEmpresaService accesoEmpresa;
    private final PlataformaAuditoriaService auditoria;
    private final Clock reloj;

    /**
     * @param pagoRepository              pagos
     * @param suscripcionRepository       suscripciones (con bloqueo)
     * @param empresaRepository           empresas (nombre y existencia)
     * @param usuarioPlataformaRepository quién registró cada pago
     * @param accesoEmpresa               memoria de acceso que se limpia al cambiar el estado
     * @param auditoria                   auditoría global
     */
    @Autowired
    public PagoSuscripcionService(PagoSuscripcionRepository pagoRepository,
            SuscripcionRepository suscripcionRepository, EmpresaRepository empresaRepository,
            UsuarioPlataformaRepository usuarioPlataformaRepository, AccesoEmpresaService accesoEmpresa,
            PlataformaAuditoriaService auditoria) {
        this(pagoRepository, suscripcionRepository, empresaRepository, usuarioPlataformaRepository, accesoEmpresa,
                auditoria, Clock.systemDefaultZone());
    }

    /**
     * Igual que el constructor público, con el reloj a la vista para las pruebas.
     *
     * @param pagoRepository              pagos
     * @param suscripcionRepository       suscripciones (con bloqueo)
     * @param empresaRepository           empresas
     * @param usuarioPlataformaRepository usuarios de la plataforma
     * @param accesoEmpresa               memoria de acceso
     * @param auditoria                   auditoría global
     * @param reloj                       reloj para "hoy" (se cambia en las pruebas)
     */
    PagoSuscripcionService(PagoSuscripcionRepository pagoRepository, SuscripcionRepository suscripcionRepository,
            EmpresaRepository empresaRepository, UsuarioPlataformaRepository usuarioPlataformaRepository,
            AccesoEmpresaService accesoEmpresa, PlataformaAuditoriaService auditoria, Clock reloj) {
        this.pagoRepository = pagoRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.empresaRepository = empresaRepository;
        this.usuarioPlataformaRepository = usuarioPlataformaRepository;
        this.accesoEmpresa = accesoEmpresa;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /**
     * Registra un pago. Si llega RECIBIDO, extiende el vencimiento en el acto.
     *
     * @param req datos del pago
     * @return pago guardado
     * @throws NoEncontradoException      404 si la empresa o su suscripción no existen
     * @throws NegocioException           409 {@code SUSCRIPCION_CANCELADA} si la suscripción está cancelada
     * @throws ParametroInvalidoException 400 {@code REFERENCIA_OBLIGATORIA} (método distinto de efectivo sin
     *                                    referencia) o {@code ESTADO_INVALIDO} (ANULADO no se registra)
     */
    @Transactional
    public PagoResponse registrar(PagoNuevo req) {
        Empresa empresa = empresaRepository.findById(req.empresaId())
                .orElseThrow(() -> new NoEncontradoException("Empresa", req.empresaId()));
        Suscripcion s = bloquear(req.empresaId());
        if (s.getEstado() == EstadoSuscripcion.CANCELADA) {
            throw new NegocioException("SUSCRIPCION_CANCELADA", "A una suscripción cancelada no se le registran pagos");
        }
        if (!ESTADOS_AL_REGISTRAR.contains(req.estado())) {
            throw new ParametroInvalidoException("ESTADO_INVALIDO", "Un pago se registra PENDIENTE, EN_PROCESO o RECIBIDO");
        }
        String referencia = req.referencia() == null || req.referencia().isBlank() ? null : req.referencia().trim();
        if (referencia == null && req.metodo() != MetodoPagoSuscripcion.EFECTIVO) {
            throw new ParametroInvalidoException("REFERENCIA_OBLIGATORIA", "La referencia es obligatoria salvo en efectivo");
        }
        PagoSuscripcion p = new PagoSuscripcion();
        p.setEmpresaId(req.empresaId());
        p.setValor(req.valor());
        p.setMetodo(req.metodo());
        p.setReferencia(referencia);
        p.setEstado(req.estado() == EstadoPagoSuscripcion.RECIBIDO ? EstadoPagoSuscripcion.PENDIENTE : req.estado());
        p.setMeses(req.meses());
        p.setFechaPago(req.fechaPago());
        p.setNota(req.nota() == null || req.nota().isBlank() ? null : req.nota().trim());
        p.setRegistradoPor(PlataformaActual.usuario().id());
        if (req.estado() == EstadoPagoSuscripcion.RECIBIDO) {
            aplicar(p, s);
        }
        p = pagoRepository.saveAndFlush(p);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.PAGO_REGISTRAR, req.empresaId(), true,
                "empresa=" + req.empresaId() + "; valor=" + req.valor().toPlainString() + "; meses=" + req.meses()
                        + "; estado=" + p.getEstado());
        return PagoResponse.of(p, empresa.getNombreComercial(), PlataformaActual.usuario().nombre());
    }

    /**
     * Cambia el estado de un pago: PENDIENTE ⇄ EN_PROCESO y cualquiera de los dos a RECIBIDO (que extiende el
     * vencimiento).
     *
     * @param id  pago
     * @param req estado nuevo
     * @return pago actualizado
     * @throws NoEncontradoException 404 si el pago no existe
     * @throws NegocioException      409 {@code TRANSICION_INVALIDA} si el cambio no está permitido
     */
    @Transactional
    public PagoResponse cambiarEstado(Long id, CambioEstadoPago req) {
        Long empresaId = pagoRepository.empresaDe(id).orElseThrow(() -> new NoEncontradoException("Pago", id));
        Suscripcion s = bloquear(empresaId);
        PagoSuscripcion p = pagoRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Pago", id));
        EstadoPagoSuscripcion antes = p.getEstado();
        if (!antes.puedePasarA(req.estado())) {
            throw new NegocioException("TRANSICION_INVALIDA", "Un pago " + antes + " no puede pasar a " + req.estado());
        }
        if (req.estado() == EstadoPagoSuscripcion.RECIBIDO) {
            if (s.getEstado() == EstadoSuscripcion.CANCELADA) {
                throw new NegocioException("SUSCRIPCION_CANCELADA", "A una suscripción cancelada no se le registran pagos");
            }
            aplicar(p, s);
        } else {
            p.setEstado(req.estado());
        }
        p = pagoRepository.saveAndFlush(p);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.PAGO_ESTADO, empresaId, true,
                "pago=" + id + "; " + antes + " -> " + p.getEstado()
                        + (p.getPeriodoHasta() == null ? "" : "; vence=" + p.getPeriodoHasta()));
        return respuesta(p);
    }

    /**
     * Anula un pago con motivo. Un pago recibido solo se anula si es el último que extendió el vencimiento; entonces
     * el vencimiento vuelve al que había antes de él. No cambia el estado de la suscripción: si queda vencida, el
     * proceso diario la lleva por el ciclo normal. Si el pago anulado fue el que reactivó una empresa suspendida, la
     * empresa queda vencida (estado ACTIVA con el vencimiento viejo) y el proceso diario la suspende al día
     * siguiente, sin aviso nuevo.
     * <p>Primero lee solo el {@code empresa_id} del pago, bloquea la suscripción y después carga el pago, para que
     * un "recibir" concurrente no se aplique dos veces.</p>
     *
     * @param id  pago
     * @param req motivo
     * @return pago anulado
     * @throws NoEncontradoException 404 si el pago no existe
     * @throws NegocioException      409 {@code PAGO_ANULADO} si ya estaba anulado o {@code PAGO_NO_ES_EL_ULTIMO}
     *                               si es un pago recibido que no es el último
     */
    @Transactional
    public PagoResponse anular(Long id, AnularPago req) {
        Long empresaId = pagoRepository.empresaDe(id).orElseThrow(() -> new NoEncontradoException("Pago", id));
        Suscripcion s = bloquear(empresaId);
        PagoSuscripcion p = pagoRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Pago", id));
        if (p.getEstado() == EstadoPagoSuscripcion.ANULADO) {
            throw new NegocioException("PAGO_ANULADO", "El pago ya está anulado");
        }
        LocalDate venceAntes = s.getVenceEn();
        if (p.getEstado() == EstadoPagoSuscripcion.RECIBIDO) {
            boolean esElUltimo = pagoRepository
                    .findTopByEmpresaIdAndEstadoOrderByRecibidoEnDescIdDesc(empresaId, EstadoPagoSuscripcion.RECIBIDO)
                    .map(u -> u.getId().equals(id)).orElse(false);
            if (!esElUltimo || venceAntes == null || !venceAntes.equals(p.getPeriodoHasta())) {
                throw new NegocioException("PAGO_NO_ES_EL_ULTIMO",
                        "Anule primero los pagos posteriores o fije el vencimiento a mano");
            }
            s.setVenceEn(p.getVenceAnterior());
            s.setActualizadaEn(LocalDateTime.now(reloj));
            suscripcionRepository.save(s);
        }
        p.setEstado(EstadoPagoSuscripcion.ANULADO);
        p.setMotivoAnulacion(req.motivo().trim());
        p.setAnuladoEn(LocalDateTime.now(reloj));
        p = pagoRepository.saveAndFlush(p);
        auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.PAGO_ANULAR, empresaId, true,
                "pago=" + id + "; vence " + venceAntes + " -> " + s.getVenceEn() + "; motivo=" + req.motivo().trim());
        return respuesta(p);
    }

    /**
     * Qué periodo cubriría un pago de {@code meses} si se recibiera hoy. Es de solo lectura y usa la misma lógica que
     * {@code aplicar}, así lo que se ve antes de guardar coincide con lo que queda guardado.
     *
     * @param empresaId empresa
     * @param meses     meses que cubriría (1 a 120)
     * @return periodo y si reactivaría la empresa
     * @throws NoEncontradoException      404 si la empresa o su suscripción no existen
     * @throws ParametroInvalidoException 400 si los meses no están entre 1 y 120
     */
    @Transactional(readOnly = true)
    public VistaPrevia vistaPrevia(Long empresaId, int meses) {
        if (meses < 1 || meses > 120) {
            throw new ParametroInvalidoException("meses: debe estar entre 1 y 120 (máximo 10 años)");
        }
        empresaRepository.findById(empresaId).orElseThrow(() -> new NoEncontradoException("Empresa", empresaId));
        Suscripcion s = suscripcionRepository.findByEmpresaId(empresaId)
                .orElseThrow(() -> new NoEncontradoException("Suscripción de la empresa", empresaId));
        LocalDate hoy = LocalDate.now(reloj);
        var periodo = CalculoPeriodo.periodo(s, hoy, meses);
        return new VistaPrevia(periodo.desde(), periodo.hasta(), reactivaria(s, periodo.hasta(), hoy));
    }

    /**
     * Pagos con filtros opcionales, el más reciente primero.
     *
     * @param empresaId empresa ({@code null} = todas)
     * @param estado    estado ({@code null} = todos)
     * @param desde     fecha de pago mínima
     * @param hasta     fecha de pago máxima
     * @param pageable  página (se espera de 20 en 20)
     * @return página de pagos
     */
    @Transactional(readOnly = true)
    public PageResponse<PagoResponse> buscar(Long empresaId, EstadoPagoSuscripcion estado, LocalDate desde,
            LocalDate hasta, Pageable pageable) {
        Page<PagoSuscripcion> pagina = pagoRepository.buscar(empresaId, estado, desde, hasta, pageable);
        List<PagoResponse> contenido = armar(pagina.getContent());
        return new PageResponse<>(contenido, pagina.getNumber(), pagina.getSize(), pagina.getTotalElements(),
                pagina.getTotalPages());
    }

    /**
     * Totales por estado con los mismos filtros que {@link #buscar}. La base suma por estado; el total recibido lo
     * entrega Java en {@link BigDecimal}.
     *
     * @param empresaId empresa ({@code null} = todas)
     * @param estado    estado ({@code null} = todos)
     * @param desde     fecha de pago mínima
     * @param hasta     fecha de pago máxima
     * @return totales
     */
    @Transactional(readOnly = true)
    public ResumenPagos resumen(Long empresaId, EstadoPagoSuscripcion estado, LocalDate desde, LocalDate hasta) {
        List<TotalPorEstado> filas = pagoRepository.sumarPorEstado(empresaId, estado, desde, hasta);
        List<TotalEstado> totales = filas.stream()
                .map(f -> new TotalEstado(f.estado(), f.cantidad(), f.total() == null ? BigDecimal.ZERO : f.total()))
                .sorted(java.util.Comparator.comparing(TotalEstado::estado)).toList();
        BigDecimal recibido = totales.stream().filter(t -> t.estado() == EstadoPagoSuscripcion.RECIBIDO)
                .map(TotalEstado::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ResumenPagos(totales, recibido);
    }

    /**
     * Historial completo de pagos de una empresa, el más reciente primero.
     *
     * @param empresaId empresa
     * @return pagos
     * @throws NoEncontradoException 404 si la empresa no existe
     */
    @Transactional(readOnly = true)
    public List<PagoResponse> historialDe(Long empresaId) {
        empresaRepository.findById(empresaId).orElseThrow(() -> new NoEncontradoException("Empresa", empresaId));
        return armar(pagoRepository.findByEmpresaIdOrderByCreadoEnDescIdDesc(empresaId));
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Bloquea la suscripción de la empresa para escribir.
     *
     * @param empresaId empresa
     * @return suscripción bloqueada
     * @throws NoEncontradoException si no existe
     */
    private Suscripcion bloquear(Long empresaId) {
        return suscripcionRepository.bloquearPorEmpresa(empresaId)
                .orElseThrow(() -> new NoEncontradoException("Suscripción de la empresa", empresaId));
    }

    /**
     * Indica si recibir un pago que deja el vencimiento en {@code hasta} reactivaría la empresa (suspendida por falta
     * de pago y con el nuevo vencimiento en el futuro). Es la única definición: la usan {@code aplicar} y la vista
     * previa.
     *
     * @param s     suscripción antes del pago
     * @param hasta nuevo vencimiento
     * @param hoy   día de hoy
     * @return {@code true} si la reactivaría
     */
    private static boolean reactivaria(Suscripcion s, LocalDate hasta, LocalDate hoy) {
        return s.getEstado() == EstadoSuscripcion.SUSPENDIDA && s.isSuspensionAutomatica() && hasta.isAfter(hoy);
    }

    /**
     * Aplica un pago recibido: calcula el periodo, extiende el vencimiento, pasa la suscripción a ACTIVA si estaba en
     * prueba o morosa (o la reactiva si fue suspendida por falta de pago) y limpia la memoria de acceso después del
     * commit.
     *
     * @param p pago que se recibe (se llena con vencimiento anterior, periodo y fecha de recibido)
     * @param s suscripción bloqueada
     */
    private void aplicar(PagoSuscripcion p, Suscripcion s) {
        LocalDate hoy = LocalDate.now(reloj);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        var periodo = CalculoPeriodo.periodo(s, hoy, p.getMeses());
        boolean reactiva = reactivaria(s, periodo.hasta(), hoy);
        p.setVenceAnterior(s.getVenceEn());
        p.setPeriodoDesde(periodo.desde());
        p.setPeriodoHasta(periodo.hasta());
        p.setRecibidoEn(ahora);
        p.setEstado(EstadoPagoSuscripcion.RECIBIDO);
        s.setVenceEn(periodo.hasta());
        s.setActualizadaEn(ahora);
        if (s.getEstado() == EstadoSuscripcion.PRUEBA || s.getEstado() == EstadoSuscripcion.MOROSA) {
            s.setEstado(EstadoSuscripcion.ACTIVA);
            s.setMotivoEstado(null);
        } else if (reactiva) {
            s.setEstado(EstadoSuscripcion.ACTIVA);
            s.setSuspensionAutomatica(false);
            s.setMotivoEstado(null);
            auditoria.registrar(PlataformaActual.usuario().id(), AccionPlataforma.SUSCRIPCION_REACTIVAR_AUTO,
                    s.getEmpresaId(), true, "pago recibido; vence=" + periodo.hasta());
        }
        suscripcionRepository.save(s);
        invalidarDespuesDelCommit(s.getEmpresaId());
    }

    /**
     * Limpia la memoria de acceso de la empresa cuando la transacción ya terminó (si se limpiara antes, otra petición
     * podría volver a guardar el estado viejo). Sin transacción activa lo hace en el acto.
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

    /**
     * @param p pago
     * @return respuesta con el nombre de la empresa y de quien lo registró
     */
    private PagoResponse respuesta(PagoSuscripcion p) {
        return armar(List.of(p)).get(0);
    }

    /**
     * Convierte pagos a respuestas con una consulta de empresas y otra de usuarios (no una por fila).
     *
     * @param pagos pagos
     * @return respuestas en el mismo orden
     */
    private List<PagoResponse> armar(List<PagoSuscripcion> pagos) {
        Set<Long> empresaIds = pagos.stream().map(PagoSuscripcion::getEmpresaId).collect(Collectors.toSet());
        Set<Long> usuarioIds = pagos.stream().map(PagoSuscripcion::getRegistradoPor).filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> empresas = new HashMap<>();
        empresaRepository.findAllById(empresaIds).forEach(e -> empresas.put(e.getId(), e.getNombreComercial()));
        Map<Long, String> usuarios = usuarioPlataformaRepository.findAllById(usuarioIds).stream()
                .collect(Collectors.toMap(UsuarioPlataforma::getId, UsuarioPlataforma::getNombre, (a, b) -> a));
        Function<PagoSuscripcion, PagoResponse> mapa = p -> PagoResponse.of(p, empresas.get(p.getEmpresaId()),
                usuarios.get(p.getRegistradoPor()));
        return pagos.stream().map(mapa).toList();
    }
}
