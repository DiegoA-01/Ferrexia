package com.proyecto.supply_core.caja.dto;

import java.util.List;

import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.enums.ResultadoMedio;

/**
 * Lo que el cajero ve tras un intento del prearqueo (spec 066): por cada medio, solo si cuadra o no. <b>No agregar
 * campos de dinero</b> (ni {@code BigDecimal}, ni números, ni mapas): el prearqueo es a ciegas y lo vigila
 * {@code SemaforoArqueoResponseTest}.
 *
 * @param turnoId            turno contado
 * @param estadoTurno        {@code EN_ARQUEO} mientras se recuenta; {@code CERRADO} o {@code APROBADO} tras el arqueo final
 * @param intento            número del intento del cajero que se está mostrando (1, 2 o 3)
 * @param recuentosRestantes recuentos que le quedan (0 si todo cuadra, si se agotaron o si el turno ya cerró)
 * @param todoCuadra         los cinco medios cuadran
 * @param medios             los cinco medios, en el orden del enum, con su semáforo
 */
public record SemaforoArqueoResponse(Long turnoId, EstadoTurno estadoTurno, int intento, int recuentosRestantes,
        boolean todoCuadra, List<MedioSemaforo> medios) {

    /**
     * Semáforo de un medio de pago, sin montos ni signo.
     *
     * @param medio        medio de pago
     * @param resultado    {@code CUADRA} o {@code NO_CUADRA}
     * @param tieneSoporte hay al menos un soporte adjunto a ese medio
     */
    public record MedioSemaforo(MedioPago medio, ResultadoMedio resultado, boolean tieneSoporte) {
    }
}
