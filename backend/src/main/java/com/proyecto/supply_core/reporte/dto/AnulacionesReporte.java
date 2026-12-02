package com.proyecto.supply_core.reporte.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.proyecto.supply_core.common.dto.PageResponse;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Reporte de ventas anuladas (spec 049). El periodo va por la fecha de la anulación, no por la de la venta. Lo calcula
 * Java; la pantalla solo lo muestra.
 *
 * @param desde       primer día (incluido)
 * @param hasta       último día (incluido)
 * @param pagina      página de anulaciones, de la más reciente a la más antigua
 * @param totales     sumas de todo el filtro (no solo de la página)
 * @param porPersona  anulaciones del filtro agrupadas por quien las hizo, de más a menos
 * @param cajas       cajas con anulaciones en el periodo (para el selector; no depende de los filtros de persona)
 * @param cajeros     cajeros con anulaciones en el periodo
 * @param anuladores  personas que anularon en el periodo
 */
public record AnulacionesReporte(LocalDate desde, LocalDate hasta, PageResponse<Fila> pagina, Totales totales,
        List<PorPersona> porPersona, List<Opcion> cajas, List<Opcion> cajeros, List<Opcion> anuladores) {

    /**
     * @param ventaId        venta anulada
     * @param consecutivo    consecutivo de la venta
     * @param ventaEn        fecha de la venta
     * @param anuladaEn      fecha de la anulación
     * @param cajaId         caja
     * @param caja           nombre de la caja
     * @param cajeroId       cajero de la venta
     * @param cajero         nombre del cajero
     * @param anuladaPorId   quien anuló
     * @param anuladaPor     nombre de quien anuló
     * @param autorizadaPor  quien autorizó con su PIN ({@code null} si no hubo: turno cerrado o domicilio)
     * @param motivo         motivo de la anulación
     * @param total          total cobrado de la venta (con redondeo)
     * @param origen         {@code MISMO_TURNO} o {@code TURNO_CERRADO} (el turno de la venta ya estaba cerrado)
     */
    @Schema(name = "AnulacionFila")
    public record Fila(Long ventaId, String consecutivo, LocalDateTime ventaEn, LocalDateTime anuladaEn, Long cajaId,
            String caja, Long cajeroId, String cajero, Long anuladaPorId, String anuladaPor, String autorizadaPor,
            String motivo, BigDecimal total, String origen) {
    }

    /**
     * @param anulaciones    número de ventas anuladas del filtro
     * @param total          valor de esas ventas
     * @param deTurnoCerrado cuántas eran de un turno ya cerrado
     */
    @Schema(name = "AnulacionTotales")
    public record Totales(long anulaciones, BigDecimal total, long deTurnoCerrado) {
    }

    /**
     * @param usuarioId   persona
     * @param nombre      nombre
     * @param anulaciones cuántas anuló
     * @param total       valor de lo que anuló
     */
    @Schema(name = "AnulacionPorPersona")
    public record PorPersona(Long usuarioId, String nombre, long anulaciones, BigDecimal total) {
    }

    /**
     * @param id     id
     * @param nombre nombre para mostrar
     */
    @Schema(name = "AnulacionOpcion")
    public record Opcion(Long id, String nombre) {
    }
}
