package com.proyecto.supply_core.proveedor.calificacion.controller;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.calificacion.dto.CalendarioEvaluacionResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.MinimoRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosCalificacionResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.ProcesoPeriodoResponse;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosIndicadores;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosVigentesResponse;
import com.proyecto.supply_core.proveedor.calificacion.service.CalendarioEvaluacionService;
import com.proyecto.supply_core.proveedor.calificacion.service.PesosCalificacionService;
import com.proyecto.supply_core.proveedor.calificacion.service.PeriodoProveedorService;
import com.proyecto.supply_core.proveedor.calificacion.service.PlanMejoraService;
import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.Valid;

/**
 * Pesos para calificar proveedores por cuadrante y puntaje mínimo (spec 059). Los ve quien puede ver proveedores; los
 * cambia quien tiene {@code PESOS_PROVEEDOR_GESTIONAR}.
 */
@RequiereModulo(Modulos.PROVEEDORES)
@RestController
@RequestMapping("/api/proveedores/calificacion")
@UsuarioInterno
@Validated
public class CalificacionProveedorController {

    private final PesosCalificacionService pesosService;
    private final PlanMejoraService planService;
    private final PeriodoProveedorService periodoService;
    private final CalendarioEvaluacionService calendarioService;

    /**
     * @param pesosService pesos y puntaje mínimo
     * @param planService  planes de mejora (bandeja)
     * @param periodoService periodos de proveedores
     * @param calendarioService calendario de evaluaciones
     */
    public CalificacionProveedorController(PesosCalificacionService pesosService, PlanMejoraService planService,
            PeriodoProveedorService periodoService, CalendarioEvaluacionService calendarioService) {
        this.calendarioService = calendarioService;
        this.planService = planService;
        this.periodoService = periodoService;
        this.pesosService = pesosService;
    }

    /** @return los pesos vigentes de los cuatro cuadrantes y el puntaje mínimo */
    @GetMapping("/pesos")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public PesosVigentesResponse pesos() {
        return pesosService.vigentes();
    }

    /**
     * Cambia los pesos de un cuadrante (crea una versión nueva; la anterior queda de histórico).
     *
     * @param cuadrante cuadrante
     * @param pesos     los seis pesos, que deben sumar 100
     * @return versión nueva
     */
    @PutMapping("/pesos/{cuadrante}")
    @RequierePermiso(Permisos.PESOS_PROVEEDOR_GESTIONAR)
    public PesosCalificacionResponse cambiarPesos(@PathVariable Cuadrante cuadrante,
            @Valid @RequestBody PesosIndicadores pesos) {
        return pesosService.cambiar(cuadrante, pesos);
    }

    /**
     * Historial de versiones de pesos, de la más nueva a la más vieja.
     *
     * @param cuadrante cuadrante, opcional
     * @param pageable  página
     * @return página de versiones
     */
    @GetMapping("/pesos/historial")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public PageResponse<PesosCalificacionResponse> historial(@RequestParam(required = false) Cuadrante cuadrante,
            @PageableDefault(size = 20) Pageable pageable) {
        return pesosService.historial(cuadrante, pageable);
    }

    /**
     * Cambia el puntaje mínimo de la empresa.
     *
     * @param request mínimo nuevo, de 0 a 100
     * @return pesos vigentes y el mínimo guardado
     */
    @PutMapping("/minimo")
    @RequierePermiso(Permisos.PESOS_PROVEEDOR_GESTIONAR)
    public PesosVigentesResponse cambiarMinimo(@Valid @RequestBody MinimoRequest request) {
        return pesosService.cambiarMinimo(request.puntajeMinimo());
    }

    /**
     * Bandeja de planes de mejora de la empresa.
     *
     * @param estado   estado, opcional
     * @param pageable página
     * @return página de planes con el nombre del proveedor
     */
    @GetMapping("/planes")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public PageResponse<PlanMejoraResponse> planes(@RequestParam(required = false) EstadoPlanMejora estado,
            @PageableDefault(size = 20) Pageable pageable) {
        return planService.bandeja(estado, pageable);
    }

    /**
     * Procesa solo el mes anterior de la empresa de la sesión (para la demostración y si el proceso diario no corrió).
     * Nunca procesa el mes en curso.
     *
     * @return resumen de lo hecho
     */
    @PostMapping("/periodos/procesar")
    @RequierePermiso(Permisos.PLAN_MEJORA_GESTIONAR)
    public ProcesoPeriodoResponse procesarMesAnterior() {
        return periodoService.procesarMesAnterior();
    }

    /** @return el calendario de evaluaciones: cuándo toca revisar a cada proveedor, los pendientes primero */
    @GetMapping("/calendario")
    @RequierePermiso(Permisos.PROVEEDOR_VER)
    public List<CalendarioEvaluacionResponse> calendario() {
        return calendarioService.calendario();
    }
}
