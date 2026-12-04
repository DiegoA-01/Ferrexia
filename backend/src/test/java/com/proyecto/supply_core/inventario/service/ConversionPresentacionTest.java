package com.proyecto.supply_core.inventario.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.common.exception.NegocioException;

/** Conversión de presentaciones en las compras (spec 045, segunda parte), sin base de datos. */
class ConversionPresentacionTest {

    /**
     * @param v texto
     * @return número
     */
    private static BigDecimal n(String v) {
        return new BigDecimal(v);
    }

    /** Presentaciones a unidades. */
    @Test
    void conviertePresentacionesAUnidades() {
        assertEquals(n("200.0000"), ConversionPresentacion.aUnidades(n("2"), n("100")));
    }

    /** Unidades a presentaciones, con decimales y redondeo a 4. */
    @Test
    void conviertePresentacionesParaMostrar() {
        assertEquals(n("2.5000"), ConversionPresentacion.enPresentaciones(n("250"), n("100")));
        assertEquals(n("0.3333"), ConversionPresentacion.enPresentaciones(n("1"), n("3")));
        assertNull(ConversionPresentacion.enPresentaciones(n("250"), null));
    }

    /** Precio de la presentación a escala 2. */
    @Test
    void calculaElPrecioDeLaPresentacion() {
        assertEquals(n("10000.00"), ConversionPresentacion.precioPresentacion(n("100.0000"), n("100")));
        assertEquals(n("10000.00"), ConversionPresentacion.precioPresentacion(n("3333.3333"), n("3")));
        assertNull(ConversionPresentacion.precioPresentacion(n("100"), null));
    }

    /** Solo enteros en la solicitud. */
    @Test
    void exigeCantidadEntera() {
        assertDoesNotThrow(() -> ConversionPresentacion.exigirEntera(n("2")));
        assertDoesNotThrow(() -> ConversionPresentacion.exigirEntera(n("2.0000")));
        NegocioException e = assertThrows(NegocioException.class,
                () -> ConversionPresentacion.exigirEntera(n("1.5")));
        assertEquals("CANTIDAD_PRESENTACION_ENTERA", e.getCodigo());
    }
}
