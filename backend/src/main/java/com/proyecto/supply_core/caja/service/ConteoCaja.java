package com.proyecto.supply_core.caja.service;

import java.math.BigDecimal;
import java.util.List;

import com.proyecto.supply_core.caja.dto.CerrarTurnoRequest;
import com.proyecto.supply_core.caja.dto.ConteoDenominacion;
import com.proyecto.supply_core.common.exception.NegocioException;

/**
 * Lectura del conteo de efectivo que comparten el cierre directo y el arqueo (spec 023 y 066). Mudado de
 * {@code TurnoService} sin cambiar su lógica ni sus mensajes.
 */
public final class ConteoCaja {

    /** No se instancia: solo métodos estáticos. */
    private ConteoCaja() {
    }

    /**
     * @param req conteo pedido
     * @return efectivo contado: la suma del conteo si viene, o el total escrito
     * @throws NegocioException {@code CONTADO_OBLIGATORIO} si no viene ni el total ni el conteo, o
     *                          {@code CONTEO_NO_CUADRA} si vienen los dos y no coinciden
     */
    public static BigDecimal efectivoContado(CerrarTurnoRequest req) {
        if (req.conteo() == null || req.conteo().isEmpty()) {
            if (req.contadoEfectivo() == null) {
                throw new NegocioException("CONTADO_OBLIGATORIO", "Escriba el efectivo contado o cuente los billetes y monedas");
            }
            return req.contadoEfectivo();
        }
        BigDecimal suma = Denominaciones.total(req.conteo());
        if (req.contadoEfectivo() != null && req.contadoEfectivo().compareTo(suma) != 0) {
            throw new NegocioException("CONTEO_NO_CUADRA", "El conteo de billetes y monedas suma $ " + suma.toPlainString()
                    + " y el efectivo escrito es $ " + req.contadoEfectivo().toPlainString());
        }
        return suma;
    }

    /**
     * @param conteo filas del conteo
     * @return conteo limpio (sin filas en cero, referencia recortada) para guardar
     */
    public static List<ConteoDenominacion> conteoLimpio(List<ConteoDenominacion> conteo) {
        return conteo.stream().filter(f -> f.cantidad() != null && f.cantidad() > 0
                || f.referencia() != null && !f.referencia().isBlank())
                .map(f -> new ConteoDenominacion(f.tipo(), f.valor(), f.cantidad() == null ? 0 : f.cantidad(),
                        f.referencia() == null || f.referencia().isBlank() ? null : f.referencia().trim()))
                .toList();
    }
}
