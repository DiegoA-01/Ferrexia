package com.proyecto.supply_core.plataforma.controller;

import java.time.LocalDate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.AnularPago;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.CambioEstadoPago;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.PagoNuevo;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.PagoResponse;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.ResumenPagos;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.VistaPrevia;
import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.service.PagoSuscripcionService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

/**
 * Consola de la plataforma: pagos de la suscripción de las empresas (spec 061). Solo con el token de la plataforma
 * (el filtro rechaza cualquier otro). Los pagos solo se registran; no hay pasarela.
 */
@RestController
@RequestMapping("/api/plataforma/pagos")
public class PlataformaPagoController {

    private final PagoSuscripcionService pagoService;

    /**
     * @param pagoService lógica de los pagos de suscripción
     */
    public PlataformaPagoController(PagoSuscripcionService pagoService) {
        this.pagoService = pagoService;
    }

    /**
     * Lista los pagos de 20 en 20 (por defecto), el más reciente primero.
     *
     * @param empresaId empresa (opcional)
     * @param estado    estado (opcional)
     * @param desde     fecha de pago mínima (opcional)
     * @param hasta     fecha de pago máxima (opcional)
     * @param page      página desde 0
     * @param size      tamaño de página (1 a 100)
     * @return página de pagos
     */
    @GetMapping
    public PageResponse<PagoResponse> listar(@RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) EstadoPagoSuscripcion estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Pageable pageable = PageRequest.of(page, size);
        return pagoService.buscar(empresaId, estado, desde, hasta, pageable);
    }

    /**
     * Totales por estado con los mismos filtros que la lista; los suma Java.
     *
     * @param empresaId empresa (opcional)
     * @param estado    estado (opcional)
     * @param desde     fecha de pago mínima (opcional)
     * @param hasta     fecha de pago máxima (opcional)
     * @return totales por estado y total recibido
     */
    @GetMapping("/resumen")
    public ResumenPagos resumen(@RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) EstadoPagoSuscripcion estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return pagoService.resumen(empresaId, estado, desde, hasta);
    }

    /**
     * Qué periodo cubriría un pago de {@code meses} (lo calcula el servidor). Errores: 400 si los meses no están
     * entre 1 y 120; 404 si la empresa no existe.
     *
     * @param empresaId empresa
     * @param meses     meses que cubriría
     * @return periodo y si reactivaría la empresa
     */
    @GetMapping("/vista-previa")
    public VistaPrevia vistaPrevia(@RequestParam @Positive(message = "debe ser un id válido") Long empresaId,
            @RequestParam @Min(1) @Max(value = 120, message = "máximo 120 meses (10 años)") int meses) {
        return pagoService.vistaPrevia(empresaId, meses);
    }

    /**
     * Registra un pago. Errores: 400 {@code REFERENCIA_OBLIGATORIA} o {@code ESTADO_INVALIDO}; 404 si la empresa no
     * existe; 409 {@code SUSCRIPCION_CANCELADA}.
     *
     * @param request datos del pago
     * @return pago registrado (HTTP 201)
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PagoResponse registrar(@Valid @RequestBody PagoNuevo request) {
        return pagoService.registrar(request);
    }

    /**
     * Cambia el estado de un pago (en proceso o recibido). Errores: 404 si no existe; 409
     * {@code TRANSICION_INVALIDA} o {@code SUSCRIPCION_CANCELADA}.
     *
     * @param id      id positivo
     * @param request estado nuevo
     * @return pago actualizado
     */
    @PatchMapping("/{id}/estado")
    public PagoResponse cambiarEstado(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody CambioEstadoPago request) {
        return pagoService.cambiarEstado(id, request);
    }

    /**
     * Anula un pago con motivo. Errores: 404 si no existe; 409 {@code PAGO_ANULADO} o
     * {@code PAGO_NO_ES_EL_ULTIMO} (un pago recibido solo se anula si es el último).
     *
     * @param id      id positivo
     * @param request motivo
     * @return pago anulado
     */
    @PostMapping("/{id}/anular")
    public PagoResponse anular(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody AnularPago request) {
        return pagoService.anular(id, request);
    }
}
