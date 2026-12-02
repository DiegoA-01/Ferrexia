package com.proyecto.supply_core.reporte.controller;

import java.time.LocalDate;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.reporte.dto.AnulacionesReporte;
import com.proyecto.supply_core.reporte.dto.CajaReporte;
import com.proyecto.supply_core.reporte.dto.CuadreResponse;
import com.proyecto.supply_core.reporte.dto.TableroVentas;
import com.proyecto.supply_core.reporte.dto.TableroVentasResumen;
import com.proyecto.supply_core.reporte.dto.VentaReporte;
import com.proyecto.supply_core.reporte.dto.VentasTurnoReporte;
import com.proyecto.supply_core.reporte.enums.AgrupacionVenta;
import com.proyecto.supply_core.reporte.enums.PeriodoTablero;
import com.proyecto.supply_core.reporte.service.AnulacionesReporteService;
import com.proyecto.supply_core.reporte.service.CajaReporteService;
import com.proyecto.supply_core.reporte.service.CuadreDiarioService;
import com.proyecto.supply_core.reporte.service.TableroVentasService;
import com.proyecto.supply_core.reporte.service.TableroVentasResumenService;
import com.proyecto.supply_core.reporte.service.VentaReporteService;
import com.proyecto.supply_core.security.annotation.RequiereModulo;
import com.proyecto.supply_core.security.annotation.RequierePermiso;
import com.proyecto.supply_core.security.annotation.UsuarioInterno;
import com.proyecto.supply_core.security.context.Modulos;
import com.proyecto.supply_core.security.context.Permisos;

/**
 * Reportes de ventas y caja, bloque de ventas del tablero y cuadre diario (spec 009). Solo lectura, salvo volver a
 * revisar un día del cuadre.
 */
@RequiereModulo(Modulos.VENTAS)
@RestController
@RequestMapping("/api/reportes")
@UsuarioInterno
public class VentaReporteController {

    private final VentaReporteService ventaReporte;
    private final CajaReporteService cajaReporte;
    private final TableroVentasService tablero;
    private final TableroVentasResumenService resumenTablero;
    private final CuadreDiarioService cuadre;
    private final AnulacionesReporteService anulaciones;
    private final com.proyecto.supply_core.reporte.service.VentaSinExistenciaService sinExistencia;

    /**
     * @param ventaReporte  ventas netas
     * @param cajaReporte   caja
     * @param tablero       bloque del tablero
     * @param resumenTablero resumen de ventas del tablero por periodo (spec 040)
     * @param cuadre        cuadre diario
     * @param sinExistencia ventas sin existencia (spec 030)
     * @param anulaciones   ventas anuladas (spec 049)
     */
    public VentaReporteController(VentaReporteService ventaReporte, CajaReporteService cajaReporte,
            TableroVentasService tablero, TableroVentasResumenService resumenTablero, CuadreDiarioService cuadre,
            com.proyecto.supply_core.reporte.service.VentaSinExistenciaService sinExistencia,
            AnulacionesReporteService anulaciones) {
        this.anulaciones = anulaciones;
        this.sinExistencia = sinExistencia;
        this.ventaReporte = ventaReporte;
        this.cajaReporte = cajaReporte;
        this.tablero = tablero;
        this.resumenTablero = resumenTablero;
        this.cuadre = cuadre;
    }

    /**
     * Ventas sin existencia (spec 030): lo que se vendió sin stock, lo pendiente y si ya se regularizó. Quien no ve
     * todas las ventas recibe solo lo suyo.
     *
     * @param desde      primer día (opcional)
     * @param hasta      último día (opcional)
     * @param productoId producto (opcional)
     * @param estado     PENDIENTE, REGULARIZADA o ANULADA (opcional)
     * @return filas, de la más reciente a la más vieja
     */
    @GetMapping("/ventas-sin-existencia")
    @RequierePermiso(Permisos.REPORTE_VENTAS)
    public java.util.List<com.proyecto.supply_core.reporte.dto.VentaSinExistenciaFila> ventasSinExistencia(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long productoId,
            @RequestParam(required = false) com.proyecto.supply_core.inventario.entity.FaltanteVenta.Estado estado) {
        return sinExistencia.reporte(desde, hasta, productoId, estado);
    }

    /**
     * Ventas netas del periodo. El cajero y el vendedor reciben solo lo suyo.
     *
     * @param desde   primer día (vacío = primer día del mes)
     * @param hasta   último día (vacío = hoy)
     * @param agrupar agrupación (vacío = por día)
     * @param sedeId  solo las cajas de esa sede (opcional; una sede de otra empresa da 404)
     * @return reporte (sin costo ni margen si no tiene el permiso REPORTE_MARGEN)
     */
    @GetMapping("/ventas")
    @RequierePermiso(Permisos.REPORTE_VENTAS)
    public VentaReporte ventas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) AgrupacionVenta agrupar, @RequestParam(required = false) Long sedeId) {
        return ventaReporte.reporte(desde, hasta, agrupar, sedeId);
    }

    /**
     * Ventas anuladas (spec 049). El periodo va por la fecha de la anulación, no por la de la venta. Los totales y las
     * anulaciones por persona son de todo el filtro; las filas van paginadas.
     *
     * @param desde        primer día de anulación (vacío = primer día del mes)
     * @param hasta        último día de anulación (vacío = hoy)
     * @param cajaId       solo esa caja (opcional)
     * @param cajeroId     solo las ventas de ese cajero (opcional)
     * @param anuladaPorId solo las anuladas por esa persona (opcional)
     * @param sedeId       solo las cajas de esa sede (opcional; una sede de otra empresa da 404)
     * @param pageable     página (por defecto 20 filas)
     * @return reporte calculado por Java
     */
    @GetMapping("/ventas/anuladas")
    @RequierePermiso(Permisos.REPORTE_VENTAS_DUENO)
    public AnulacionesReporte anuladas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long cajaId, @RequestParam(required = false) Long cajeroId,
            @RequestParam(required = false) Long anuladaPorId, @RequestParam(required = false) Long sedeId,
            @PageableDefault(size = 20) Pageable pageable) {
        return anulaciones.reporte(desde, hasta, cajaId, cajeroId, anuladaPorId, sedeId, pageable);
    }

    /**
     * Cierres, diferencias, retiros, gastos, anulaciones y descuentos autorizados del periodo.
     *
     * @param desde primer día (vacío = primer día del mes)
     * @param hasta último día (vacío = hoy)
     * @return reporte
     */
    @GetMapping("/caja")
    @RequierePermiso(Permisos.REPORTE_CAJA)
    public CajaReporte caja(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return cajaReporte.reporte(desde, hasta);
    }

    /**
     * Ventas por turno (spec 023): ventas por medio de pago, devoluciones, ingresos, egresos y diferencia de cada turno.
     *
     * @param desde  primer día (vacío = primer día del mes)
     * @param hasta  último día (vacío = hoy)
     * @param cajaId solo esa caja (vacío = todas)
     * @return reporte
     */
    @GetMapping("/caja/turnos")
    @RequierePermiso(Permisos.REPORTE_CAJA)
    public VentasTurnoReporte ventasPorTurno(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long cajaId) {
        return cajaReporte.ventasPorTurno(desde, hasta, cajaId);
    }

    /**
     * @return bloque de ventas del tablero del dueño (hoy y mes en curso)
     */
    @GetMapping("/tablero/ventas")
    @RequierePermiso(Permisos.REPORTE_VENTAS_DUENO)
    public TableroVentas tablero() {
        return tablero.tablero();
    }

    /**
     * Resumen de ventas del tablero por periodo (spec 040): medidor contra la meta o el promedio de 30 días, ticket
     * medio, anuladas, ventas por hora o por día (filtrables por medio de pago) y hora o día pico.
     *
     * @param periodo HOY, SEMANA o MES (vacío = HOY)
     * @param medio   código del medio de pago por el que se filtra la gráfica (vacío = todos)
     * @param sedeId  solo las cajas de esa sede (opcional; una sede de otra empresa da 404)
     * @return resumen calculado por Java
     */
    @GetMapping("/tablero/ventas/resumen")
    @RequierePermiso(Permisos.REPORTE_VENTAS_DUENO)
    public TableroVentasResumen resumenTablero(@RequestParam(required = false) PeriodoTablero periodo,
            @RequestParam(required = false) String medio, @RequestParam(required = false) Long sedeId) {
        return resumenTablero.resumen(periodo, medio, sedeId);
    }

    /**
     * @param soloDescuadres {@code true} para ver solo los días que no cuadran
     * @param pageable       página (por defecto el día más reciente primero)
     * @return días revisados por el cuadre
     */
    @GetMapping("/cuadre")
    @RequierePermiso(Permisos.REPORTE_VENTAS_DUENO)
    public PageResponse<CuadreResponse> cuadres(@RequestParam(defaultValue = "false") boolean soloDescuadres,
            @PageableDefault(size = 31, sort = "fecha", direction = Sort.Direction.DESC) Pageable pageable) {
        return cuadre.listar(soloDescuadres, pageable);
    }

    /**
     * Vuelve a revisar un día, por ejemplo después de corregir lo que no cuadraba.
     *
     * @param fecha día a revisar
     * @return resultado nuevo
     */
    @PostMapping("/cuadre/{fecha}")
    @RequierePermiso(Permisos.CUADRE_REVISAR)
    public CuadreResponse revisar(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return cuadre.revisar(fecha);
    }
}
