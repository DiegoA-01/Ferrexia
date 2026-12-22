package com.proyecto.supply_core.caja.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.enums.OrigenArqueo;
import com.proyecto.supply_core.caja.enums.ResultadoMedio;

/**
 * Detalle del arqueo de un turno (spec 066): todos los intentos con sus montos, los soportes y los medios sin soporte.
 * Lo calcula Java; la pantalla solo lo muestra. El cajero lo ve únicamente con el turno cerrado y sin los intentos del
 * supervisor.
 *
 * @param turnoId          turno
 * @param estado           estado del turno
 * @param arqueoIniciadoEn momento del primer intento; {@code null} si el turno no pasó por el prearqueo
 * @param esperado         esperado por medio: el guardado al cerrar o, en un turno vigente, el del último intento del cajero
 * @param intentos         intentos del cajero y del supervisor, cada grupo en orden
 * @param soportes         soportes adjuntos, en el orden en que se subieron
 * @param sinSoporte       medios distintos del efectivo con algo contado en el último intento del cajero y sin soporte
 * @param tolerancia       tolerancia de diferencia por medio de la empresa
 */
public record ArqueoDetalleResponse(Long turnoId, EstadoTurno estado, LocalDateTime arqueoIniciadoEn,
        Map<MedioPago, BigDecimal> esperado, List<IntentoArqueo> intentos, List<SoporteArqueo> soportes,
        List<MedioPago> sinSoporte, BigDecimal tolerancia) {

    /**
     * Un intento de conteo.
     *
     * @param id         intento
     * @param origen     cajero o supervisor
     * @param numero     número dentro de su origen
     * @param contadoPor nombre de quien contó
     * @param creadoEn   momento
     * @param observacion nota, opcional
     * @param todoCuadra todos los medios cuadraron
     * @param conteo     billetes y monedas del efectivo, si se contó por denominación
     * @param medios     los cinco medios con sus montos
     */
    public record IntentoArqueo(Long id, OrigenArqueo origen, int numero, String contadoPor, LocalDateTime creadoEn,
            String observacion, boolean todoCuadra, List<ConteoDenominacion> conteo, List<MedioArqueo> medios) {
    }

    /**
     * Montos de un medio en un intento.
     *
     * @param medio      medio de pago
     * @param contado    lo contado
     * @param esperado   lo que debía haber
     * @param diferencia contado menos esperado
     * @param resultado  {@code CUADRA} o {@code NO_CUADRA}
     * @param recontado  {@code false} si se arrastró de un intento anterior en verde
     */
    public record MedioArqueo(MedioPago medio, BigDecimal contado, BigDecimal esperado, BigDecimal diferencia,
            ResultadoMedio resultado, boolean recontado) {
    }

    /**
     * Un soporte adjunto.
     *
     * @param id            soporte
     * @param medio         medio que respalda
     * @param documentoId   documento (se descarga con {@code GET /api/documentos/{id}/contenido})
     * @param nombreArchivo nombre del archivo
     * @param subidoPor     nombre de quien lo subió
     * @param creadoEn      momento
     */
    public record SoporteArqueo(Long id, MedioPago medio, Long documentoId, String nombreArchivo, String subidoPor,
            LocalDateTime creadoEn) {
    }
}
