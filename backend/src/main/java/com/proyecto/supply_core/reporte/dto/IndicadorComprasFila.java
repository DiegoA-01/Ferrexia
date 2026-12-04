package com.proyecto.supply_core.reporte.dto;

import java.math.BigDecimal;

/**
 * Un indicador de compras en un mes (spec 057).
 *
 * @param indicador     código del indicador
 * @param nombre        nombre para mostrar
 * @param unidad        "%" o "días"
 * @param mayorEsMejor  si conviene que el valor sea alto
 * @param valor         valor del mes ({@code null} si no hubo casos)
 * @param secundario    cifra de apoyo (ahorro contra el último precio pagado); {@code null} en los demás
 * @param casos         cuántas órdenes, líneas o facturas lo explican
 * @param valorAnterior valor del mes anterior ({@code null} si no hubo casos)
 * @param meta          meta vigente
 * @param semaforo      VERDE, AMARILLO o ROJO; {@code null} sin valor
 */
public record IndicadorComprasFila(String indicador, String nombre, String unidad, boolean mayorEsMejor,
        BigDecimal valor, BigDecimal secundario, int casos, BigDecimal valorAnterior, BigDecimal meta,
        String semaforo) {
}
