package com.proyecto.supply_core.compra.clasificacion.dto;

import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;

/**
 * Etiqueta de cuadrante de un producto, para las pantallas de solicitud, aprobación y adjudicación (spec 058).
 *
 * @param productoId  producto
 * @param cuadrante   cuadrante efectivo (el de su producto general si es una variante)
 * @param nombre      nombre del cuadrante
 * @param manual      el cuadrante lo corrigió una persona
 * @param provisional con menos de 3 compras en 12 meses
 * @param fuenteUnica producto crítico con un solo proveedor activo
 * @param claseAbc    clase ABC del producto (sin dato en un producto general)
 * @param claseXyz    clase XYZ del producto
 */
public record EtiquetaResponse(Long productoId, Cuadrante cuadrante, String nombre, boolean manual,
        boolean provisional, boolean fuenteUnica, String claseAbc, String claseXyz) {
}
