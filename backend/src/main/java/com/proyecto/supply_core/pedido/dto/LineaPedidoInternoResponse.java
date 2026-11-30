package com.proyecto.supply_core.pedido.dto;

import java.math.BigDecimal;

/**
 * Línea de un pedido interno tal como la ve la API.
 *
 * @param productoId  producto del catálogo o {@code null}
 * @param producto    código y nombre del producto o {@code null}
 * @param descripcion descripción libre o {@code null}
 * @param cantidad    cantidad o {@code null}
 * @param unidad      unidad del producto o {@code null}
 */
public record LineaPedidoInternoResponse(Long productoId, String producto, String descripcion, BigDecimal cantidad,
        String unidad) {
}
