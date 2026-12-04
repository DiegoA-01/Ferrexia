package com.proyecto.supply_core.compra.clasificacion.enums;

/** Qué tipo de unidad se clasifica (ENUM de {@code clasificacion_producto.tipo_unidad}, spec 058). */
public enum TipoUnidad {
    /** Producto sin variantes: tiene Kraljic y ABC-XYZ. */
    SIMPLE,
    /** Producto general con variantes: solo Kraljic (su gasto, compras y plazo salen de sus variantes). */
    AGRUPADOR,
    /** Variante de un producto general: solo ABC-XYZ; su cuadrante es el de su agrupador. */
    VARIANTE
}
