package com.proyecto.supply_core.plataforma.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.proyecto.supply_core.plataforma.entity.PagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.MetodoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.Situacion;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Cuerpos y respuestas de los pagos de la suscripción y del vencimiento (spec 061). Los valores y las fechas los
 * calcula Java; la pantalla solo los muestra.
 */
public final class PagoDtos {

    /** Clase contenedora: no se instancia. */
    private PagoDtos() {
    }

    /**
     * Registro de un pago.
     *
     * @param empresaId empresa que pagó
     * @param valor     valor recibido en pesos (COP)
     * @param metodo    método de pago
     * @param referencia referencia del pago (obligatoria salvo en efectivo)
     * @param estado    PENDIENTE, EN_PROCESO o RECIBIDO
     * @param meses     meses que cubre (1 a 120, hasta 10 años)
     * @param fechaPago fecha del pago (no futura)
     * @param nota      nota libre
     */
    public record PagoNuevo(
            @NotNull(message = "es obligatorio") @Positive(message = "debe ser un id válido")
            Long empresaId,

            @NotNull(message = "es obligatorio") @DecimalMin(value = "1", message = "debe ser al menos 1")
            @Digits(integer = 16, fraction = 2, message = "máximo 16 enteros y 2 decimales")
            BigDecimal valor,

            @NotNull(message = "es obligatorio")
            MetodoPagoSuscripcion metodo,

            @Size(max = 100, message = "máximo 100 caracteres")
            String referencia,

            @NotNull(message = "es obligatorio")
            EstadoPagoSuscripcion estado,

            @NotNull(message = "es obligatorio") @Min(value = 1, message = "mínimo 1 mes")
            @Max(value = 120, message = "máximo 120 meses (10 años)")
            Integer meses,

            @NotNull(message = "es obligatorio") @PastOrPresent(message = "no puede ser futura")
            LocalDate fechaPago,

            @Size(max = 500, message = "máximo 500 caracteres")
            String nota) {
    }

    /**
     * Cambio de estado de un pago.
     *
     * @param estado EN_PROCESO, PENDIENTE o RECIBIDO
     */
    public record CambioEstadoPago(
            @NotNull(message = "es obligatorio")
            EstadoPagoSuscripcion estado) {
    }

    /**
     * Anulación de un pago.
     *
     * @param motivo por qué se anula
     */
    public record AnularPago(
            @NotBlank(message = "es obligatorio") @Size(max = 500, message = "máximo 500 caracteres")
            String motivo) {
    }

    /**
     * Vencimiento fijado a mano por el dueño.
     *
     * @param venceEn nuevo vencimiento (hoy o futuro)
     * @param motivo  por qué se fija
     */
    public record FijarVencimiento(
            @NotNull(message = "es obligatorio") @FutureOrPresent(message = "no puede ser pasada")
            LocalDate venceEn,

            @NotBlank(message = "es obligatorio") @Size(max = 500, message = "máximo 500 caracteres")
            String motivo) {
    }

    /**
     * Pago tal como lo ve la consola.
     *
     * @param id              id
     * @param empresaId       empresa
     * @param empresaNombre   nombre comercial de la empresa
     * @param valor           valor recibido
     * @param moneda          moneda (COP)
     * @param metodo          método
     * @param referencia      referencia
     * @param estado          estado
     * @param meses           meses que cubre
     * @param fechaPago       fecha del pago
     * @param nota            nota
     * @param periodoDesde    inicio del periodo cubierto (solo si fue recibido)
     * @param periodoHasta    fin del periodo cubierto = vencimiento que dejó
     * @param recibidoEn      cuándo se recibió
     * @param motivoAnulacion motivo de la anulación
     * @param anuladoEn       cuándo se anuló
     * @param registradoPor   nombre de quien lo registró
     * @param creadoEn        cuándo se registró
     */
    @Schema(name = "PagoSuscripcionResponse")
    public record PagoResponse(Long id, Long empresaId, String empresaNombre, BigDecimal valor, String moneda,
            MetodoPagoSuscripcion metodo, String referencia, EstadoPagoSuscripcion estado, Integer meses,
            LocalDate fechaPago, String nota, LocalDate periodoDesde, LocalDate periodoHasta,
            LocalDateTime recibidoEn, String motivoAnulacion, LocalDateTime anuladoEn, String registradoPor,
            LocalDateTime creadoEn) {

        /**
         * Convierte un pago.
         *
         * @param p             pago
         * @param empresaNombre nombre comercial de su empresa
         * @param registradoPor nombre de quien lo registró ({@code null} si no se conoce)
         * @return DTO
         */
        public static PagoResponse of(PagoSuscripcion p, String empresaNombre, String registradoPor) {
            return new PagoResponse(p.getId(), p.getEmpresaId(), empresaNombre, p.getValor(), p.getMoneda(),
                    p.getMetodo(), p.getReferencia(), p.getEstado(), p.getMeses(), p.getFechaPago(), p.getNota(),
                    p.getPeriodoDesde(), p.getPeriodoHasta(), p.getRecibidoEn(), p.getMotivoAnulacion(),
                    p.getAnuladoEn(), registradoPor, p.getCreadoEn());
        }
    }

    /**
     * Periodo que cubriría un pago (vista previa que calcula el servidor).
     *
     * @param periodoDesde base desde la que cuenta
     * @param periodoHasta nuevo vencimiento
     * @param reactiva     {@code true} si al recibirlo reactivaría la empresa suspendida por falta de pago
     */
    public record VistaPrevia(LocalDate periodoDesde, LocalDate periodoHasta, boolean reactiva) {
    }

    /**
     * Cantidad y suma de los pagos de un estado.
     *
     * @param estado   estado
     * @param cantidad cuántos pagos
     * @param total    suma de sus valores
     */
    public record TotalEstado(EstadoPagoSuscripcion estado, long cantidad, BigDecimal total) {
    }

    /**
     * Totales de la lista de pagos, calculados por Java.
     *
     * @param totales       un total por estado con pagos
     * @param totalRecibido suma de los pagos recibidos
     */
    public record ResumenPagos(List<TotalEstado> totales, BigDecimal totalRecibido) {
    }

    /**
     * Suscripción de una empresa con su situación frente al vencimiento.
     *
     * @param estado              estado
     * @param inicioPeriodo       inicio del periodo
     * @param diasPrueba          días de prueba
     * @param venceEn             primer día sin servicio pagado
     * @param situacion           situación frente al vencimiento
     * @param graciaHasta         último día para pagar ({@code null} sin vencimiento)
     * @param diasParaVencer      días que faltan para vencer (negativo si ya venció; {@code null} sin vencimiento)
     * @param suspensionAutomatica si la suspensión fue por falta de pago
     * @param ultimoPagoRecibido  fecha del último pago recibido ({@code null} si no hay)
     */
    public record SuscripcionResponse(EstadoSuscripcion estado, LocalDate inicioPeriodo, Integer diasPrueba,
            LocalDate venceEn, Situacion situacion, LocalDate graciaHasta, Long diasParaVencer,
            boolean suspensionAutomatica, LocalDate ultimoPagoRecibido) {
    }
}
