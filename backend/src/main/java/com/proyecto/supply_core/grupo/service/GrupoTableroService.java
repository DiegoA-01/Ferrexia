package com.proyecto.supply_core.grupo.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.TableroEmpresaResponse;
import com.proyecto.supply_core.grupo.dto.GrupoDtos.TableroGrupoResponse;
import com.proyecto.supply_core.reporte.enums.AgrupacionVenta;
import com.proyecto.supply_core.reporte.service.ReporteService;
import com.proyecto.supply_core.reporte.service.VentaReporteService;
import com.proyecto.supply_core.security.dto.SedeDuenoResponse;

/**
 * Tablero del dueño (specs 035 y 065): ventas netas, compras e inventario valorizado de cada sede del dueño y el total.
 * Las sedes salen de {@link DuenoSedesService#misSedes()} (las del dueño de la sesión, con vínculo activo y suscripción
 * que deja entrar). Cada sede se lee dentro de su propio contexto ({@code EmpresaContexto.como}) con los mismos cálculos
 * de sus reportes, así que lo que suma el dueño es exactamente lo que ve cada empresa. Java suma y redondea (pesos, dos
 * decimales); nada se calcula en el frontend. No es transaccional: recorre empresas.
 */
@Service
public class GrupoTableroService {

    private static final int ESCALA = 2;

    private final DuenoSedesService sedesService;
    private final EmpresaRepository empresaRepository;
    private final VentaReporteService ventaReporte;
    private final ReporteService reporteService;

    /**
     * @param sedesService      sedes del dueño de la sesión
     * @param empresaRepository razón social de cada sede
     * @param ventaReporte      ventas netas de una empresa
     * @param reporteService    compras e inventario valorizado de una empresa
     */
    public GrupoTableroService(DuenoSedesService sedesService, EmpresaRepository empresaRepository,
            VentaReporteService ventaReporte, ReporteService reporteService) {
        this.sedesService = sedesService;
        this.empresaRepository = empresaRepository;
        this.ventaReporte = ventaReporte;
        this.reporteService = reporteService;
    }

    /**
     * Tablero del dueño de la sesión para un periodo, solo con las sedes a las que puede entrar.
     *
     * @param desde primer día (vacío = primer día del mes en curso)
     * @param hasta último día (vacío = hoy)
     * @return cifras por sede y total
     * @throws ParametroInvalidoException si el periodo está al revés o es demasiado largo
     * @throws com.proyecto.supply_core.common.exception.NoEncontradoException si la sesión no es la de un dueño vigente
     */
    public TableroGrupoResponse tablero(LocalDate desde, LocalDate hasta) {
        LocalDate[] periodo = VentaReporteService.periodo(desde, hasta);
        List<TableroEmpresaResponse> filas = new ArrayList<>();
        for (SedeDuenoResponse e : sedesService.misSedes()) {
            filas.add(EmpresaContexto.como(e.id(), () -> fila(e, periodo[0], periodo[1])));
        }
        BigDecimal ventas = BigDecimal.ZERO;
        BigDecimal compras = BigDecimal.ZERO;
        BigDecimal inventario = BigDecimal.ZERO;
        for (TableroEmpresaResponse f : filas) {
            ventas = ventas.add(f.ventasNetas());
            compras = compras.add(f.compras());
            inventario = inventario.add(f.inventarioValorizado());
        }
        return new TableroGrupoResponse(periodo[0], periodo[1], filas,
                new TableroEmpresaResponse(null, null, dos(ventas), dos(compras), dos(inventario)));
    }

    /**
     * Cifras de una sede; debe correr dentro de su contexto.
     *
     * @param e     sede
     * @param desde primer día
     * @param hasta último día
     * @return fila de la sede
     */
    private TableroEmpresaResponse fila(SedeDuenoResponse e, LocalDate desde, LocalDate hasta) {
        BigDecimal ventas = ventaReporte.deEmpresa(desde, hasta, AgrupacionVenta.DIA).totales().neto();
        BigDecimal compras = reporteService.gasto(desde, hasta, null, null).total();
        BigDecimal inventario = reporteService.inventario(null, false).valorTotal();
        String razonSocial = empresaRepository.findById(e.id()).map(x -> x.getRazonSocial()).orElse(e.nombreComercial());
        return new TableroEmpresaResponse(e.id(), razonSocial, dos(ventas), dos(compras), dos(inventario));
    }

    /**
     * @param valor monto o {@code null}
     * @return el monto con dos decimales (cero si no hay)
     */
    private static BigDecimal dos(BigDecimal valor) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(ESCALA, RoundingMode.HALF_UP);
    }
}
