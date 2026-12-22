package com.proyecto.supply_core.caja.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.proyecto.supply_core.caja.enums.EstadoTurno;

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
 * @param esperadoEfectivo efectivo que debería haber en la caja ahora mismo; nulo en el turno propio de quien pide la
 *                         lista (spec 066, P3), salvo el dueño
 * @param estado           ABIERTO o EN_ARQUEO (spec 066)
 */
public record TurnoAbiertoResponse(Long turnoId, Long cajaId, String caja, Long cajeroId, String cajero,
        LocalDateTime abiertoEn, BigDecimal baseApertura, BigDecimal esperadoEfectivo,
        EstadoTurno estado) {
}
