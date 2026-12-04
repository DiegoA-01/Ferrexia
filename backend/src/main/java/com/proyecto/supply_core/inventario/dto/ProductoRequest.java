package com.proyecto.supply_core.inventario.dto;

import java.math.BigDecimal;

import com.proyecto.supply_core.catalogo.validation.CategoriaActiva;
import com.proyecto.supply_core.catalogo.validation.UnidadMedidaActiva;
import com.proyecto.supply_core.inventario.validation.CodigoProductoUnico;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Alta de producto (UC-02).
 *
 * @param codigo          código único (letras, números, '.', '-', '_'; se guarda en mayúsculas); opcional: vacío = lo
 *                        arma el sistema con el prefijo de la categoría y un consecutivo por empresa (spec 043, D26)
 * @param nombre          nombre visible
 * @param descripcion     descripción opcional
 * @param categoriaId     categoría activa
 * @param unidadMedidaId  unidad activa en la que se lleva el stock
 * @param stockMinimo     total mínimo entre bodegas (≥ 0)
 * @param stockMaximo     total máximo opcional (≥ mínimo)
 * @param costoReferencia precio de referencia opcional (≥ 0)
 * @param tarifaImpuestoId impuesto de venta de la empresa (spec 026); vacío = IVA 19 % como antes
 * @param proveedorReferenciaId proveedor del costo de referencia (spec 026), opcional
 * @param costoReferenciaFecha  fecha del costo de referencia (spec 026); vacío con costo = hoy
 * @param sinSustituto    el producto no tiene sustituto o es importado (spec 058); vacío = no
 */
public record ProductoRequest(
        @Pattern(regexp = "^([A-Za-z0-9._-]{1,50})?$", message = "de 1 a 50 caracteres: letras, números, '.', '-' o '_'")
        @CodigoProductoUnico
        String codigo,

        @NotBlank(message = "es obligatorio")
        @Size(max = 200, message = "máximo 200 caracteres")
        String nombre,

        @Size(max = 500, message = "máximo 500 caracteres")
        String descripcion,

        @NotNull(message = "es obligatoria")
        @Positive(message = "debe ser un id válido")
        @CategoriaActiva
        Long categoriaId,

        @NotNull(message = "es obligatoria")
        @Positive(message = "debe ser un id válido")
        @UnidadMedidaActiva
        Long unidadMedidaId,

        @NotNull(message = "es obligatorio")
        @PositiveOrZero(message = "no puede ser negativo")
        @Digits(integer = 14, fraction = 4, message = "máximo 14 enteros y 4 decimales")
        BigDecimal stockMinimo,

        @Positive(message = "debe ser mayor que cero")
        @Digits(integer = 14, fraction = 4, message = "máximo 14 enteros y 4 decimales")
        BigDecimal stockMaximo,

        @PositiveOrZero(message = "no puede ser negativo")
        @Digits(integer = 14, fraction = 4, message = "máximo 14 enteros y 4 decimales")
        BigDecimal costoReferencia,
        @Positive(message = "debe ser un id válido") Long tarifaImpuestoId,
        @Positive(message = "debe ser un id válido") Long proveedorReferenciaId,
        @jakarta.validation.constraints.PastOrPresent(message = "no puede ser una fecha futura")
        java.time.LocalDate costoReferenciaFecha,
        Boolean sinSustituto) {

    /**
     * Alta sin la marca de sin sustituto (spec 058): queda en falso.
     *
     * @param codigo                código
     * @param nombre                nombre
     * @param descripcion           descripción
     * @param categoriaId           categoría
     * @param unidadMedidaId        unidad
     * @param stockMinimo           mínimo
     * @param stockMaximo           máximo
     * @param costoReferencia       costo de referencia
     * @param tarifaImpuestoId      impuesto de venta
     * @param proveedorReferenciaId proveedor del costo de referencia
     * @param costoReferenciaFecha  fecha del costo de referencia
     */
    public ProductoRequest(String codigo, String nombre, String descripcion, Long categoriaId, Long unidadMedidaId,
            BigDecimal stockMinimo, BigDecimal stockMaximo, BigDecimal costoReferencia, Long tarifaImpuestoId,
            Long proveedorReferenciaId, java.time.LocalDate costoReferenciaFecha) {
        this(codigo, nombre, descripcion, categoriaId, unidadMedidaId, stockMinimo, stockMaximo, costoReferencia,
                tarifaImpuestoId, proveedorReferenciaId, costoReferenciaFecha, null);
    }

    /**
     * Alta sin los datos de la spec 026 (como antes).
     *
     * @param codigo          código
     * @param nombre          nombre
     * @param descripcion     descripción
     * @param categoriaId     categoría
     * @param unidadMedidaId  unidad
     * @param stockMinimo     mínimo
     * @param stockMaximo     máximo
     * @param costoReferencia costo de referencia
     */
    public ProductoRequest(String codigo, String nombre, String descripcion, Long categoriaId, Long unidadMedidaId,
            BigDecimal stockMinimo, BigDecimal stockMaximo, BigDecimal costoReferencia) {
        this(codigo, nombre, descripcion, categoriaId, unidadMedidaId, stockMinimo, stockMaximo, costoReferencia, null,
                null, null);
    }

    /**
     * Regla entre campos: el máximo no puede ser menor que el mínimo.
     *
     * @return {@code true} si no hay máximo o {@code stockMaximo >= stockMinimo}
     */
    @AssertTrue(message = "stockMaximo no puede ser menor que stockMinimo")
    public boolean isRangoStockValido() {
        return stockMaximo == null || stockMinimo == null || stockMaximo.compareTo(stockMinimo) >= 0;
    }
}
