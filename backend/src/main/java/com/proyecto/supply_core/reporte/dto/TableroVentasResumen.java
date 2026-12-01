package com.proyecto.supply_core.reporte.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.proyecto.supply_core.reporte.enums.PeriodoTablero;
import com.proyecto.supply_core.reporte.enums.ReferenciaMeta;

/**
 * Resumen de ventas del tablero por periodo (spec 040). Todo lo calcula Java; la pantalla solo dibuja.
 *
 * @param periodo        periodo pedido
 * @param desde          primer día
 * @param hasta          último día (hoy)
 * @param dias           días que cuenta el periodo (para multiplicar la meta o el promedio)
 * @param neto           ventas netas del periodo (cobrado menos devuelto), de toda la empresa o de la sede pedida
 * @param ventas         ventas confirmadas
 * @param ticketPromedio neto / ventas ({@code null} sin ventas)
 * @param anuladas       ventas anuladas en el periodo
 * @param meta           meta diaria configurada ({@code null} = sin meta)
 * @param promedio30     promedio diario de los 30 días anteriores a hoy
 * @param referencia     con qué se compara ({@code null} si no hay meta ni historial)
 * @param objetivo       referencia diaria x días del periodo ({@code null} sin referencia)
 * @param avancePct      neto / objetivo en % ({@code null} sin referencia; puede pasar de 100)
 * @param medio          código del medio por el que se filtró la serie ({@code null} = todos)
 * @param serie          ventas por hora (HOY) o por día (SEMANA y MES), ya filtradas por medio
 * @param totalSerie     suma de la serie
 * @param porMedio       ventas netas por medio de pago (sin filtrar)
 * @param pico           la hora o el día con más ventas de la serie ({@code null} si la serie está en cero)
 */
public record TableroVentasResumen(PeriodoTablero periodo, LocalDate desde, LocalDate hasta, int dias, BigDecimal neto,
        long ventas, BigDecimal ticketPromedio, long anuladas, BigDecimal meta, BigDecimal promedio30,
        ReferenciaMeta referencia, BigDecimal objetivo, BigDecimal avancePct, String medio, List<Punto> serie,
        BigDecimal totalSerie, List<Medio> porMedio, Punto pico) {

    /**
     * Un punto de la gráfica.
     *
     * @param clave    hora ("07") o fecha ISO
     * @param etiqueta texto corto para el eje ("7 a. m." o "lun 1")
     * @param neto     ventas del punto
     */
    public record Punto(String clave, String etiqueta, BigDecimal neto) {
    }

    /**
     * Ventas netas de un medio de pago.
     *
     * @param medio  código del medio
     * @param nombre texto del medio
     * @param neto   cobrado menos reembolsado por ese medio
     */
    public record Medio(String medio, String nombre, BigDecimal neto) {
    }
}
