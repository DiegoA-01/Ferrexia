package com.proyecto.supply_core.pedido.dto;

import java.util.List;
import java.time.LocalDateTime;

import com.proyecto.supply_core.pedido.enums.EstadoPedidoInterno;

/**
 * Pedido interno tal como lo ve la API.
 *
 * @param id             id
 * @param consecutivo    consecutivo (PED-000001)
 * @param usuarioId      quien lo pidió
 * @param solicitante    nombre de quien lo pidió
 * @param lineas         qué hace falta (spec 039): productos o descripciones con su cantidad
 * @param sedeId         sede o {@code null}
 * @param sede           nombre de la sede o {@code null}
 * @param nota           nota de quien pidió
 * @param estado         estado
 * @param respuesta      respuesta de compras
 * @param atendidoPor    nombre de quien respondió o {@code null}
 * @param atendidoEn     cuándo respondió compras o {@code null}
 * @param creadoEn       cuándo se pidió
 * @param solicitudId    solicitud de compra creada desde el pedido o {@code null}
 * @param solicitudConsecutivo consecutivo de esa solicitud (SOL-000001) o {@code null}
 */
public record PedidoInternoResponse(Long id, String consecutivo, Long usuarioId, String solicitante,
        List<LineaPedidoInternoResponse> lineas, Long sedeId, String sede, String nota,
        EstadoPedidoInterno estado, String respuesta, String atendidoPor, LocalDateTime atendidoEn,
        LocalDateTime creadoEn, Long solicitudId, String solicitudConsecutivo) {
}
