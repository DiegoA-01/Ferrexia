package com.proyecto.supply_core.proveedor.calificacion.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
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
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraActualizarRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraCerrarRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraResponse;
import com.proyecto.supply_core.proveedor.calificacion.entity.PlanMejora;
import com.proyecto.supply_core.proveedor.calificacion.repository.PlanMejoraRepository;
import com.proyecto.supply_core.proveedor.entity.AvisoProveedor;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.proveedor.service.AvisoProveedorService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Plan de mejora de un proveedor (spec 059, parte C): abrirlo a mano, definir acción, responsable y fecha, comunicarlo
 * al proveedor, cerrarlo y quitar la marca "en observación". Todas las búsquedas son por plan y proveedor de la empresa
 * de la sesión: lo ajeno o de otra empresa es 404. Lo que sale al proveedor lo arma esta clase y nunca incluye el
 * hallazgo interno, el cuadrante, los pesos ni el mínimo.
 */
@Service
public class PlanMejoraService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy",
            Locale.of("es", "CO"));
    private static final List<EstadoPlanMejora> VIGENTES = List.of(EstadoPlanMejora.ABIERTO, EstadoPlanMejora.EN_CURSO);
    /** Largo mínimo del motivo para quitar la observación. */
    private static final int MOTIVO_MINIMO = 10;

    private final PlanMejoraRepository planRepository;
    private final ProveedorRepository proveedorRepository;
    private final UsuarioRepository usuarioRepository;
    private final AvisoProveedorService avisoProveedorService;
    private final AuditoriaService auditoriaService;

    /**
     * @param planRepository        planes de mejora
     * @param proveedorRepository   proveedores
     * @param usuarioRepository     usuarios (responsable del plan)
     * @param avisoProveedorService avisos al proveedor (spec 051)
     * @param auditoriaService      auditoría
     */
    public PlanMejoraService(PlanMejoraRepository planRepository, ProveedorRepository proveedorRepository,
            UsuarioRepository usuarioRepository, AvisoProveedorService avisoProveedorService,
            AuditoriaService auditoriaService) {
        this.planRepository = planRepository;
        this.proveedorRepository = proveedorRepository;
        this.usuarioRepository = usuarioRepository;
        this.avisoProveedorService = avisoProveedorService;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Abre un plan de mejora a mano.
     *
     * @param proveedorId proveedor
     * @param hallazgo    qué hay que mejorar (queda también como lo que se le comunica, recortado a 300)
     * @return plan abierto
     * @throws NoEncontradoException si el proveedor no existe en la empresa
     * @throws NegocioException      ({@code PLAN_MEJORA_ABIERTO_EXISTE}) si ya tiene un plan abierto o en curso
     */
    @Transactional
    public PlanMejoraResponse abrirManual(Long proveedorId, String hallazgo) {
        Proveedor p = proveedor(proveedorId);
        if (planRepository.existsByProveedorIdAndEstadoIn(proveedorId, VIGENTES)) {
            throw new NegocioException("PLAN_MEJORA_ABIERTO_EXISTE",
                    p.getRazonSocial() + " ya tiene un plan de mejora abierto o en curso");
        }
        String texto = hallazgo.trim();
        PlanMejora plan = new PlanMejora();
        plan.setProveedorId(proveedorId);
        plan.setHallazgo(texto);
        plan.setAMejorar(recortar(texto, 300));
        plan.setCreadoPorUsuarioId(usuarioActual());
        plan = planRepository.save(plan);
        auditoriaService.exito(AccionAuditoria.PLAN_MEJORA_ABRIR, EntidadAuditada.PLAN_MEJORA, plan.getId(),
                "proveedor=" + proveedorId + "; manual; " + recortar(texto, 200));
        return PlanMejoraResponse.of(plan, p.getRazonSocial());
    }

    /**
     * Define la acción, el responsable y la fecha de compromiso de un plan vigente. Es un reemplazo total: lo que
     * llegue nulo se borra. El responsable debe ser un usuario interno activo de la empresa. La fecha pasada solo se
     * rechaza si cambia respecto a la guardada.
     *
     * @param proveedorId proveedor
     * @param planId      plan
     * @param r           datos nuevos
     * @return plan actualizado
     * @throws NoEncontradoException   si el plan, el proveedor o el responsable (interno y activo) no existen en la
     *                                 empresa
     * @throws NegocioException        ({@code PLAN_MEJORA_CERRADO}) si el plan ya está cerrado; ({@code
     *                                 PLAN_MEJORA_INCOMPLETO}) si está en curso y falta la acción o la fecha
     * @throws ParametroInvalidoException ({@code FECHA_COMPROMISO_PASADA}) si la fecha cambió y ya pasó
     */
    @Transactional
    public PlanMejoraResponse actualizar(Long proveedorId, Long planId, PlanMejoraActualizarRequest r) {
        Proveedor p = proveedor(proveedorId);
        PlanMejora plan = plan(proveedorId, planId);
        exigirVigente(plan);
        boolean sinAccion = r.accion() == null || r.accion().isBlank();
        if (plan.getEstado() == EstadoPlanMejora.EN_CURSO && (sinAccion || r.fechaCompromiso() == null)) {
            throw new NegocioException("PLAN_MEJORA_INCOMPLETO",
                    "Un plan en curso no puede quedar sin acción o sin fecha de compromiso");
        }
        if (r.responsableUsuarioId() != null) {
            usuarioRepository.findById(r.responsableUsuarioId())
                    .filter(u -> u.getProveedorId() == null && u.isActivo())
                    .orElseThrow(() -> new NoEncontradoException("Usuario", r.responsableUsuarioId()));
        }
        if (r.fechaCompromiso() != null && !r.fechaCompromiso().equals(plan.getFechaCompromiso())
                && r.fechaCompromiso().isBefore(LocalDate.now())) {
            throw new ParametroInvalidoException("FECHA_COMPROMISO_PASADA",
                    "La fecha de compromiso no puede ser anterior a hoy");
        }
        plan.setAccion(r.accion() == null || r.accion().isBlank() ? null : r.accion().trim());
        plan.setResponsableUsuarioId(r.responsableUsuarioId());
        plan.setFechaCompromiso(r.fechaCompromiso());
        auditoriaService.exito(AccionAuditoria.PLAN_MEJORA_ACTUALIZAR, EntidadAuditada.PLAN_MEJORA, planId,
                "proveedor=" + proveedorId + "; responsable=" + r.responsableUsuarioId() + "; fecha="
                        + r.fechaCompromiso());
        return PlanMejoraResponse.of(plan, p.getRazonSocial());
    }

    /**
     * Comunica el plan al proveedor por el registro de avisos de la 051 y lo pasa a EN_CURSO. El texto lo arma esta
     * clase con lo que debe mejorar, la acción y la fecha: nunca el hallazgo interno, el cuadrante, los pesos ni el
     * mínimo.
     *
     * @param proveedorId proveedor
     * @param planId      plan
     * @return plan en curso
     * @throws NoEncontradoException si el plan o el proveedor no existen en la empresa
     * @throws NegocioException      ({@code PLAN_MEJORA_INCOMPLETO}) si falta la acción o la fecha; ({@code
     *                               PLAN_MEJORA_CERRADO}) si ya está cerrado
     */
    @Transactional
    public PlanMejoraResponse comunicar(Long proveedorId, Long planId) {
        Proveedor p = proveedor(proveedorId);
        PlanMejora plan = plan(proveedorId, planId);
        exigirVigente(plan);
        if (plan.getAccion() == null || plan.getAccion().isBlank() || plan.getFechaCompromiso() == null) {
            throw new NegocioException("PLAN_MEJORA_INCOMPLETO",
                    "Defina la acción y la fecha de compromiso antes de comunicar el plan al proveedor");
        }
        AvisoProveedor aviso = avisoProveedorService.avisar(p, EventoNotificacion.PLAN_MEJORA_COMUNICADO, null, null,
                mensajeParaProveedor(plan));
        plan.setAvisoProveedorId(aviso.getId());
        plan.setComunicadoEn(LocalDateTime.now());
        plan.setEstado(EstadoPlanMejora.EN_CURSO);
        auditoriaService.exito(AccionAuditoria.PLAN_MEJORA_COMUNICAR, EntidadAuditada.PLAN_MEJORA, planId,
                "proveedor=" + proveedorId + "; aviso=" + aviso.getId());
        return PlanMejoraResponse.of(plan, p.getRazonSocial());
    }

    /**
     * Cierra un plan vigente como cumplido o incumplido.
     *
     * @param proveedorId proveedor
     * @param planId      plan
     * @param r           resultado (CUMPLIDO o INCUMPLIDO) y observación
     * @return plan cerrado
     * @throws NoEncontradoException   si el plan o el proveedor no existen en la empresa
     * @throws NegocioException        ({@code PLAN_MEJORA_CERRADO}) si ya está cerrado
     * @throws ParametroInvalidoException ({@code RESULTADO_INVALIDO}) si el resultado no es CUMPLIDO ni INCUMPLIDO;
     *                                    ({@code OBSERVACION_OBLIGATORIA}) si no hay observación
     */
    @Transactional
    public PlanMejoraResponse cerrar(Long proveedorId, Long planId, PlanMejoraCerrarRequest r) {
        Proveedor p = proveedor(proveedorId);
        PlanMejora plan = plan(proveedorId, planId);
        exigirVigente(plan);
        if (r.resultado() == null || r.resultado().vigente()) {
            throw new ParametroInvalidoException("RESULTADO_INVALIDO", "El resultado debe ser CUMPLIDO o INCUMPLIDO");
        }
        if (r.observacion() == null || r.observacion().isBlank()) {
            throw new ParametroInvalidoException("OBSERVACION_OBLIGATORIA", "La observación del cierre es obligatoria");
        }
        plan.setEstado(r.resultado());
        plan.setObservacionCierre(r.observacion().trim());
        plan.setCerradoEn(LocalDateTime.now());
        plan.setCerradoPorUsuarioId(usuarioActual());
        auditoriaService.exito(AccionAuditoria.PLAN_MEJORA_CERRAR, EntidadAuditada.PLAN_MEJORA, planId,
                "proveedor=" + proveedorId + "; " + r.resultado() + "; " + recortar(plan.getObservacionCierre(), 200));
        return PlanMejoraResponse.of(plan, p.getRazonSocial());
    }

    /**
     * Quita a mano la marca "en observación" de un proveedor.
     *
     * @param proveedorId proveedor
     * @param motivo      por qué se quita (mínimo 10 caracteres)
     * @throws NoEncontradoException   si el proveedor no existe en la empresa
     * @throws ParametroInvalidoException ({@code MOTIVO_OBLIGATORIO}) si el motivo tiene menos de 10 caracteres
     * @throws NegocioException        ({@code PROVEEDOR_NO_EN_OBSERVACION}) si el proveedor no está en observación
     */
    @Transactional
    public void quitarObservacion(Long proveedorId, String motivo) {
        Proveedor p = proveedor(proveedorId);
        if (motivo == null || motivo.trim().length() < MOTIVO_MINIMO) {
            throw new ParametroInvalidoException("MOTIVO_OBLIGATORIO",
                    "El motivo debe tener al menos " + MOTIVO_MINIMO + " caracteres");
        }
        if (!p.estaEnObservacion()) {
            throw new NegocioException("PROVEEDOR_NO_EN_OBSERVACION", p.getRazonSocial() + " no está en observación");
        }
        p.setEnObservacionDesde(null);
        p.setEnObservacionMotivo(null);
        proveedorRepository.save(p);
        auditoriaService.exito(AccionAuditoria.PROVEEDOR_OBSERVACION_QUITAR, EntidadAuditada.PROVEEDOR, proveedorId,
                "manual: " + recortar(motivo.trim(), 250));
    }

    /**
     * Planes de un proveedor, los más nuevos primero.
     *
     * @param proveedorId proveedor
     * @param pageable    página
     * @return página de planes
     * @throws NoEncontradoException si el proveedor no existe en la empresa
     */
    @Transactional(readOnly = true)
    public PageResponse<PlanMejoraResponse> deProveedor(Long proveedorId, Pageable pageable) {
        Proveedor p = proveedor(proveedorId);
        return PageResponse.of(planRepository.findByProveedorIdOrderByCreadoEnDescIdDesc(proveedorId, sinOrden(pageable)),
                plan -> PlanMejoraResponse.of(plan, p.getRazonSocial()));
    }

    /**
     * Bandeja de planes de la empresa.
     *
     * @param estado   estado o {@code null} para todos
     * @param pageable página
     * @return página de planes con el nombre de cada proveedor
     */
    @Transactional(readOnly = true)
    public PageResponse<PlanMejoraResponse> bandeja(EstadoPlanMejora estado, Pageable pageable) {
        Page<PlanMejora> pagina = estado == null
                ? planRepository.findAllByOrderByCreadoEnDescIdDesc(sinOrden(pageable))
                : planRepository.findByEstadoOrderByCreadoEnDescIdDesc(estado, sinOrden(pageable));
        Set<Long> ids = pagina.getContent().stream().map(PlanMejora::getProveedorId).collect(Collectors.toSet());
        Map<Long, String> nombres = proveedorRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Proveedor::getId, Proveedor::getRazonSocial, (a, b) -> a));
        return PageResponse.of(pagina, plan -> PlanMejoraResponse.of(plan, nombres.get(plan.getProveedorId())));
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Arma el aviso para el proveedor: qué mejorar, la acción y la fecha.
     *
     * @param plan plan con acción y fecha
     * @return texto del aviso, sin datos internos
     */
    static String mensajeParaProveedor(PlanMejora plan) {
        StringBuilder m = new StringBuilder("Revisamos su desempeño como proveedor y acordamos un plan de mejora.\n");
        if (plan.getAMejorar() != null && !plan.getAMejorar().isBlank()) {
            m.append("\nQué mejorar: ").append(plan.getAMejorar().trim());
        }
        m.append("\nAcción acordada: ").append(plan.getAccion().trim());
        m.append("\nFecha de compromiso: ").append(FECHA.format(plan.getFechaCompromiso()));
        m.append("\n\nGracias por su colaboración.");
        return m.toString();
    }

    /**
     * @param proveedorId proveedor
     * @return el proveedor de la empresa
     */
    private Proveedor proveedor(Long proveedorId) {
        return proveedorRepository.findById(proveedorId)
                .orElseThrow(() -> new NoEncontradoException("Proveedor", proveedorId));
    }

    /**
     * @param proveedorId proveedor
     * @param planId      plan
     * @return el plan bloqueado, que debe ser de ese proveedor y de la empresa
     */
    private PlanMejora plan(Long proveedorId, Long planId) {
        return planRepository.bloquear(planId, proveedorId)
                .orElseThrow(() -> new NoEncontradoException("Plan de mejora", planId));
    }

    /**
     * @param plan plan a modificar
     * @throws NegocioException si ya está cerrado
     */
    private static void exigirVigente(PlanMejora plan) {
        if (!plan.getEstado().vigente()) {
            throw new NegocioException("PLAN_MEJORA_CERRADO", "El plan ya está " + plan.getEstado());
        }
    }

    /**
     * @param pageable página pedida
     * @return la misma página sin orden (el orden ya lo fija la consulta)
     */
    private static Pageable sinOrden(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }

    /**
     * @param texto  texto
     * @param maximo largo máximo
     * @return el texto recortado con puntos suspensivos si pasa del máximo
     */
    private static String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }

    /** @return quien actúa, o {@code null} fuera de una sesión */
    private static Long usuarioActual() {
        return SesionActual.opcional().map(UsuarioAutenticado::id).orElse(null);
    }
}
