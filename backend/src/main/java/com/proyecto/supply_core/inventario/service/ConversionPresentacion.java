package com.proyecto.supply_core.inventario.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.proyecto.supply_core.common.exception.NegocioException;

/**
 * Conversión entre presentaciones (caja, bolsa, rollo) y unidades del producto en las compras (spec 045, D45).
 * Es el único lugar donde se multiplica o se divide por lo que trae una presentación; el navegador nunca lo hace.
 */
public final class ConversionPresentacion {

    private ConversionPresentacion() {
    }

    /**
     * Pasa un número de presentaciones a unidades del producto.
     *
     * @param presentaciones cantidad de presentaciones
     * @param unidades       unidades del producto que trae cada una
     * @return {@code presentaciones × unidades}, escala 4
     */
    public static BigDecimal aUnidades(BigDecimal presentaciones, BigDecimal unidades) {
        return presentaciones.multiply(unidades).setScale(4, RoundingMode.HALF_UP);
    }

    /**
     * Pasa unidades del producto a presentaciones (solo para mostrar).
     *
     * @param cantidadUnidades cantidad en unidades del producto
     * @param unidades         unidades que trae la presentación; {@code null} si la línea no tiene presentación
     * @return número de presentaciones (escala 4) o {@code null} sin presentación
     */
    public static BigDecimal enPresentaciones(BigDecimal cantidadUnidades, BigDecimal unidades) {
        if (unidades == null || cantidadUnidades == null) {
            return null;
        }
        return cantidadUnidades.divide(unidades, 4, RoundingMode.HALF_UP);
    }

    /**
     * Precio de una presentación a partir del precio por unidad (solo para mostrar; nunca recalcula un subtotal).
     *
     * @param precioUnitario precio por unidad del producto
     * @param unidades       unidades que trae la presentación; {@code null} si la línea no tiene presentación
     * @return precio de la presentación (escala 2) o {@code null} sin presentación
     */
    public static BigDecimal precioPresentacion(BigDecimal precioUnitario, BigDecimal unidades) {
        if (unidades == null || precioUnitario == null) {
            return null;
        }
        return precioUnitario.multiply(unidades).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Exige que el número de presentaciones sea entero (no se piden 1,5 cajas).
     *
     * @param presentaciones cantidad de presentaciones
     * @throws NegocioException {@code CANTIDAD_PRESENTACION_ENTERA} (409) si tiene decimales
     */
    public static void exigirEntera(BigDecimal presentaciones) {
        if (presentaciones.stripTrailingZeros().scale() > 0) {
            throw new NegocioException("CANTIDAD_PRESENTACION_ENTERA",
                    "La cantidad de presentaciones debe ser un número entero");
        }
    }
}
