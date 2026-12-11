package com.proyecto.supply_core.proveedor.calificacion.controller;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.PeriodoProveedorResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraAbrirRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraActualizarRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraCerrarRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.QuitarObservacionRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.RevisionRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.RevisionResponse;
import com.proyecto.supply_core.proveedor.calificacion.service.CalendarioEvaluacionService;
import com.proyecto.supply_core.proveedor.calificacion.service.PeriodoProveedorService;
import com.proyecto.supply_core.proveedor.calificacion.service.PlanMejoraService;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

/**
 * Periodos, planes de mejora y marca "en observación" de un proveedor (spec 059, parte C). Verlos exige
 * {@code PROVEEDOR_VER}; gestionarlos, {@code PLAN_MEJORA_GESTIONAR}.
 */
@RequiereModulo(Modulos.PROVEEDORES)
@RestController
@RequestMapping("/api/proveedores")
@UsuarioInterno
@Validated
public class ProveedorPlanesController {

    private final PeriodoProveedorService periodoService;
    private final PlanMejoraService planService;
    private final CalendarioEvaluacionService calendarioService;

    /**
     * @param periodoService puntaje por periodo
     * @param planService    planes de mejora y observación
     * @param calendarioService revisiones y percepción
     */
    public ProveedorPlanesController(PeriodoProveedorService periodoService, PlanMejoraService planService,
            CalendarioEvaluacionService calendarioService) {
        this.calendarioService = calendarioService;
        this.periodoService = periodoService;
        this.planService = planService;
    }

    /**
     * Puntaje del proveedor en cada mes procesado.
     *
     * @param id proveedor
     * @return periodos, del más reciente al más viejo
     */
    @GetMapping("/{id}/periodos")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public List<PeriodoProveedorResponse> periodos(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return periodoService.deProveedor(id);
    }

    /**
     * Planes de mejora del proveedor, los más nuevos primero.
     *
     * @param id       proveedor
     * @param pageable página
     * @return página de planes
     */
    @GetMapping("/{id}/planes-mejora")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public PageResponse<PlanMejoraResponse> planes(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PageableDefault(size = 20) Pageable pageable) {
        return planService.deProveedor(id, pageable);
    }

    /**
     * Abre un plan de mejora a mano.
     *
     * @param id      proveedor
     * @param request hallazgo
     * @return plan abierto
     */
    @PostMapping("/{id}/planes-mejora")
    @ResponseStatus(HttpStatus.CREATED)
    @RequierePermiso(Permisos.PLAN_MEJORA_GESTIONAR)
    public PlanMejoraResponse abrir(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody PlanMejoraAbrirRequest request) {
        return planService.abrirManual(id, request.hallazgo());
    }

    /**
     * Define la acción, el responsable y la fecha de compromiso de un plan.
     *
     * @param id      proveedor
     * @param planId  plan
     * @param request datos
     * @return plan actualizado
     */
    @PutMapping("/{id}/planes-mejora/{planId}")
    @RequierePermiso(Permisos.PLAN_MEJORA_GESTIONAR)
    public PlanMejoraResponse actualizar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PathVariable @Positive(message = "debe ser un id válido") Long planId,
            @Valid @RequestBody PlanMejoraActualizarRequest request) {
        return planService.actualizar(id, planId, request);
    }

    /**
     * Comunica el plan al proveedor por el registro de avisos.
     *
     * @param id     proveedor
     * @param planId plan
     * @return plan en curso
     */
    @PostMapping("/{id}/planes-mejora/{planId}/comunicar")
    @RequierePermiso(Permisos.PLAN_MEJORA_GESTIONAR)
    public PlanMejoraResponse comunicar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PathVariable @Positive(message = "debe ser un id válido") Long planId) {
        return planService.comunicar(id, planId);
    }

    /**
     * Cierra el plan como cumplido o incumplido.
     *
     * @param id      proveedor
     * @param planId  plan
     * @param request resultado y observación
     * @return plan cerrado
     */
    @PostMapping("/{id}/planes-mejora/{planId}/cerrar")
    @RequierePermiso(Permisos.PLAN_MEJORA_GESTIONAR)
    public PlanMejoraResponse cerrar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PathVariable @Positive(message = "debe ser un id válido") Long planId,
            @Valid @RequestBody PlanMejoraCerrarRequest request) {
        return planService.cerrar(id, planId, request);
    }

    /**
     * Quita a mano la marca "en observación".
     *
     * @param id      proveedor
     * @param request motivo
     */
    @PostMapping("/{id}/observacion/quitar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequierePermiso(Permisos.PLAN_MEJORA_GESTIONAR)
    public void quitarObservacion(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody QuitarObservacionRequest request) {
        planService.quitarObservacion(id, request.motivo());
    }

    /**
     * Revisiones del proveedor, las más nuevas primero.
     *
     * @param id       proveedor
     * @param pageable página
     * @return página de revisiones
     */
    @GetMapping("/{id}/revisiones")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public PageResponse<RevisionResponse> revisiones(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @PageableDefault(size = 20) Pageable pageable) {
        return calendarioService.revisiones(id, pageable);
    }

    /**
     * Registra una revisión del proveedor (nota y, si aplica, percepción).
     *
     * @param id      proveedor
     * @param request nota y percepción
     * @return la revisión guardada
     */
    @PostMapping("/{id}/revisiones")
    @ResponseStatus(HttpStatus.CREATED)
    @RequierePermiso(Permisos.PLAN_MEJORA_GESTIONAR)
    public RevisionResponse revisar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody RevisionRequest request) {
        return calendarioService.registrarRevision(id, request.nota(), request.percepcion());
    }
}
