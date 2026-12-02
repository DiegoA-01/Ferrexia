package com.proyecto.supply_core.caja.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Una caja con turno abierto, para quien puede operar turnos de otros (spec 048). El efectivo esperado lo calcula Java
 * con el libro de caja del turno.
 *
 * @param turnoId          turno abierto
 * @param cajaId           caja
 * @param caja             nombre de la caja
 * @param cajeroId         cajero del turno
 * @param cajero           nombre del cajero
 * @param abiertoEn        apertura
 * @param baseApertura     base con la que abrió
 * @param esperadoEfectivo efectivo que debería haber en la caja ahora mismo
 */
public record TurnoAbiertoResponse(Long turnoId, Long cajaId, String caja, Long cajeroId, String cajero,
        LocalDateTime abiertoEn, BigDecimal baseApertura, BigDecimal esperadoEfectivo) {
}
