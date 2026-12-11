package com.proyecto.supply_core.proveedor.calificacion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.proveedor.calificacion.dto.PeriodoProveedorResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.ProcesoPeriodoResponse;
import com.proyecto.supply_core.proveedor.calificacion.entity.PeriodoProveedor;
import com.proyecto.supply_core.proveedor.calificacion.entity.PlanMejora;
import com.proyecto.supply_core.proveedor.calificacion.repository.PeriodoProveedorRepository;
import com.proyecto.supply_core.proveedor.calificacion.repository.PlanMejoraRepository;
import com.proyecto.supply_core.proveedor.entity.EvaluacionProveedor;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;
import com.proyecto.supply_core.proveedor.repository.EvaluacionProveedorRepository;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.security.context.Roles;

/**
 * Puntaje de cada proveedor por periodo (mes calendario, D62), plan de mejora automático y marca "en observación"
 * (D43) de la spec 059, parte C. Solo cuentan las evaluaciones nuevas (versión de cálculo 2). Procesar un mes es
 * idempotente: un proveedor con fila en ese mes no se vuelve a procesar.
 */
@Service
public class PeriodoProveedorService {

    private static final Logger log = LoggerFactory.getLogger(PeriodoProveedorService.class);
    /** Mes en español para los textos ("noviembre 2026"). */
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.of("es", "CO"));
    /** Roles de compras que reciben los avisos internos (como la 058). */
    private static final List<String> ROLES_COMPRAS = List.of(Roles.ADMIN_SISTEMA, "ADMINISTRADOR", Roles.ADMIN_COMPRAS);
    /** Planes que cuentan como vigentes (uno solo por proveedor). */
    private static final List<EstadoPlanMejora> VIGENTES = List.of(EstadoPlanMejora.ABIERTO, EstadoPlanMejora.EN_CURSO);
    /** Cuántos indicadores bajos se nombran en el hallazgo. */
    private static final int INDICADORES_EN_HALLAZGO = 2;

    private final EvaluacionProveedorRepository evaluacionRepository;
    private final PeriodoProveedorRepository periodoRepository;
    private final PlanMejoraRepository planRepository;
    private final ProveedorRepository proveedorRepository;
    private final EmpresaRepository empresaRepository;
    private final NotificacionService notificacionService;
    private final AuditoriaService auditoriaService;

    /**
     * @param evaluacionRepository evaluaciones del mes
     * @param periodoRepository    periodos ya procesados
     * @param planRepository       planes de mejora
     * @param proveedorRepository  proveedores (marca en observación)
     * @param empresaRepository    empresa (puntaje mínimo)
     * @param notificacionService  avisos internos a compras
     * @param auditoriaService     auditoría
     */
    public PeriodoProveedorService(EvaluacionProveedorRepository evaluacionRepository,
            PeriodoProveedorRepository periodoRepository, PlanMejoraRepository planRepository,
            ProveedorRepository proveedorRepository, EmpresaRepository empresaRepository,
            NotificacionService notificacionService, AuditoriaService auditoriaService) {
        this.evaluacionRepository = evaluacionRepository;
        this.periodoRepository = periodoRepository;
        this.planRepository = planRepository;
        this.proveedorRepository = proveedorRepository;
        this.empresaRepository = empresaRepository;
        this.notificacionService = notificacionService;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Procesa el mes anterior al actual (nunca el mes en curso) en la empresa de la sesión o del contexto.
     *
     * @return resumen de lo hecho
     */
    @Transactional
    public ProcesoPeriodoResponse procesarMesAnterior() {
        return procesar(YearMonth.now().minusMonths(1));
    }

    /**
     * Procesa un mes de la empresa del contexto: puntaje de cada proveedor con evaluaciones nuevas en el mes, plan de
     * mejora si quedó bajo el mínimo, marca "en observación" si es el segundo periodo seguido bajo el mínimo y salida
     * automática de la observación.
     *
     * @param mes mes a procesar
     * @return resumen de lo hecho
     */
    @Transactional
    public ProcesoPeriodoResponse procesar(YearMonth mes) {
        LocalDate primerDia = mes.atDay(1);
        LocalDateTime desde = primerDia.atStartOfDay();
        LocalDateTime hasta = mes.plusMonths(1).atDay(1).atStartOfDay();
        BigDecimal minimo = empresaActual().getPuntajeMinimoProveedor();

        Map<Long, List<EvaluacionProveedor>> porProveedor = evaluacionRepository.delPeriodo(desde, hasta).stream()
                .collect(Collectors.groupingBy(EvaluacionProveedor::getProveedorId, LinkedHashMap::new,
                        Collectors.toList()));
        int procesados = 0;
        int bajos = 0;
        int planes = 0;
        int marcados = 0;
        int quitados = 0;
        for (Map.Entry<Long, List<EvaluacionProveedor>> e : porProveedor.entrySet()) {
            Long proveedorId = e.getKey();
            if (periodoRepository.existsByProveedorIdAndPeriodo(proveedorId, primerDia)) {
                continue;
            }
            Optional<Proveedor> encontrado = proveedorRepository.findById(proveedorId);
            if (encontrado.isEmpty() || encontrado.get().estaEliminado()) {
                continue;
            }
            Proveedor proveedor = encontrado.get();
            List<EvaluacionProveedor> evaluaciones = e.getValue();
            BigDecimal puntaje = promedio(evaluaciones.stream().map(EvaluacionProveedor::getScore).toList());
            boolean bajo = puntaje.compareTo(minimo) < 0;
            Optional<PeriodoProveedor> anterior = periodoRepository
                    .findFirstByProveedorIdAndPeriodoLessThanOrderByPeriodoDesc(proveedorId, primerDia);
            PeriodoProveedor periodo = periodoRepository
                    .save(new PeriodoProveedor(proveedorId, primerDia, puntaje, evaluaciones.size(), minimo, bajo));
            procesados++;
            if (bajo) {
                bajos++;
                if (!planRepository.existsByProveedorIdAndEstadoIn(proveedorId, VIGENTES)) {
                    abrirPlan(proveedor, periodo, mes, evaluaciones, minimo);
                    planes++;
                }
                if (anterior.isPresent() && anterior.get().isBajoMinimo() && !proveedor.estaEnObservacion()) {
                    marcarEnObservacion(proveedor, anterior.get(), periodo);
                    marcados++;
                }
            } else if (proveedor.estaEnObservacion() && puedeSalir(proveedor, hasta)) {
                quitarObservacion(proveedor, mes);
                quitados++;
            }
        }
        log.info("Periodo {} procesado: {} proveedores, {} bajo el mínimo, {} planes, {} en observación, {} liberados",
                mes, procesados, bajos, planes, marcados, quitados);
        return new ProcesoPeriodoResponse(mes.toString(), procesados, bajos, planes, marcados, quitados);
    }

    /**
     * Periodos de un proveedor de la empresa, del más reciente al más viejo.
     *
     * @param proveedorId proveedor
     * @return periodos
     * @throws NoEncontradoException si el proveedor no existe en la empresa
     */
    @Transactional(readOnly = true)
    public List<PeriodoProveedorResponse> deProveedor(Long proveedorId) {
        if (!proveedorRepository.existsById(proveedorId)) {
            throw new NoEncontradoException("Proveedor", proveedorId);
        }
        return periodoRepository.findByProveedorIdOrderByPeriodoDesc(proveedorId).stream()
                .map(PeriodoProveedorResponse::of).toList();
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Abre el plan de mejora del proveedor con el hallazgo armado en Java y avisa a compras.
     *
     * @param proveedor    proveedor bajo el mínimo
     * @param periodo      periodo recién guardado
     * @param mes          mes procesado
     * @param evaluaciones evaluaciones del mes
     * @param minimo       mínimo con que se juzgó
     */
    private void abrirPlan(Proveedor proveedor, PeriodoProveedor periodo, YearMonth mes,
            List<EvaluacionProveedor> evaluaciones, BigDecimal minimo) {
        String bajos = indicadoresMasBajos(evaluaciones);
        PlanMejora plan = new PlanMejora();
        plan.setProveedorId(proveedor.getId());
        plan.setPeriodoProveedorId(periodo.getId());
        plan.setHallazgo(recortar("Puntaje de " + MES.format(mes) + ": " + numero(periodo.getPuntaje()) + " (mínimo "
                + numero(minimo) + "). Indicadores más bajos: " + bajos, 1000));
        plan.setAMejorar(recortar(bajos, 300));
        plan = planRepository.save(plan);
        notificacionService.notificarRoles(ROLES_COMPRAS, EventoNotificacion.PLAN_MEJORA_ABIERTO,
                "Se abrió un plan de mejora para " + proveedor.getRazonSocial() + ": su puntaje de " + MES.format(mes)
                        + " fue " + numero(periodo.getPuntaje()) + ", por debajo del mínimo de " + numero(minimo));
        auditoriaService.exito(AccionAuditoria.PLAN_MEJORA_ABRIR, EntidadAuditada.PLAN_MEJORA, plan.getId(),
                "proveedor=" + proveedor.getId() + "; " + plan.getHallazgo());
    }

    /**
     * Marca al proveedor "en observación" por dos periodos seguidos bajo el mínimo y avisa a compras.
     *
     * @param proveedor proveedor
     * @param anterior  periodo anterior (bajo el mínimo)
     * @param actual    periodo actual (bajo el mínimo)
     */
    private void marcarEnObservacion(Proveedor proveedor, PeriodoProveedor anterior, PeriodoProveedor actual) {
        String motivo = recortar("Dos periodos seguidos bajo el mínimo: " + MES.format(anterior.getPeriodo()) + " "
                + numero(anterior.getPuntaje()) + ", " + MES.format(actual.getPeriodo()) + " "
                + numero(actual.getPuntaje()), 300);
        proveedor.setEnObservacionDesde(LocalDateTime.now());
        proveedor.setEnObservacionMotivo(motivo);
        proveedorRepository.save(proveedor);
        notificacionService.notificarRoles(ROLES_COMPRAS, EventoNotificacion.PROVEEDOR_EN_OBSERVACION,
                proveedor.getRazonSocial() + " quedó en observación: " + motivo
                        + ". Ya no se invita solo a las RFQ; invitarlo exige autorización y justificación");
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_OBSERVACION_MARCAR, EntidadAuditada.PROVEEDOR,
                proveedor.getId(), motivo);
    }

    /**
     * Salida automática: no tiene plan vigente y tiene un plan cumplido cerrado desde que entró en observación y antes
     * del fin del mes.
     *
     * @param proveedor proveedor en observación
     * @param finDeMes  primer instante del mes siguiente
     * @return {@code true} si puede salir de la observación
     */
    private boolean puedeSalir(Proveedor proveedor, LocalDateTime finDeMes) {
        return !planRepository.existsByProveedorIdAndEstadoIn(proveedor.getId(), VIGENTES)
                && planRepository.existsByProveedorIdAndEstadoAndCerradoEnGreaterThanEqualAndCerradoEnBefore(
                        proveedor.getId(), EstadoPlanMejora.CUMPLIDO, proveedor.getEnObservacionDesde(), finDeMes);
    }

    /**
     * Quita la marca "en observación" por salida automática.
     *
     * @param proveedor proveedor
     * @param mes       mes que lo dejó sobre el mínimo
     */
    private void quitarObservacion(Proveedor proveedor, YearMonth mes) {
        proveedor.setEnObservacionDesde(null);
        proveedor.setEnObservacionMotivo(null);
        proveedorRepository.save(proveedor);
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_OBSERVACION_QUITAR, EntidadAuditada.PROVEEDOR,
                proveedor.getId(), "automática: plan cumplido y puntaje de " + MES.format(mes) + " sobre el mínimo");
    }

    /**
     * Los dos indicadores con menor promedio del mes (solo cuentan los que tienen datos), con su valor.
     *
     * @param evaluaciones evaluaciones del mes de un proveedor
     * @return texto como {@code "Calidad 55,00, Puntualidad 60,00"}
     */
    private static String indicadoresMasBajos(List<EvaluacionProveedor> evaluaciones) {
        Map<String, Function<EvaluacionProveedor, BigDecimal>> indicadores = new LinkedHashMap<>();
        indicadores.put("Puntualidad", EvaluacionProveedor::getPuntualidad);
        indicadores.put("Cumplimiento de cantidad", EvaluacionProveedor::getCumplimientoCantidad);
        indicadores.put("Calidad", EvaluacionProveedor::getCalidad);
        indicadores.put("Precio", EvaluacionProveedor::getPrecio);
        indicadores.put("Respuesta", EvaluacionProveedor::getRespuesta);
        indicadores.put("Incidencias", EvaluacionProveedor::getIncidencias);
        List<Map.Entry<String, BigDecimal>> promedios = new ArrayList<>();
        indicadores.forEach((nombre, lector) -> {
            List<BigDecimal> valores = evaluaciones.stream().map(lector).filter(v -> v != null).toList();
            if (!valores.isEmpty()) {
                promedios.add(Map.entry(nombre, promedio(valores)));
            }
        });
        if (promedios.isEmpty()) {
            return "sin datos de indicadores";
        }
        return promedios.stream().sorted(Map.Entry.comparingByValue(Comparator.naturalOrder()))
                .limit(INDICADORES_EN_HALLAZGO).map(p -> p.getKey() + " " + numero(p.getValue()))
                .collect(Collectors.joining(", "));
    }

    /**
     * @param valores valores a promediar (no vacío)
     * @return promedio con 2 decimales, HALF_UP
     */
    private static BigDecimal promedio(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(valores.size()), 2, RoundingMode.HALF_UP);
    }

    /**
     * @param v valor
     * @return el valor con coma decimal, como se muestra en español
     */
    private static String numero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    /**
     * @param texto   texto
     * @param maximo  largo máximo
     * @return el texto recortado con puntos suspensivos si pasa del máximo
     */
    private static String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }

    /** @return la empresa del contexto */
    private Empresa empresaActual() {
        Long id = EmpresaContexto.requerida();
        return empresaRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Empresa", id));
    }
}
