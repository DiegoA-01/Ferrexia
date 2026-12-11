package com.proyecto.supply_core.proveedor.calificacion.dto;

import java.time.LocalDate;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.enums.PercepcionProveedor;

/**
 * Una fila del calendario de evaluaciones: cuándo toca revisar a un proveedor (interno).
 *
 * @param proveedorId    proveedor
 * @param razonSocial    nombre
 * @param cuadrante      cuadrante más crítico de sus evaluaciones del último año
 * @param frecuenciaMeses cada cuántos meses se revisa (1, 3 o 6)
 * @param ultimaRevision fecha de la última revisión o {@code null} si nunca se revisó
 * @param proxima        fecha de la próxima revisión (hoy si nunca se revisó)
 * @param pendiente      {@code true} si la próxima revisión ya llegó
 * @param percepcion     percepción registrada del proveedor o {@code null}
 */
public record CalendarioEvaluacionResponse(Long proveedorId, String razonSocial, Cuadrante cuadrante,
        int frecuenciaMeses, LocalDate ultimaRevision, LocalDate proxima, boolean pendiente,
        PercepcionProveedor percepcion) {
}
