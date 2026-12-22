package com.proyecto.supply_core.caja.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse.IntentoArqueo;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse.MedioArqueo;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse.SoporteArqueo;
import com.proyecto.supply_core.caja.dto.ArqueoFinalRequest;
import com.proyecto.supply_core.caja.dto.CerrarTurnoRequest;
import com.proyecto.supply_core.caja.dto.ConteoDenominacion;
import com.proyecto.supply_core.caja.dto.SemaforoArqueoResponse;
import com.proyecto.supply_core.caja.dto.SemaforoArqueoResponse.MedioSemaforo;
import com.proyecto.supply_core.caja.entity.TurnoArqueoIntento;
import com.proyecto.supply_core.caja.entity.TurnoArqueoMedio;
import com.proyecto.supply_core.caja.entity.TurnoArqueoSoporte;
import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.enums.OrigenArqueo;
import com.proyecto.supply_core.caja.enums.ResultadoMedio;
import com.proyecto.supply_core.caja.repository.MovimientoCajaRepository;
import com.proyecto.supply_core.caja.repository.TurnoArqueoIntentoRepository;
import com.proyecto.supply_core.caja.repository.TurnoArqueoMedioRepository;
import com.proyecto.supply_core.caja.repository.TurnoArqueoSoporteRepository;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.documento.entity.Documento;
import com.proyecto.supply_core.documento.repository.DocumentoRepository;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prearqueo a ciegas y arqueo final de un turno de caja (spec 066).
 * <ul>
 *   <li>El cajero cuenta todos los medios sin ver lo esperado; Java calcula y devuelve solo un semáforo por medio
 *       (sin montos). Tiene {@value #INTENTOS_MAXIMOS} intentos: el primero y dos recuentos de lo que no cuadró.</li>
 *   <li>Desde el primer intento el turno queda {@code EN_ARQUEO}: no se vende ni se mueve dinero.</li>
 *   <li>El arqueo final cierra el turno con el último conteo y guarda lo mismo que el cierre ciego de la spec 003.</li>
 *   <li>El supervisor puede recontar un turno "Por aprobar"; su conteo se guarda al lado y no cambia la diferencia.</li>
 * </ul>
 * No depende de {@code TurnoService} (este la usa a ella). Todo el dinero lo calcula Java en {@code BigDecimal}.
 */
@Service
public class ArqueoService {

    /** Intentos que tiene el cajero por turno: el primero y dos recuentos (D75). */
    public static final int INTENTOS_MAXIMOS = 3;

    private static final Logger log = LoggerFactory.getLogger(ArqueoService.class);

    private final TurnoAcceso turnoAcceso;
    private final TurnoCajaRepository turnoRepository;
    private final MovimientoCajaRepository movimientoRepository;
    private final EmpresaRepository empresaRepository;
    private final TurnoArqueoIntentoRepository intentoRepository;
    private final TurnoArqueoMedioRepository medioRepository;
    private final TurnoArqueoSoporteRepository soporteRepository;
    private final DocumentoRepository documentoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final NotificacionService notificacionService;
    private final JsonMapper json = JsonMapper.builder().build();

    /**
     * @param turnoAcceso          quién opera un turno y qué ve de él
     * @param turnoRepository      turnos
     * @param movimientoRepository libro de caja (de aquí sale el esperado)
     * @param empresaRepository    tolerancia de diferencia
     * @param intentoRepository    intentos de conteo
     * @param medioRepository      montos por medio de cada intento
     * @param soporteRepository    soportes adjuntos
     * @param documentoRepository  nombres de los archivos de los soportes
     * @param usuarioRepository    nombres de quienes contaron
     * @param auditoriaService     registro de cada acción
     * @param notificacionService  aviso de diferencias por aprobar
     */
    public ArqueoService(TurnoAcceso turnoAcceso, TurnoCajaRepository turnoRepository,
            MovimientoCajaRepository movimientoRepository, EmpresaRepository empresaRepository,
            TurnoArqueoIntentoRepository intentoRepository, TurnoArqueoMedioRepository medioRepository,
            TurnoArqueoSoporteRepository soporteRepository, DocumentoRepository documentoRepository,
            UsuarioRepository usuarioRepository, AuditoriaService auditoriaService,
            NotificacionService notificacionService) {
        this.turnoAcceso = turnoAcceso;
        this.turnoRepository = turnoRepository;
        this.movimientoRepository = movimientoRepository;
        this.empresaRepository = empresaRepository;
        this.intentoRepository = intentoRepository;
        this.medioRepository = medioRepository;
        this.soporteRepository = soporteRepository;
        this.documentoRepository = documentoRepository;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.notificacionService = notificacionService;
    }

    // ------------------------------------------------------------------ prearqueo

    /**
     * Un intento del prearqueo. El primero exige todos los medios y deja el turno {@code EN_ARQUEO}; los recuentos
     * exigen solo los medios que no cuadraron. Devuelve el semáforo, nunca montos.
     *
     * @param turnoId turno
     * @param req     lo contado: efectivo (total o conteo por billete y moneda) y los otros medios
     * @return semáforo por medio, sin montos
     * @throws NegocioException        {@code FALTAN_MEDIOS}, {@code CONTADO_OBLIGATORIO}, {@code CONTADO_NEGATIVO},
     *                                 {@code MEDIO_YA_CUADRA}, {@code TODO_CUADRA}, {@code INTENTOS_AGOTADOS},
     *                                 {@code INTENTO_DUPLICADO}, {@code TURNO_NO_ABIERTO}
     * @throws com.proyecto.supply_core.common.exception.AccesoDenegadoException si el turno es de otra persona y la
     *                                 sesión no tiene {@code TURNO_OPERAR_AJENO}
     */
    @Transactional
    public SemaforoArqueoResponse prearqueo(Long turnoId, CerrarTurnoRequest req) {
        TurnoCaja t = turnoAcceso.operable(turnoId, EstadoTurno.VIGENTES);
        validarMedios(req);
        long previos = intentoRepository.countByTurnoIdAndOrigen(t.getId(), OrigenArqueo.CAJERO);
        TurnoArqueoIntento ultimo = null;
        Map<MedioPago, TurnoArqueoMedio> anteriores = Map.of();
        Set<MedioPago> recontados;
        if (previos == 0) {
            exigirTodosLosMedios(req);
            recontados = EnumSet.allOf(MedioPago.class);
        } else {
            if (previos >= INTENTOS_MAXIMOS) {
                throw new NegocioException("INTENTOS_AGOTADOS", "Ya usó todos los intentos del prearqueo: cierre el turno");
            }
            ultimo = intentoRepository.findFirstByTurnoIdAndOrigenOrderByNumeroDesc(t.getId(), OrigenArqueo.CAJERO)
                    .orElseThrow(() -> new NegocioException("ARQUEO_NO_INICIADO", "Haga primero el prearqueo"));
            anteriores = mediosDe(List.of(ultimo.getId()));
            recontados = EnumSet.noneOf(MedioPago.class);
            exigirSoloLosRojos(req, anteriores, recontados);
        }
        Map<MedioPago, BigDecimal> esperado = CalculoCaja.esperado(movimientoRepository.findByTurnoIdOrderByIdAsc(t.getId()));
        BigDecimal tolerancia = tolerancia();
        Map<MedioPago, BigDecimal> contado = contado(req, recontados, anteriores);
        String conteo = recontados.contains(MedioPago.EFECTIVO) ? conteoJson(req)
                : ultimo == null ? null : ultimo.getConteoDenominaciones();
        if (t.getEstado() == EstadoTurno.ABIERTO) {
            t.setEstado(EstadoTurno.EN_ARQUEO);
            t.setArqueoIniciadoEn(LocalDateTime.now());
            turnoRepository.saveAndFlush(t);
        }
        TurnoArqueoIntento intento = guardarIntento(t, OrigenArqueo.CAJERO, (int) previos + 1, req.observacion(), conteo,
                contado, esperado, tolerancia, recontados);
        auditoriaService.exito(AccionAuditoria.TURNO_PREARQUEO, EntidadAuditada.TURNO_CAJA, t.getId(),
                "intento=" + intento.getNumero() + "; cuadra=" + semaforoTexto(contado, esperado, tolerancia)
                        + "; contado=" + contado + "; esperado=" + esperado + TurnoAcceso.notaAjeno(t));
        return semaforo(t, intento, medios(contado, esperado, tolerancia, recontados));
    }

    /**
     * Semáforo del último intento del cajero (para retomar el prearqueo tras recargar o al día siguiente).
     *
     * @param turnoId turno
     * @return semáforo del último intento, en cualquier estado del turno
     * @throws NoEncontradoException si el turno no existe, es de otra persona y la sesión no tiene
     *                               {@code TURNO_OPERAR_AJENO} (no se revela que existe), o aún no tiene prearqueo
     */
    @Transactional(readOnly = true)
    public SemaforoArqueoResponse semaforo(Long turnoId) {
        TurnoCaja t = turnoRepository.findById(turnoId).orElseThrow(() -> new NoEncontradoException("Turno no encontrado"));
        if (TurnoAcceso.esAjeno(t) && !SesionActual.usuario().tienePermiso(Permisos.TURNO_OPERAR_AJENO)) {
            throw new NoEncontradoException("Turno no encontrado");
        }
        TurnoArqueoIntento ultimo = intentoRepository.findFirstByTurnoIdAndOrigenOrderByNumeroDesc(t.getId(), OrigenArqueo.CAJERO)
                .orElseThrow(() -> new NoEncontradoException("El turno no tiene prearqueo"));
        return semaforo(t, ultimo, mediosDe(List.of(ultimo.getId())));
    }

    // ------------------------------------------------------------------ arqueo final

    /**
     * Arqueo final: cierra el turno con el último conteo del prearqueo. Guarda en {@code turno_caja} lo mismo que el
     * cierre ciego de la spec 003, calcula con el libro de caja de ahora (P6) y, si algún medio no cuadra, deja el
     * turno "Por aprobar" y avisa a los supervisores.
     *
     * @param turnoId turno
     * @param req     nota del cierre y si acepta cerrar con diferencia
     * @return el turno cerrado
     * @throws NegocioException {@code ARQUEO_NO_INICIADO} si aún no hay prearqueo, {@code CONFIRMAR_DIFERENCIA} si algún
     *                          medio no cuadra y no aceptó la diferencia, {@code TURNO_NO_ABIERTO} si ya cerró
     */
    @Transactional
    public TurnoCaja arqueoFinal(Long turnoId, ArqueoFinalRequest req) {
        TurnoCaja t = turnoAcceso.operable(turnoId, EstadoTurno.VIGENTES);
        if (t.getEstado() == EstadoTurno.ABIERTO) {
            throw new NegocioException("ARQUEO_NO_INICIADO", "Haga primero el prearqueo");
        }
        return finalizar(t, req);
    }

    /**
     * Cierre directo (D83, {@code POST /cerrar}): guarda el conteo como intento 1 sin exigir todos los medios (los
     * ausentes valen 0, como antes de la spec 066) y deja el turno {@code EN_ARQUEO} para que el arqueo final lo cierre en
     * la misma transacción. No audita {@code TURNO_PREARQUEO}: el cierre audita {@code TURNO_CERRAR}.
     *
     * @param t   turno abierto, ya bloqueado y verificado por quien llama
     * @param req lo contado
     * @throws NegocioException {@code CONTADO_OBLIGATORIO}, {@code CONTEO_NO_CUADRA}, {@code CONTADO_NEGATIVO}
     */
    @Transactional
    public void registrarDirecto(TurnoCaja t, CerrarTurnoRequest req) {
        validarMedios(req);
        Set<MedioPago> todos = EnumSet.allOf(MedioPago.class);
        Map<MedioPago, BigDecimal> esperado = CalculoCaja.esperado(movimientoRepository.findByTurnoIdOrderByIdAsc(t.getId()));
        Map<MedioPago, BigDecimal> contado = contado(req, todos, Map.of());
        t.setEstado(EstadoTurno.EN_ARQUEO);
        t.setArqueoIniciadoEn(LocalDateTime.now());
        turnoRepository.saveAndFlush(t);
        guardarIntento(t, OrigenArqueo.CAJERO, 1, req.observacion(), conteoJson(req), contado, esperado, tolerancia(), todos);
    }

    /**
     * Cierra el turno {@code EN_ARQUEO} con el último intento del cajero. Compartido por el arqueo final y el cierre
     * directo.
     *
     * @param t   turno bloqueado en arqueo
     * @param req nota y aceptación de la diferencia
     * @return el turno cerrado
     */
    TurnoCaja finalizar(TurnoCaja t, ArqueoFinalRequest req) {
        TurnoArqueoIntento ultimo = intentoRepository.findFirstByTurnoIdAndOrigenOrderByNumeroDesc(t.getId(), OrigenArqueo.CAJERO)
                .orElseThrow(() -> new NegocioException("ARQUEO_NO_INICIADO", "Haga primero el prearqueo"));
        if (!ultimo.isTodoCuadra() && !req.aceptoDiferencia()) {
            throw new NegocioException("CONFIRMAR_DIFERENCIA",
                    "Algún medio no cuadra: confirme que quiere cerrar con diferencia o vuelva a contar");
        }
        Map<MedioPago, TurnoArqueoMedio> guardados = mediosDe(List.of(ultimo.getId()));
        // P6: el esperado oficial es el del libro de caja de ahora; no debería diferir del último intento
        Map<MedioPago, BigDecimal> esperado = CalculoCaja.esperado(movimientoRepository.findByTurnoIdOrderByIdAsc(t.getId()));
        if (!guardados.isEmpty() && guardados.values().stream()
                .anyMatch(m -> m.getEsperado().compareTo(esperado.get(m.getMedio())) != 0)) {
            log.warn("El esperado del turno {} cambió entre el último intento y el arqueo final", t.getId());
        }
        Map<MedioPago, BigDecimal> contado = new EnumMap<>(MedioPago.class);
        for (MedioPago medio : MedioPago.values()) {
            TurnoArqueoMedio m = guardados.get(medio);
            contado.put(medio, m == null ? BigDecimal.ZERO.setScale(2) : m.getContado());
        }
        Map<MedioPago, BigDecimal> diferencias = CalculoCaja.diferencias(contado, esperado);
        BigDecimal tolerancia = tolerancia();
        boolean requiere = CalculoCaja.requiereAprobacion(diferencias, tolerancia);
        t.setEstado(EstadoTurno.CERRADO);
        t.setCerradoEn(LocalDateTime.now());
        t.setCerradoPorUsuarioId(SesionActual.usuario().id());
        t.setContadoEfectivo(contado.get(MedioPago.EFECTIVO));
        t.setContadoOtros(aJson(sinEfectivo(contado)));
        t.setConteoDenominaciones(ultimo.getConteoDenominaciones());
        t.setEsperadoEfectivo(esperado.get(MedioPago.EFECTIVO));
        t.setEsperadoOtros(aJson(sinEfectivo(esperado)));
        t.setDiferencias(aJson(diferencias));
        t.setDiferencia(CalculoCaja.total(diferencias));
        t.setRequiereAprobacion(requiere);
        t.setObservacionCierre(texto(req.observacion()) != null ? texto(req.observacion()) : texto(ultimo.getObservacion()));
        turnoRepository.saveAndFlush(t);
        auditoriaService.exito(AccionAuditoria.TURNO_CERRAR, EntidadAuditada.TURNO_CAJA, t.getId(),
                "arqueo=intento " + ultimo.getNumero() + "; diferencia=" + t.getDiferencia() + "; porMedio=" + t.getDiferencias()
                        + "; tolerancia=" + tolerancia + "; requiereAprobacion=" + requiere + TurnoAcceso.notaAjeno(t));
        if (requiere) {
            String mensaje = "El turno " + t.getId() + " de " + t.getCaja().getNombre() + " cerró con una diferencia de $ "
                    + t.getDiferencia().toPlainString() + ": revísala y apruébala en Cajas y turnos";
            notificacionService.notificarRol(Roles.SUPERVISOR_VENTAS, EventoNotificacion.TURNO_DIFERENCIA, mensaje);
            notificacionService.notificarRol(Roles.ADMIN_SISTEMA, EventoNotificacion.TURNO_DIFERENCIA, mensaje);
        }
        return t;
    }

    // ------------------------------------------------------------------ recuento del supervisor y detalle

    /**
     * Recuento de un supervisor sobre un turno "Por aprobar" (spec 066, D77 y D81). Cuenta todos los medios; se guarda
     * al lado del conteo del cajero y <b>no cambia</b> la diferencia registrada ni el estado del turno.
     *
     * @param turnoId turno cerrado que espera aprobación
     * @param req     lo contado en todos los medios
     * @return el detalle del arqueo con el nuevo intento
     * @throws NoEncontradoException si el turno no es de la empresa
     * @throws NegocioException      {@code SIN_APROBACION_PENDIENTE}, {@code RECUENTA_LO_SUYO} (nadie recuenta su propio
     *                               turno ni el que contó), {@code FALTAN_MEDIOS}, {@code INTENTO_DUPLICADO}
     */
    @Transactional
    public ArqueoDetalleResponse recuento(Long turnoId, CerrarTurnoRequest req) {
        TurnoCaja t = turnoRepository.bloquear(turnoId).orElseThrow(() -> new NoEncontradoException("Turno no encontrado"));
        if (t.getEstado() != EstadoTurno.CERRADO || !t.isRequiereAprobacion()) {
            throw new NegocioException("SIN_APROBACION_PENDIENTE", "Este turno no tiene una diferencia por aprobar");
        }
        Long sesion = SesionActual.usuario().id();
        if (t.getCajeroUsuarioId().equals(sesion)
                || intentoRepository.existsByTurnoIdAndOrigenAndContadoPorUsuarioId(t.getId(), OrigenArqueo.CAJERO, sesion)) {
            throw new NegocioException("RECUENTA_LO_SUYO", "Nadie recuenta el turno que cerró o contó");
        }
        validarMedios(req);
        exigirTodosLosMedios(req);
        Set<MedioPago> todos = EnumSet.allOf(MedioPago.class);
        Map<MedioPago, BigDecimal> esperado = conEfectivo(t.getEsperadoEfectivo(), deJson(t.getEsperadoOtros()));
        Map<MedioPago, BigDecimal> contado = contado(req, todos, Map.of());
        BigDecimal tolerancia = tolerancia();
        int numero = (int) intentoRepository.countByTurnoIdAndOrigen(t.getId(), OrigenArqueo.SUPERVISOR) + 1;
        TurnoArqueoIntento intento = guardarIntento(t, OrigenArqueo.SUPERVISOR, numero, req.observacion(), conteoJson(req),
                contado, esperado, tolerancia, todos);
        Map<MedioPago, BigDecimal> diferencias = CalculoCaja.diferencias(contado, esperado);
        auditoriaService.exito(AccionAuditoria.TURNO_RECUENTO, EntidadAuditada.TURNO_CAJA, t.getId(),
                "recuento=" + intento.getNumero() + "; contado=" + contado + "; diferencia=" + diferencias);
        return armarDetalle(t, true);
    }

    /**
     * Detalle del arqueo de un turno. Quien supervisa lo ve siempre, salvo en su propio turno vigente (P3: solo el
     * dueño); el cajero solo el suyo y con el turno cerrado, sin los intentos del supervisor.
     *
     * @param turnoId turno
     * @return intentos, soportes y medios sin soporte
     * @throws NoEncontradoException si el turno no existe o la sesión no puede verlo (no se revela que existe)
     */
    @Transactional(readOnly = true)
    public ArqueoDetalleResponse detalle(Long turnoId) {
        TurnoCaja t = turnoRepository.findById(turnoId).orElseThrow(() -> new NoEncontradoException("Turno no encontrado"));
        boolean supervisa = TurnoAcceso.supervisa();
        boolean permitido = supervisa
                ? t.getEstado().esCerrado() || turnoAcceso.veMontosVivos(t)
                : !TurnoAcceso.esAjeno(t) && t.getEstado().esCerrado();
        if (!permitido) {
            throw new NoEncontradoException("Turno no encontrado");
        }
        return armarDetalle(t, supervisa);
    }

    // ------------------------------------------------------------------ apoyo

    /**
     * @param t        turno
     * @param conSuper {@code true} para incluir los intentos del supervisor
     * @return detalle del arqueo del turno
     */
    private ArqueoDetalleResponse armarDetalle(TurnoCaja t, boolean conSuper) {
        List<TurnoArqueoIntento> intentos = intentoRepository.findByTurnoIdOrderByOrigenAscNumeroAsc(t.getId()).stream()
                .filter(i -> conSuper || i.getOrigen() == OrigenArqueo.CAJERO).toList();
        List<Long> ids = intentos.stream().map(TurnoArqueoIntento::getId).toList();
        Map<Long, List<TurnoArqueoMedio>> mediosPorIntento = ids.isEmpty() ? Map.of()
                : medioRepository.findByIntentoIdIn(ids).stream().collect(Collectors.groupingBy(TurnoArqueoMedio::getIntentoId));
        List<TurnoArqueoSoporte> soportes = soporteRepository.findByTurnoIdOrderByIdAsc(t.getId());
        Set<Long> personas = new HashSet<>();
        intentos.forEach(i -> personas.add(i.getContadoPorUsuarioId()));
        soportes.forEach(s -> personas.add(s.getSubidoPorUsuarioId()));
        Map<Long, String> nombres = nombres(personas);
        Map<Long, String> archivos = new HashMap<>();
        if (!soportes.isEmpty()) {
            for (Documento d : documentoRepository.findAllById(soportes.stream().map(TurnoArqueoSoporte::getDocumentoId).toList())) {
                archivos.put(d.getId(), d.getNombreArchivo());
            }
        }
        List<IntentoArqueo> listaIntentos = intentos.stream().map(i -> new IntentoArqueo(i.getId(), i.getOrigen(),
                i.getNumero(), nombres.get(i.getContadoPorUsuarioId()), i.getCreadoEn(), i.getObservacion(), i.isTodoCuadra(),
                conteoDeJson(i.getConteoDenominaciones()),
                mediosPorIntento.getOrDefault(i.getId(), List.of()).stream()
                        .sorted(java.util.Comparator.comparing(TurnoArqueoMedio::getMedio))
                        .map(m -> new MedioArqueo(m.getMedio(), m.getContado(), m.getEsperado(), m.getDiferencia(),
                                m.isCuadra() ? ResultadoMedio.CUADRA : ResultadoMedio.NO_CUADRA, m.isRecontado()))
                        .toList())).toList();
        List<SoporteArqueo> listaSoportes = soportes.stream().map(s -> new SoporteArqueo(s.getId(), s.getMedio(),
                s.getDocumentoId(), archivos.get(s.getDocumentoId()), nombres.get(s.getSubidoPorUsuarioId()),
                s.getCreadoEn())).toList();
        // el último intento del cajero (aunque el supervisor no se haya pedido) define el esperado vivo y lo que falta de soporte
        TurnoArqueoIntento ultimo = intentoRepository.findFirstByTurnoIdAndOrigenOrderByNumeroDesc(t.getId(), OrigenArqueo.CAJERO)
                .orElse(null);
        List<TurnoArqueoMedio> mediosUltimo = ultimo == null ? List.of()
                : mediosPorIntento.containsKey(ultimo.getId()) ? mediosPorIntento.get(ultimo.getId())
                        : new ArrayList<>(mediosDe(List.of(ultimo.getId())).values());
        Map<MedioPago, BigDecimal> esperado = new EnumMap<>(MedioPago.class);
        if (t.getEstado().esCerrado()) {
            esperado.putAll(conEfectivo(t.getEsperadoEfectivo(), deJson(t.getEsperadoOtros())));
        } else {
            mediosUltimo.forEach(m -> esperado.put(m.getMedio(), m.getEsperado()));
        }
        Set<MedioPago> conSoporte = soportes.stream().map(TurnoArqueoSoporte::getMedio)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(MedioPago.class)));
        List<MedioPago> sinSoporte = mediosUltimo.stream()
                .filter(m -> m.getMedio() != MedioPago.EFECTIVO && m.getContado().signum() > 0
                        && !conSoporte.contains(m.getMedio()))
                .map(TurnoArqueoMedio::getMedio).sorted().toList();
        return new ArqueoDetalleResponse(t.getId(), t.getEstado(), t.getArqueoIniciadoEn(), esperado, listaIntentos,
                listaSoportes, sinSoporte, tolerancia());
    }

    /**
     * Guarda un intento con sus cinco medios.
     *
     * @param t          turno
     * @param origen     cajero o supervisor
     * @param numero     número del intento
     * @param observacion nota
     * @param conteo     conteo del efectivo en JSON, o {@code null}
     * @param contado    contado por medio
     * @param esperado   esperado por medio
     * @param tolerancia tolerancia de la empresa
     * @param recontados medios que se contaron en este intento (los demás se arrastraron)
     * @return el intento guardado
     * @throws NegocioException {@code INTENTO_DUPLICADO} si otro intento del mismo número ganó la carrera
     */
    private TurnoArqueoIntento guardarIntento(TurnoCaja t, OrigenArqueo origen, int numero, String observacion,
            String conteo, Map<MedioPago, BigDecimal> contado, Map<MedioPago, BigDecimal> esperado, BigDecimal tolerancia,
            Set<MedioPago> recontados) {
        Map<MedioPago, BigDecimal> diferencias = CalculoCaja.diferencias(contado, esperado);
        Map<MedioPago, Boolean> semaforo = CalculoCaja.semaforo(diferencias, tolerancia);
        TurnoArqueoIntento i = new TurnoArqueoIntento();
        i.setTurnoId(t.getId());
        i.setOrigen(origen);
        i.setNumero(numero);
        i.setContadoPorUsuarioId(SesionActual.usuario().id());
        i.setConteoDenominaciones(conteo);
        i.setObservacion(texto(observacion));
        i.setTodoCuadra(!semaforo.containsValue(false));
        i.setCreadoEn(LocalDateTime.now());
        try {
            intentoRepository.saveAndFlush(i);
        } catch (DataIntegrityViolationException e) {
            throw new NegocioException("INTENTO_DUPLICADO", "El conteo ya se envió: vuelva a cargar el turno");
        }
        List<TurnoArqueoMedio> filas = new ArrayList<>();
        for (MedioPago medio : MedioPago.values()) {
            TurnoArqueoMedio m = new TurnoArqueoMedio();
            m.setIntentoId(i.getId());
            m.setMedio(medio);
            m.setContado(contado.get(medio));
            m.setEsperado(esperado.get(medio));
            m.setDiferencia(diferencias.get(medio));
            m.setCuadra(semaforo.get(medio));
            m.setRecontado(recontados.contains(medio));
            filas.add(m);
        }
        medioRepository.saveAll(filas);
        return i;
    }

    /**
     * @param t      turno
     * @param intento intento que se muestra
     * @param medios filas de ese intento por medio
     * @return semáforo del intento, sin montos
     */
    private SemaforoArqueoResponse semaforo(TurnoCaja t, TurnoArqueoIntento intento, Map<MedioPago, TurnoArqueoMedio> medios) {
        Set<MedioPago> conSoporte = soporteRepository.findByTurnoIdOrderByIdAsc(t.getId()).stream()
                .map(TurnoArqueoSoporte::getMedio).collect(Collectors.toCollection(() -> EnumSet.noneOf(MedioPago.class)));
        List<MedioSemaforo> lista = new ArrayList<>();
        for (MedioPago medio : MedioPago.values()) {
            TurnoArqueoMedio m = medios.get(medio);
            lista.add(new MedioSemaforo(medio, m != null && m.isCuadra() ? ResultadoMedio.CUADRA : ResultadoMedio.NO_CUADRA,
                    conSoporte.contains(medio)));
        }
        boolean vigente = t.getEstado() == EstadoTurno.EN_ARQUEO;
        int restantes = vigente && !intento.isTodoCuadra() ? Math.max(0, INTENTOS_MAXIMOS - intento.getNumero()) : 0;
        return new SemaforoArqueoResponse(t.getId(), t.getEstado(), intento.getNumero(), restantes, intento.isTodoCuadra(), lista);
    }

    /**
     * @param contado    contado por medio
     * @param esperado   esperado por medio
     * @param tolerancia tolerancia
     * @param recontados medios contados en el intento
     * @return filas por medio (para armar el semáforo sin volver a leerlas de la base)
     */
    private static Map<MedioPago, TurnoArqueoMedio> medios(Map<MedioPago, BigDecimal> contado,
            Map<MedioPago, BigDecimal> esperado, BigDecimal tolerancia, Set<MedioPago> recontados) {
        Map<MedioPago, BigDecimal> diferencias = CalculoCaja.diferencias(contado, esperado);
        Map<MedioPago, Boolean> semaforo = CalculoCaja.semaforo(diferencias, tolerancia);
        Map<MedioPago, TurnoArqueoMedio> filas = new EnumMap<>(MedioPago.class);
        for (MedioPago medio : MedioPago.values()) {
            TurnoArqueoMedio m = new TurnoArqueoMedio();
            m.setMedio(medio);
            m.setContado(contado.get(medio));
            m.setEsperado(esperado.get(medio));
            m.setDiferencia(diferencias.get(medio));
            m.setCuadra(semaforo.get(medio));
            m.setRecontado(recontados.contains(medio));
            filas.put(medio, m);
        }
        return filas;
    }

    /**
     * @param intentoIds intentos
     * @return filas de esos intentos por medio (si son de varios intentos, gana la última leída por medio)
     */
    private Map<MedioPago, TurnoArqueoMedio> mediosDe(List<Long> intentoIds) {
        Map<MedioPago, TurnoArqueoMedio> mapa = new EnumMap<>(MedioPago.class);
        for (TurnoArqueoMedio m : medioRepository.findByIntentoIdIn(intentoIds)) {
            mapa.put(m.getMedio(), m);
        }
        return mapa;
    }

    /**
     * @param req conteo pedido
     * @throws NegocioException {@code CONTADO_NEGATIVO} si algún medio trae un valor negativo, {@code MEDIO_INVALIDO}
     *                          si viene un medio vacío
     */
    private static void validarMedios(CerrarTurnoRequest req) {
        if (req.contadoOtros() == null) {
            return;
        }
        req.contadoOtros().forEach((medio, valor) -> {
            if (medio == null) {
                throw new NegocioException("MEDIO_INVALIDO", "Hay un medio de pago sin nombre");
            }
            if (valor != null && valor.signum() < 0) {
                throw new NegocioException("CONTADO_NEGATIVO", "Lo contado en " + medio + " no puede ser negativo");
            }
        });
    }

    /**
     * @param req conteo pedido
     * @throws NegocioException {@code CONTADO_OBLIGATORIO} sin efectivo, {@code FALTAN_MEDIOS} si falta alguno de los
     *                          otros cuatro medios
     */
    private static void exigirTodosLosMedios(CerrarTurnoRequest req) {
        if (!trajoEfectivo(req)) {
            throw new NegocioException("CONTADO_OBLIGATORIO", "Escriba el efectivo contado o cuente los billetes y monedas");
        }
        for (MedioPago medio : MedioPago.values()) {
            if (medio != MedioPago.EFECTIVO && !trajo(req, medio)) {
                throw new NegocioException("FALTAN_MEDIOS", "Escriba lo contado en todos los medios de pago (escriba cero si no hubo)");
            }
        }
    }

    /**
     * Un recuento lleva todos los medios en rojo y ninguno en verde.
     *
     * @param req        conteo pedido
     * @param anteriores filas del último intento
     * @param recontados se llena con los medios que se recuentan
     * @throws NegocioException {@code MEDIO_YA_CUADRA}, {@code FALTAN_MEDIOS} o {@code TODO_CUADRA}
     */
    private static void exigirSoloLosRojos(CerrarTurnoRequest req, Map<MedioPago, TurnoArqueoMedio> anteriores,
            Set<MedioPago> recontados) {
        for (MedioPago medio : MedioPago.values()) {
            TurnoArqueoMedio previo = anteriores.get(medio);
            boolean rojo = previo == null || !previo.isCuadra();
            boolean trajo = medio == MedioPago.EFECTIVO ? trajoEfectivo(req) : trajo(req, medio);
            if (rojo) {
                recontados.add(medio);
            }
            if (!rojo && trajo) {
                throw new NegocioException("MEDIO_YA_CUADRA", "Un medio que ya cuadra no se vuelve a contar");
            }
            if (rojo && !trajo) {
                throw new NegocioException("FALTAN_MEDIOS", "Vuelva a contar todos los medios que no cuadran");
            }
        }
        if (recontados.isEmpty()) {
            throw new NegocioException("TODO_CUADRA", "Todo cuadra: no hay nada que recontar, cierre el turno");
        }
    }

    /**
     * @param req conteo pedido
     * @return {@code true} si trajo el efectivo (total o conteo por billete)
     */
    private static boolean trajoEfectivo(CerrarTurnoRequest req) {
        return req.contadoEfectivo() != null || req.conteo() != null && !req.conteo().isEmpty();
    }

    /**
     * @param req   conteo pedido
     * @param medio medio distinto del efectivo
     * @return {@code true} si trajo un valor para ese medio
     */
    private static boolean trajo(CerrarTurnoRequest req, MedioPago medio) {
        return req.contadoOtros() != null && req.contadoOtros().get(medio) != null;
    }

    /**
     * Contado por medio: lo recontado sale del pedido y lo que cuadró se arrastra del intento anterior.
     *
     * @param req        conteo pedido
     * @param recontados medios que se cuentan en este intento
     * @param anteriores filas del intento anterior
     * @return contado por medio, los cinco medios
     */
    private static Map<MedioPago, BigDecimal> contado(CerrarTurnoRequest req, Set<MedioPago> recontados,
            Map<MedioPago, TurnoArqueoMedio> anteriores) {
        Map<MedioPago, BigDecimal> otros = new EnumMap<>(MedioPago.class);
        BigDecimal efectivo = recontados.contains(MedioPago.EFECTIVO) ? ConteoCaja.efectivoContado(req)
                : anteriores.get(MedioPago.EFECTIVO).getContado();
        for (MedioPago medio : MedioPago.values()) {
            if (medio == MedioPago.EFECTIVO) {
                continue;
            }
            if (recontados.contains(medio)) {
                if (trajo(req, medio)) {
                    otros.put(medio, req.contadoOtros().get(medio));
                }
            } else {
                otros.put(medio, anteriores.get(medio).getContado());
            }
        }
        return CalculoCaja.contado(efectivo, otros);
    }

    /**
     * @param req conteo pedido
     * @return el conteo por billete y moneda limpio en JSON, o {@code null} si se escribió solo el total
     */
    private String conteoJson(CerrarTurnoRequest req) {
        return req.conteo() == null || req.conteo().isEmpty() ? null
                : json.writeValueAsString(ConteoCaja.conteoLimpio(req.conteo()));
    }

    /**
     * @param texto JSON del conteo guardado
     * @return filas del conteo o {@code null}
     */
    private List<ConteoDenominacion> conteoDeJson(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        return json.readValue(texto, new TypeReference<List<ConteoDenominacion>>() { });
    }

    /**
     * @param contado    contado por medio
     * @param esperado   esperado por medio
     * @param tolerancia tolerancia
     * @return texto del semáforo para la auditoría (la auditoría no la ve el cajero)
     */
    private static String semaforoTexto(Map<MedioPago, BigDecimal> contado, Map<MedioPago, BigDecimal> esperado,
            BigDecimal tolerancia) {
        return CalculoCaja.semaforo(CalculoCaja.diferencias(contado, esperado), tolerancia).toString();
    }

    /**
     * @return la tolerancia de diferencia de caja de la empresa
     */
    private BigDecimal tolerancia() {
        return empresaRepository.findById(EmpresaContexto.requerida())
                .orElseThrow(() -> new NoEncontradoException("Empresa no encontrada")).getToleranciaDiferenciaCaja();
    }

    /**
     * @param texto texto escrito por la persona
     * @return el texto recortado, o {@code null} si está vacío
     */
    private static String texto(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    /**
     * @param ids usuarios ({@code null} se ignora)
     * @return nombre por id
     */
    private Map<Long, String> nombres(java.util.Collection<Long> ids) {
        Map<Long, String> nombres = new HashMap<>();
        List<Long> validos = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (!validos.isEmpty()) {
            for (Usuario u : usuarioRepository.findAllById(validos)) {
                nombres.put(u.getId(), u.getNombreCompleto());
            }
        }
        return nombres;
    }

    /**
     * @param mapa valores por medio
     * @return el mismo mapa sin el efectivo
     */
    private static Map<MedioPago, BigDecimal> sinEfectivo(Map<MedioPago, BigDecimal> mapa) {
        Map<MedioPago, BigDecimal> copia = new EnumMap<>(mapa);
        copia.remove(MedioPago.EFECTIVO);
        return copia;
    }

    /**
     * @param efectivo efectivo
     * @param otros    otros medios
     * @return mapa con todos los medios
     */
    private static Map<MedioPago, BigDecimal> conEfectivo(BigDecimal efectivo, Map<MedioPago, BigDecimal> otros) {
        Map<MedioPago, BigDecimal> mapa = new EnumMap<>(MedioPago.class);
        mapa.put(MedioPago.EFECTIVO, efectivo);
        mapa.putAll(otros);
        return mapa;
    }

    /**
     * @param mapa valores por medio
     * @return JSON
     */
    private String aJson(Map<MedioPago, BigDecimal> mapa) {
        return json.writeValueAsString(mapa);
    }

    /**
     * @param texto JSON guardado ({@code null} = vacío)
     * @return valores por medio
     */
    private Map<MedioPago, BigDecimal> deJson(String texto) {
        Map<MedioPago, BigDecimal> mapa = new EnumMap<>(MedioPago.class);
        if (texto != null && !texto.isBlank()) {
            mapa.putAll(json.readValue(texto, new TypeReference<Map<MedioPago, BigDecimal>>() { }));
        }
        return mapa;
    }
}
