package com.proyecto.supply_core.reporte.enums;

import java.math.BigDecimal;

/**
 * Indicadores de compras de la spec 057, con su meta inicial (la que vale mientras la empresa no ponga una propia)
 * y si conviene que el valor sea alto o bajo. Los textos son los del glosario (spec 052).
 */
public enum IndicadorCompras {
    /** Órdenes que llegaron a tiempo y completas sobre las que terminaron de recibirse (OTIF), en porcentaje. */
    OTIF("Entregas a tiempo y completas", "%", new BigDecimal("90"), true),
    /** Promedio de días hábiles entre la solicitud y la emisión de su orden (lead time de compra). */
    DIAS_SOLICITUD_ORDEN("Días de la solicitud a la orden", "días", new BigDecimal("5"), false),
    /** Ahorro frente a la mediana de las ofertas de cada línea (D37), en porcentaje. */
    AHORRO("Ahorro en compras", "%", new BigDecimal("3"), true),
    /** Gasto de órdenes por contrato sobre el gasto total, en porcentaje. */
    COMPRAS_CONTRATO("Compras con contrato", "%", new BigDecimal("60"), true),
    /** Promedio de días calendario entre la fecha de la factura y su pago final. */
    DIAS_PAGO("Días para pagar", "días", new BigDecimal("30"), false);

    /** Margen del semáforo amarillo: a 10 % o menos de la meta. */
    private static final BigDecimal MARGEN_AMARILLO = new BigDecimal("0.10");

    private final String nombre;
    private final String unidad;
    private final BigDecimal metaInicial;
    private final boolean mayorEsMejor;

    IndicadorCompras(String nombre, String unidad, BigDecimal metaInicial, boolean mayorEsMejor) {
        this.nombre = nombre;
        this.unidad = unidad;
        this.metaInicial = metaInicial;
        this.mayorEsMejor = mayorEsMejor;
    }

    /** @return nombre para mostrar */
    public String nombre() {
        return nombre;
    }

    /** @return unidad del valor ("%" o "días") */
    public String unidad() {
        return unidad;
    }

    /** @return meta mientras la empresa no ponga una propia */
    public BigDecimal metaInicial() {
        return metaInicial;
    }

    /** @return {@code true} si un valor más alto es mejor */
    public boolean mayorEsMejor() {
        return mayorEsMejor;
    }

    /**
     * Semáforo del valor frente a la meta: verde si la cumple, amarillo si está a 10 % o menos de ella, rojo si no.
     * Sin valor (no hubo datos en el período) no hay semáforo.
     *
     * @param valor valor del período ({@code null} si no hubo datos)
     * @param meta  meta vigente
     * @return semáforo o {@code null} sin datos
     */
    public Semaforo semaforo(BigDecimal valor, BigDecimal meta) {
        if (valor == null || meta == null) {
            return null;
        }
        BigDecimal tolerancia = meta.abs().multiply(MARGEN_AMARILLO);
        if (mayorEsMejor) {
            if (valor.compareTo(meta) >= 0) {
                return Semaforo.VERDE;
            }
            return valor.compareTo(meta.subtract(tolerancia)) >= 0 ? Semaforo.AMARILLO : Semaforo.ROJO;
        }
        if (valor.compareTo(meta) <= 0) {
            return Semaforo.VERDE;
        }
        return valor.compareTo(meta.add(tolerancia)) <= 0 ? Semaforo.AMARILLO : Semaforo.ROJO;
    }

    /** Color del indicador frente a su meta. */
    public enum Semaforo {
        /** Cumple la meta. */
        VERDE,
        /** Está cerca (a 10 % o menos). */
        AMARILLO,
        /** No la cumple. */
        ROJO
    }
}
