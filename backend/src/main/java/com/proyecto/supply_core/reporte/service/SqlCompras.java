package com.proyecto.supply_core.reporte.service;

/**
 * Fragmentos de SQL de compras que comparten los indicadores (spec 057) y la clasificación de productos (spec 058).
 * Quien los use debe tener la orden con el alias {@code o} y filtrar por {@code empresa_id} a mano.
 */
public final class SqlCompras {

    /** Órdenes que no cuentan como compra hecha. */
    public static final String ORDEN_NO_VALIDA = "('CANCELADA','REEMPLAZADA','RECHAZADA_PROVEEDOR')";
    /** Fecha de emisión de la orden: la de su primera versión. */
    public static final String EMITIDA = "(SELECT MIN(x.creado_en) FROM orden_compra x "
            + "WHERE x.empresa_id = o.empresa_id AND x.consecutivo = o.consecutivo)";

    /** Clase de constantes: no se instancia. */
    private SqlCompras() {
    }
}
