package com.proyecto.supply_core.inventario.dto;

import java.math.BigDecimal;
import java.util.List;

import com.proyecto.supply_core.inventario.enums.TipoMovimiento;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Anexa varios productos a una bodega en una sola operación (spec 062): traslado desde otra bodega o existencia
 * inicial (ajuste positivo). Es todo o nada.
 *
 * @param tipo            TRASLADO o AJUSTE_POSITIVO
 * @param bodegaOrigenId  bodega de la que salen los productos (solo en el traslado)
 * @param bodegaDestinoId bodega a la que se anexan
 * @param motivo          obligatorio en el ajuste positivo
 * @param lineas          productos y cantidades (de 1 a 200)
 */
public record MovimientoLoteRequest(
        @NotNull(message = "es obligatorio")
        TipoMovimiento tipo,

        @Positive(message = "debe ser un id válido")
        Long bodegaOrigenId,

        @NotNull(message = "es obligatoria")
        @Positive(message = "debe ser un id válido")
        Long bodegaDestinoId,

        @Size(max = 250, message = "máximo 250 caracteres")
        String motivo,

        @NotEmpty(message = "debe traer al menos un producto")
        @Size(max = 200, message = "máximo 200 productos por lote")
        List<@Valid Linea> lineas) {

    /**
     * Una línea del lote.
     *
     * @param productoId producto
     * @param cantidad   cantidad en la unidad del producto (> 0, hasta 4 decimales)
     */
    public record Linea(
            @NotNull(message = "es obligatorio")
            @Positive(message = "debe ser un id válido")
            Long productoId,

            @NotNull(message = "es obligatoria")
            @Positive(message = "debe ser mayor que cero")
            @Digits(integer = 14, fraction = 4, message = "máximo 14 enteros y 4 decimales")
            BigDecimal cantidad) {
    }
}
