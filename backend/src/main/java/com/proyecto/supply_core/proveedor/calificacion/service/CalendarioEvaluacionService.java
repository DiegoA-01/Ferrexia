package com.proyecto.supply_core.proveedor.calificacion.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.calificacion.dto.CalendarioEvaluacionResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.RevisionResponse;
import com.proyecto.supply_core.proveedor.calificacion.entity.RevisionProveedor;
import com.proyecto.supply_core.proveedor.calificacion.repository.RevisionProveedorRepository;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.PercepcionProveedor;
import com.proyecto.supply_core.proveedor.repository.EvaluacionProveedorRepository;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Calendario de evaluaciones y percepción del proveedor (spec 059). El cuadrante de un proveedor es el más crítico de
 * sus evaluaciones del último año; los estratégicos y de cuello de botella se revisan cada mes, los apalancados cada
 * trimestre y los rutinarios cada semestre. No es el cronograma de reabastecimiento de la 058.
 */
@Service
public class CalendarioEvaluacionService {

    /** Ventana en que se buscan las evaluaciones que definen el cuadrante. */
    private static final int DIAS_DE_HISTORIA = 365;
    /** Cada cuántos meses se revisa un proveedor, según su cuadrante. */
    static final Map<Cuadrante, Integer> FRECUENCIA_MESES = frecuencias();

    private final EvaluacionProveedorRepository evaluacionRepository;
    private final ProveedorRepository proveedorRepository;
    private final RevisionProveedorRepository revisionRepository;
    private final AuditoriaService auditoriaService;

    /**
     * @param evaluacionRepository evaluaciones (cuadrante del último año)
     * @param proveedorRepository  proveedores
     * @param revisionRepository   revisiones hechas
     * @param auditoriaService     auditoría
     */
    public CalendarioEvaluacionService(EvaluacionProveedorRepository evaluacionRepository,
            ProveedorRepository proveedorRepository, RevisionProveedorRepository revisionRepository,
            AuditoriaService auditoriaService) {
        this.evaluacionRepository = evaluacionRepository;
        this.proveedorRepository = proveedorRepository;
        this.revisionRepository = revisionRepository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Calendario de la empresa: un proveedor por fila (los que no tienen evaluaciones del último año no aparecen).
     * Primero los pendientes, luego por fecha de la próxima revisión.
     *
     * @return filas del calendario
     */
    @Transactional(readOnly = true)
    public List<CalendarioEvaluacionResponse> calendario() {
        return calendario(LocalDate.now());
    }

    /**
     * Calendario a una fecha dada (para probarlo sin depender del reloj).
     *
     * @param hoy fecha de referencia
     * @return filas del calendario
     */
    @Transactional(readOnly = true)
    public List<CalendarioEvaluacionResponse> calendario(LocalDate hoy) {
        Map<Long, List<Cuadrante>> porProveedor = new HashMap<>();
        for (Object[] fila : evaluacionRepository.cuadrantesDesde(hoy.minusDays(DIAS_DE_HISTORIA).atStartOfDay())) {
            porProveedor.computeIfAbsent((Long) fila[0], k -> new java.util.ArrayList<>()).add((Cuadrante) fila[1]);
        }
        Map<Long, LocalDateTime> ultimas = new HashMap<>();
        for (Object[] fila : revisionRepository.ultimasRevisiones()) {
            ultimas.put((Long) fila[0], (LocalDateTime) fila[1]);
        }
        return proveedorRepository.findAllById(porProveedor.keySet()).stream().filter(p -> !p.estaEliminado())
                .map(p -> fila(p, Cuadrante.masCritico(porProveedor.get(p.getId())).orElseThrow(),
                        ultimas.get(p.getId()), hoy))
                .sorted(Comparator.comparing(CalendarioEvaluacionResponse::pendiente).reversed()
                        .thenComparing(CalendarioEvaluacionResponse::proxima)
                        .thenComparing(CalendarioEvaluacionResponse::razonSocial))
                .toList();
    }

    /**
     * Registra una revisión del proveedor con su nota y, si aplica, su percepción.
     *
     * @param proveedorId proveedor
     * @param nota        nota de la revisión
     * @param percepcion  percepción o {@code null}; solo en estratégicos y cuello de botella
     * @return la revisión guardada
     * @throws NoEncontradoException si el proveedor no existe en la empresa
     * @throws NegocioException      ({@code PERCEPCION_NO_APLICA}) si trae percepción y su cuadrante actual no es crítico
     */
    @Transactional
    public RevisionResponse registrarRevision(Long proveedorId, String nota, PercepcionProveedor percepcion) {
        Proveedor p = proveedorRepository.findById(proveedorId)
                .orElseThrow(() -> new NoEncontradoException("Proveedor", proveedorId));
        Optional<Cuadrante> cuadrante = Cuadrante.masCritico(evaluacionRepository.cuadrantesDeProveedorDesde(
                proveedorId, LocalDate.now().minusDays(DIAS_DE_HISTORIA).atStartOfDay()));
        if (percepcion != null && !cuadrante.map(Cuadrante::critico).orElse(false)) {
            throw new NegocioException("PERCEPCION_NO_APLICA", "La percepción solo se registra en proveedores "
                    + "estratégicos o de cuello de botella; " + p.getRazonSocial() + " no lo es");
        }
        RevisionProveedor guardada = revisionRepository.save(new RevisionProveedor(proveedorId,
                cuadrante.orElse(null), percepcion, nota.trim(), SesionActual.usuario().id()));
        if (percepcion != null) {
            p.setPercepcion(percepcion);
            proveedorRepository.save(p);
        }
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_REVISION, EntidadAuditada.PROVEEDOR, proveedorId,
                "cuadrante=" + cuadrante.map(Enum::name).orElse("sin clasificar") + "; percepción="
                        + (percepcion == null ? "sin cambio" : percepcion.name()));
        return RevisionResponse.of(guardada);
    }

    /**
     * Revisiones de un proveedor, las más nuevas primero.
     *
     * @param proveedorId proveedor
     * @param pageable    página
     * @return página de revisiones
     * @throws NoEncontradoException si el proveedor no existe en la empresa
     */
    @Transactional(readOnly = true)
    public PageResponse<RevisionResponse> revisiones(Long proveedorId, Pageable pageable) {
        if (!proveedorRepository.existsById(proveedorId)) {
            throw new NoEncontradoException("Proveedor", proveedorId);
        }
        return PageResponse.of(revisionRepository.findByProveedorIdOrderByCreadoEnDescIdDesc(proveedorId,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())), RevisionResponse::of);
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * @param p         proveedor
     * @param cuadrante cuadrante más crítico del último año
     * @param ultima    última revisión o {@code null}
     * @param hoy       fecha de referencia
     * @return fila del calendario
     */
    private static CalendarioEvaluacionResponse fila(Proveedor p, Cuadrante cuadrante, LocalDateTime ultima,
            LocalDate hoy) {
        int frecuencia = FRECUENCIA_MESES.get(cuadrante);
        LocalDate ultimaFecha = ultima == null ? null : ultima.toLocalDate();
        LocalDate proxima = ultimaFecha == null ? hoy : ultimaFecha.plusMonths(frecuencia);
        return new CalendarioEvaluacionResponse(p.getId(), p.getRazonSocial(), cuadrante, frecuencia, ultimaFecha,
                proxima, !proxima.isAfter(hoy), p.getPercepcion());
    }

    /** @return meses entre revisiones de cada cuadrante */
    private static Map<Cuadrante, Integer> frecuencias() {
        Map<Cuadrante, Integer> m = new EnumMap<>(Cuadrante.class);
        m.put(Cuadrante.ESTRATEGICO, 1);
        m.put(Cuadrante.CUELLO_BOTELLA, 1);
        m.put(Cuadrante.APALANCADO, 3);
        m.put(Cuadrante.RUTINARIO, 6);
        return m;
    }
}
