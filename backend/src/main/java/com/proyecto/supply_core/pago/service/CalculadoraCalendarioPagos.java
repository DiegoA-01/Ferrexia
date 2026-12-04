package com.proyecto.supply_core.pago.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.proyecto.supply_core.pago.dto.CalendarioPagosResponse;
import com.proyecto.supply_core.pago.dto.CalendarioPagosResponse.FacturaPorPagar;
import com.proyecto.supply_core.pago.dto.CalendarioPagosResponse.SemanaPagos;

/**
 * Cálculo del calendario de pagos (spec 057), en Java puro: plazo de pago leído de las condiciones de la cotización,
 * saldo de cada factura y agrupación por semana de vencimiento.
 */
public final class CalculadoraCalendarioPagos {

    /** Plazo cuando las condiciones no dicen nada (crédito usual con proveedores). */
    public static final int PLAZO_POR_DEFECTO = 30;

    private static final Pattern DIAS = Pattern.compile("(\\d{1,3})\\s*d[ií]as");

    /** Clase de utilidades: no se instancia. */
    private CalculadoraCalendarioPagos() {
    }

    /**
     * Plazo de pago en días: "Contado" es 0, "A 30 días" es 30; sin dato vale {@link #PLAZO_POR_DEFECTO}.
     *
     * @param condiciones condiciones comerciales de la cotización elegida ({@code null} si no hay)
     * @return días de plazo
     */
    public static int plazoDias(String condiciones) {
        if (condiciones == null || condiciones.isBlank()) {
            return PLAZO_POR_DEFECTO;
        }
        String texto = condiciones.toLowerCase(Locale.ROOT);
        Matcher m = DIAS.matcher(texto);
        if (m.find()) {
            return Integer.parseInt(m.group(1));
        }
        return texto.contains("contado") ? 0 : PLAZO_POR_DEFECTO;
    }

    /**
     * Factura registrada de una orden.
     *
     * @param numero       número de la factura
     * @param orden        consecutivo de la orden
     * @param proveedor    razón social del proveedor
     * @param fechaFactura fecha de la factura
     * @param total        total facturado
     * @param plazoDias    plazo de pago de la orden
     */
    public record Factura(String numero, String orden, String proveedor, LocalDate fechaFactura, BigDecimal total,
            int plazoDias) {
    }

    /**
     * Arma el calendario: los pagos registrados de cada orden cubren sus facturas de la más vieja a la más nueva; lo
     * que queda sin cubrir se agrupa por la semana (lunes) en que vence.
     *
     * @param facturas      facturas no anuladas
     * @param pagadoPorOrden total pagado (registrado) por consecutivo de orden
     * @param hoy           fecha de referencia para marcar las vencidas
     * @return semanas en orden, cada una con su total
     */
    public static CalendarioPagosResponse calendario(List<Factura> facturas, Map<String, BigDecimal> pagadoPorOrden,
            LocalDate hoy) {
        Map<String, BigDecimal> disponible = new LinkedHashMap<>(pagadoPorOrden);
        List<FacturaPorPagar> pendientes = new ArrayList<>();
        facturas.stream().sorted(Comparator.comparing(Factura::fechaFactura).thenComparing(Factura::numero))
                .forEach(f -> {
                    BigDecimal pagado = disponible.getOrDefault(f.orden(), BigDecimal.ZERO);
                    BigDecimal aplicado = pagado.min(f.total());
                    disponible.put(f.orden(), pagado.subtract(aplicado));
                    BigDecimal saldo = f.total().subtract(aplicado);
                    if (saldo.signum() > 0) {
                        LocalDate vence = f.fechaFactura().plusDays(f.plazoDias());
                        pendientes.add(new FacturaPorPagar(f.numero(), f.orden(), f.proveedor(), f.fechaFactura(),
                                f.plazoDias(), vence, f.total(), saldo, vence.isBefore(hoy)));
                    }
                });
        Map<LocalDate, List<FacturaPorPagar>> porSemana = new LinkedHashMap<>();
        pendientes.stream().sorted(Comparator.comparing(FacturaPorPagar::vence).thenComparing(FacturaPorPagar::numero))
                .forEach(p -> porSemana.computeIfAbsent(
                        p.vence().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), k -> new ArrayList<>())
                        .add(p));
        List<SemanaPagos> semanas = porSemana.entrySet().stream().map(e -> new SemanaPagos(e.getKey(),
                e.getValue().stream().map(FacturaPorPagar::saldo).reduce(BigDecimal.ZERO, BigDecimal::add),
                e.getValue())).toList();
        BigDecimal total = pendientes.stream().map(FacturaPorPagar::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal vencido = pendientes.stream().filter(FacturaPorPagar::vencida).map(FacturaPorPagar::saldo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CalendarioPagosResponse(total, vencido, semanas);
    }
}
