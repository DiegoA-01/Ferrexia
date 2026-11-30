package com.proyecto.supply_core.pedido.dto;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * "Necesito estos productos" (spec 039): de una a veinte líneas, cada una un producto del catálogo o una descripción
 * libre de algo que aún no se maneja.
 *
 * @param lineas qué hace falta (1 a 20 líneas, sin repetir producto)
 * @param sedeId sede donde hace falta, opcional
 * @param nota   para qué o para cuándo, opcional
 */
public record PedidoInternoRequest(
        @NotNull(message = "es obligatorio")
        @NotEmpty(message = "debe tener al menos una línea")
        @Size(max = 20, message = "máximo 20 líneas")
        List<@NotNull(message = "no puede estar vacía") @Valid LineaPedidoInternoRequest> lineas,
        @Positive(message = "debe ser un id válido")
        Long sedeId,
        @Size(max = 500, message = "máximo 500 caracteres")
        String nota) {

    /**
     * @return {@code true} si ningún producto del catálogo se repite entre las líneas
     */
    @AssertTrue(message = "un producto no puede repetirse en el pedido")
    public boolean isSinProductosRepetidos() {
        if (lineas == null) {
            return true;
        }
        Set<Long> vistos = new HashSet<>();
        return lineas.stream().filter(Objects::nonNull).map(LineaPedidoInternoRequest::productoId)
                .filter(Objects::nonNull).allMatch(vistos::add);
    }
}
