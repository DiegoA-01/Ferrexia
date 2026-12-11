package com.proyecto.supply_core.proveedor.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.stream.Stream;

import com.proyecto.supply_core.proveedor.calificacion.dto.PesosIndicadores;

/**
 * Indicadores de una evaluación (UC-14), cada uno de 0 a 100 (más alto = mejor) o {@code null}
 * si no hay datos. Los calcula la recepción (paso 17); no llegan por la API.
 *
 * @param puntualidad          entrega frente a la fecha esperada
 * @param cumplimientoCantidad cantidad recibida frente a la pedida
 * @param incidencias          ausencia de incidencias (100 = ninguna)
 * @param calidad              mercancía aceptada frente a la recibida
 * @param precio               precio frente al de referencia
 * @param respuesta            rapidez de respuesta a RFQ y orden
 */
public record IndicadoresEvaluacion(
        BigDecimal puntualidad,
        BigDecimal cumplimientoCantidad,
        BigDecimal incidencias,
        BigDecimal calidad,
        BigDecimal precio,
        BigDecimal respuesta) {

    /** Valor máximo de un indicador. */
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /**
     * Valida el rango y normaliza la escala a 2 decimales.
     *
     * @throws IllegalArgumentException si algún indicador está fuera de 0–100
     */
    public IndicadoresEvaluacion {
        puntualidad = normalizar("puntualidad", puntualidad);
        cumplimientoCantidad = normalizar("cumplimientoCantidad", cumplimientoCantidad);
        incidencias = normalizar("incidencias", incidencias);
        calidad = normalizar("calidad", calidad);
        precio = normalizar("precio", precio);
        respuesta = normalizar("respuesta", respuesta);
    }

    /**
     * Score = promedio simple de los indicadores con datos (2 decimales, HALF_UP).
     * Los que no tienen datos no cuentan; si ninguno tiene datos el score es {@code null}.
     *
     * @return score de 0 a 100 o {@code null}
     */
    public BigDecimal score() {
        var conDatos = Stream.of(puntualidad, cumplimientoCantidad, incidencias, calidad, precio, respuesta)
                .filter(Objects::nonNull).toList();
        if (conDatos.isEmpty()) {
            return null;
        }
        return conDatos.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(conDatos.size()), 2, RoundingMode.HALF_UP);
    }

    /**
     * Score ponderado por los pesos de un cuadrante (spec 059): suma {@code peso × valor} solo de los indicadores con
     * datos y divide por la suma de <b>esos</b> pesos, así el peso de un indicador sin datos se reparte en proporción
     * entre los demás (2 decimales, HALF_UP).
     *
     * @param pesos pesos del cuadrante
     * @return score de 0 a 100, o {@code null} si ningún indicador tiene datos o los pesos de los que tienen datos
     *         suman 0 (quien llama usa entonces {@link #score()})
     */
    public BigDecimal scorePonderado(PesosIndicadores pesos) {
        BigDecimal suma = BigDecimal.ZERO;
        BigDecimal pesoTotal = BigDecimal.ZERO;
        BigDecimal[][] pares = {
            { puntualidad, pesos.puntualidad() }, { cumplimientoCantidad, pesos.cantidad() },
            { calidad, pesos.calidad() }, { precio, pesos.precio() }, { respuesta, pesos.respuesta() },
            { incidencias, pesos.incidencias() } };
        for (BigDecimal[] par : pares) {
            if (par[0] != null) {
                suma = suma.add(par[0].multiply(par[1]));
                pesoTotal = pesoTotal.add(par[1]);
            }
        }
        if (pesoTotal.signum() == 0) {
            return null;
        }
        return suma.divide(pesoTotal, 2, RoundingMode.HALF_UP);
    }

    /**
     * Verifica que el valor esté entre 0 y 100.
     *
     * @param nombre nombre del indicador (para el mensaje)
     * @param valor  valor o {@code null}
     * @return valor con 2 decimales o {@code null}
     * @throws IllegalArgumentException si está fuera de rango
     */
    private static BigDecimal normalizar(String nombre, BigDecimal valor) {
        if (valor == null) {
            return null;
        }
        if (valor.signum() < 0 || valor.compareTo(CIEN) > 0) {
            throw new IllegalArgumentException(nombre + " debe estar entre 0 y 100: " + valor.toPlainString());
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
