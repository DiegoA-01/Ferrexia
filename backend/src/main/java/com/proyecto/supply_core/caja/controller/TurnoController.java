package com.proyecto.supply_core.caja.controller;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.proyecto.supply_core.caja.dto.AbrirTurnoRequest;
import com.proyecto.supply_core.caja.dto.AprobarTurnoRequest;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse.SoporteArqueo;
import com.proyecto.supply_core.caja.dto.ArqueoFinalRequest;
import com.proyecto.supply_core.caja.dto.CerrarTurnoRequest;
import com.proyecto.supply_core.caja.dto.EsperadoTurnoResponse;
import com.proyecto.supply_core.caja.dto.MovimientoCajaRequest;
import com.proyecto.supply_core.caja.dto.SemaforoArqueoResponse;
import com.proyecto.supply_core.caja.dto.TurnoAbiertoResponse;
import com.proyecto.supply_core.caja.dto.TurnoResponse;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.service.ArqueoService;
import com.proyecto.supply_core.caja.service.ArqueoSoporteService;
import com.proyecto.supply_core.caja.service.TurnoService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Turnos de caja (spec 003): abrir, retiros, gastos e ingresos, prearqueo y arqueo final (spec 066), y aprobación de
 * diferencias. Abren y cierran su turno el cajero y el supervisor; supervisión, el dueño y auditoría consultan todos.
 * <ul>
 *   <li>Mover efectivo y el cierre directo ({@code /cerrar}) no llevan permiso en el controlador: el servicio exige
 *       {@code TURNO_OPERAR} en el turno propio y {@code TURNO_OPERAR_AJENO} en el de otra persona (spec 048).</li>
 *   <li>Prearqueo a ciegas ({@code /prearqueo}), arqueo final ({@code /arqueo}) y soportes ({@code /soportes}): permiso
 *       {@code TURNO_OPERAR}; el servicio exige además {@code TURNO_OPERAR_AJENO} si el turno es de otra persona.</li>
 *   <li>El detalle del arqueo ({@code GET /arqueo}) y el recuento del supervisor ({@code /recuento}) piden
 *       {@code TURNO_VER} y {@code TURNO_SUPERVISAR}; el servicio decide qué ve cada quien.</li>
 * </ul>
 */
@RequiereModulo(Modulos.CAJA)
@RestController
@RequestMapping("/api/turnos")
@UsuarioInterno
public class TurnoController {

    private final TurnoService turnoService;
    private final ArqueoService arqueoService;
    private final ArqueoSoporteService arqueoSoporteService;

    /**
     * @param turnoService         lógica de turnos
     * @param arqueoService        prearqueo, arqueo final y recuento (spec 066)
     * @param arqueoSoporteService soportes del arqueo (spec 066)
     */
    public TurnoController(TurnoService turnoService, ArqueoService arqueoService,
            ArqueoSoporteService arqueoSoporteService) {
        this.turnoService = turnoService;
        this.arqueoService = arqueoService;
        this.arqueoSoporteService = arqueoSoporteService;
    }

    /**
     * @param request caja y base en efectivo
     * @return turno abierto (HTTP 201)
     */
    @PostMapping
    @RequierePermiso(Permisos.TURNO_OPERAR)
    @ResponseStatus(HttpStatus.CREATED)
    public TurnoResponse abrir(@Valid @RequestBody AbrirTurnoRequest request) {
        return turnoService.abrir(request);
    }

    /**
     * @return el turno abierto de la sesión (404 si no tiene)
     */
    @GetMapping("/actual")
    @RequierePermiso(Permisos.TURNO_OPERAR)
    public TurnoResponse actual() {
        return turnoService.actual();
    }

    /**
     * Último turno cerrado de la sesión (spec 048), para avisar al cajero si lo cerró otra persona.
     *
     * @return el turno cerrado más reciente, o 204 si no tiene ninguno
     */
    @GetMapping("/ultimo-cerrado")
    @RequierePermiso(Permisos.TURNO_OPERAR)
    public ResponseEntity<TurnoResponse> ultimoCerrado() {
        return turnoService.ultimoCerrado().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * Cajas con turno abierto de la empresa, con cajero, apertura y efectivo esperado (spec 048, D29). Solo quien puede
     * operar turnos de otros.
     *
     * @return turnos abiertos
     */
    @GetMapping("/abiertos")
    @RequierePermiso(Permisos.TURNO_OPERAR_AJENO)
    public List<TurnoAbiertoResponse> abiertos() {
        return turnoService.abiertos();
    }

    /**
     * @param id      turno
     * @param request retiro, gasto o ingreso con su autorización
     * @return turno con el movimiento
     */
    @PostMapping("/{id}/movimientos")
    public TurnoResponse registrarMovimiento(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody MovimientoCajaRequest request) {
        return turnoService.registrarMovimiento(id, request);
    }

    /**
     * @param id      turno
     * @param request lo contado (cierre ciego)
     * @return turno cerrado con esperado, contado y diferencias
     */
    @PostMapping("/{id}/cerrar")
    public TurnoResponse cerrar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody CerrarTurnoRequest request) {
        return turnoService.cerrar(id, request);
    }

    /**
     * Un intento del prearqueo a ciegas: cuenta todos los medios (o solo los que no cuadraron en un recuento) y recibe
     * un semáforo sin montos (spec 066). El primer intento deja el turno {@code EN_ARQUEO}.
     *
     * @param id      turno
     * @param request lo contado
     * @return semáforo por medio, sin dinero
     */
    @PostMapping("/{id}/prearqueo")
    @RequierePermiso(Permisos.TURNO_OPERAR)
    public SemaforoArqueoResponse prearqueo(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody CerrarTurnoRequest request) {
        return arqueoService.prearqueo(id, request);
    }

    /**
     * Semáforo del último intento, para retomar el prearqueo tras recargar (spec 066, D80).
     *
     * @param id turno
     * @return semáforo por medio, sin dinero
     */
    @GetMapping("/{id}/prearqueo")
    @RequierePermiso(Permisos.TURNO_OPERAR)
    public SemaforoArqueoResponse semaforo(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return arqueoService.semaforo(id);
    }

    /**
     * Arqueo final: cierra el turno con el último conteo del prearqueo (spec 066).
     *
     * @param id      turno en arqueo
     * @param request nota y aceptación de la diferencia
     * @return turno cerrado con esperado, contado y diferencias
     */
    @PostMapping("/{id}/arqueo")
    @RequierePermiso(Permisos.TURNO_OPERAR)
    public TurnoResponse arqueo(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody ArqueoFinalRequest request) {
        return turnoService.confirmarArqueo(id, request);
    }

    /**
     * Soporte opcional de un medio (cierre del datáfono, reporte del banco): PDF o imagen (spec 066).
     *
     * @param id      turno
     * @param medio   medio de pago que respalda el archivo
     * @param archivo PDF, PNG, JPG o WebP
     * @return el soporte guardado (HTTP 201)
     */
    @PostMapping(value = "/{id}/soportes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequierePermiso(Permisos.TURNO_OPERAR)
    @ResponseStatus(HttpStatus.CREATED)
    public SoporteArqueo subirSoporte(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @RequestParam @NotNull(message = "es obligatorio") MedioPago medio,
            @RequestPart("archivo") MultipartFile archivo) {
        return arqueoSoporteService.subir(id, medio, archivo);
    }

    /**
     * Intentos del arqueo con sus montos, soportes y medios sin soporte (spec 066). El cajero lo ve con el turno
     * cerrado; quien supervisa, siempre (salvo su propio turno vigente).
     *
     * @param id turno
     * @return detalle del arqueo
     */
    @GetMapping("/{id}/arqueo")
    @RequierePermiso(Permisos.TURNO_VER)
    public ArqueoDetalleResponse detalleArqueo(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return arqueoService.detalle(id);
    }

    /**
     * Recuento de un supervisor sobre un turno "Por aprobar": se guarda al lado del conteo del cajero y no cambia la
     * diferencia registrada (spec 066).
     *
     * @param id      turno
     * @param request lo contado en todos los medios
     * @return detalle del arqueo con el recuento
     */
    @PostMapping("/{id}/recuento")
    @RequierePermiso(Permisos.TURNO_SUPERVISAR)
    public ArqueoDetalleResponse recuento(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody CerrarTurnoRequest request) {
        return arqueoService.recuento(id, request);
    }

    /**
     * @param id      turno
     * @param request explicación de la diferencia
     * @return turno aprobado
     */
    @PostMapping("/{id}/aprobar")
    @RequierePermiso(Permisos.TURNO_SUPERVISAR)
    public TurnoResponse aprobar(@PathVariable @Positive(message = "debe ser un id válido") Long id,
            @Valid @RequestBody AprobarTurnoRequest request) {
        return turnoService.aprobar(id, request);
    }

    /**
     * @param estado     filtro por estado
     * @param pendientes solo los que esperan aprobación
     * @param cajaId     filtro por caja
     * @param pageable   página (20 por defecto)
     * @return turnos, los más recientes primero
     */
    @GetMapping
    @RequierePermiso(Permisos.TURNO_BUSCAR)
    public PageResponse<TurnoResponse> buscar(@RequestParam(required = false) EstadoTurno estado,
            @RequestParam(defaultValue = "false") boolean pendientes,
            @RequestParam(required = false) @Positive(message = "debe ser un id válido") Long cajaId,
            @PageableDefault(size = 20) Pageable pageable) {
        return turnoService.buscar(estado, pendientes, cajaId, pageable);
    }

    /**
     * Lo que debería haber en un turno (spec 021, decisión D20). El cajero no lo ve: cierra a ciegas. Mientras llega
     * el permiso "ver esperado de caja" (spec 022), lo ven el supervisor de ventas y el dueño.
     *
     * @param id turno
     * @return esperado por medio de pago y total
     */
    @GetMapping("/{id}/esperado")
    @RequierePermiso(Permisos.TURNO_SUPERVISAR)
    public EsperadoTurnoResponse esperado(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return turnoService.esperado(id);
    }

    /**
     * Detalle y tiquete Z de un turno (el cajero solo ve los suyos).
     *
     * @param id turno
     * @return turno con su libro de caja
     */
    @GetMapping("/{id}")
    @RequierePermiso(Permisos.TURNO_VER)
    public TurnoResponse obtener(@PathVariable @Positive(message = "debe ser un id válido") Long id) {
        return turnoService.obtener(id);
    }
}
