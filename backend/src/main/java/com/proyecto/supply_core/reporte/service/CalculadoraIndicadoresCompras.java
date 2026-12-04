package com.proyecto.supply_core.reporte.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import com.proyecto.supply_core.common.util.DiasHabiles;
import com.proyecto.supply_core.reporte.dto.IndicadorDetalleFila;

/**
 * Cálculo de los indicadores de compras de la spec 057: Java puro, sin base de datos (se prueba con ejemplos a mano).
 * Cada método recibe las filas ya filtradas por empresa y período y devuelve el valor, cuántos casos lo explican y el
 * detalle. Sin casos el valor es {@code null} (no hay semáforo).
 */
public final class CalculadoraIndicadoresCompras {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final int ESCALA = 2;

    /** Clase de utilidades: no se instancia. */
    private CalculadoraIndicadoresCompras() {
    }

    /**
     * Orden que terminó de recibirse (RECIBIDA_TOTAL o CERRADA), en su versión vigente (D38).
     *
     * @param consecutivo     consecutivo de la orden
     * @param proveedor       razón social del proveedor
     * @param esperada        fecha de entrega esperada de la versión recibida
     * @param ultimaRecepcion fecha de su última recepción
     * @param completa        {@code true} si lo aceptado cubre lo pedido en todas las líneas
     */
    public record OrdenRecibida(String consecutivo, String proveedor, LocalDate esperada, LocalDate ultimaRecepcion,
            boolean completa) {
    }

    /**
     * Solicitud y la emisión de su primera orden.
     *
     * @param solicitud   consecutivo de la solicitud
     * @param orden       consecutivo de la orden
     * @param proveedor   razón social del proveedor
     * @param solicitadaEn fecha en que se creó la solicitud
     * @param emitidaEn   fecha en que se emitió la primera versión de la orden
     */
    public record SolicitudOrden(String solicitud, String orden, String proveedor, LocalDate solicitadaEn,
            LocalDate emitidaEn) {
    }

    /**
     * Línea de una orden emitida desde una RFQ, con las ofertas que hubo para esa línea (precios por unidad del
     * producto, ya normalizados) y el último precio pagado antes por el mismo producto.
     *
     * @param orden            consecutivo de la orden
     * @param proveedor        razón social del proveedor
     * @param producto         código y nombre del producto
     * @param cantidad         cantidad pedida
     * @param precioAdjudicado precio por unidad que se pagó (de la cotización elegida)
     * @param ofertas          precios por unidad de todas las ofertas válidas de la línea (incluida la elegida)
     * @param ultimoPrecio     precio de la compra anterior del mismo producto ({@code null} si no hubo)
     */
    public record LineaAhorro(String orden, String proveedor, String producto, BigDecimal cantidad,
            BigDecimal precioAdjudicado, List<BigDecimal> ofertas, BigDecimal ultimoPrecio) {
    }

    /**
     * Gasto de una orden vigente.
     *
     * @param orden     consecutivo
     * @param proveedor razón social del proveedor
     * @param contrato  {@code true} si salió de un contrato (orden directa)
     * @param subtotal  subtotal antes de impuestos
     */
    public record GastoOrden(String orden, String proveedor, boolean contrato, BigDecimal subtotal) {
    }

    /**
     * Factura con su pago final registrado.
     *
     * @param factura      número de la factura
     * @param orden        consecutivo de la orden
     * @param proveedor    razón social del proveedor
     * @param fechaFactura fecha de la factura
     * @param fechaPago    fecha del pago final
     */
    public record FacturaPagada(String factura, String orden, String proveedor, LocalDate fechaFactura,
            LocalDate fechaPago) {
    }

    /**
     * Resultado de un indicador.
     *
     * @param valor      valor del período ({@code null} sin casos)
     * @param casos      cuántos casos lo explican
     * @param secundario dato complementario ({@code null} si no aplica): en el ahorro, el ahorro frente al último
     *                   precio pagado
     * @param detalle    filas que lo explican
     */
    public record Resultado(BigDecimal valor, int casos, BigDecimal secundario, List<IndicadorDetalleFila> detalle) {
    }

    /**
     * Entregas a tiempo y completas: órdenes cuya última recepción llegó a más tardar en la fecha esperada y cuya
     * cantidad aceptada cubre lo pedido, sobre las órdenes que terminaron de recibirse.
     *
     * @param ordenes órdenes recibidas del período
     * @return porcentaje de 0 a 100
     */
    public static Resultado otif(List<OrdenRecibida> ordenes) {
        List<IndicadorDetalleFila> detalle = new ArrayList<>();
        int cumplen = 0;
        for (OrdenRecibida o : ordenes) {
            long atraso = Math.max(0, DiasHabiles.calendario(o.esperada(), o.ultimaRecepcion()));
            boolean aTiempo = atraso == 0;
            boolean cumple = aTiempo && o.completa();
            if (cumple) {
                cumplen++;
            }
            String descripcion = (aTiempo ? "A tiempo" : "Llegó " + atraso + " día(s) tarde") + " · "
                    + (o.completa() ? "completa" : "incompleta");
            detalle.add(new IndicadorDetalleFila(o.consecutivo(), o.proveedor(), descripcion,
                    BigDecimal.valueOf(atraso), cumple));
        }
        detalle.sort(Comparator.comparing(IndicadorDetalleFila::cumple).thenComparing(IndicadorDetalleFila::referencia));
        return new Resultado(porcentaje(cumplen, ordenes.size()), ordenes.size(), null, detalle);
    }

    /**
     * Días hábiles promedio de la solicitud a la emisión de su orden.
     *
     * @param casos solicitudes con orden emitida en el período
     * @param meta  meta vigente, para marcar en el detalle qué casos la cumplen ({@code null} si no se marca)
     * @return promedio en días hábiles
     */
    public static Resultado diasSolicitudOrden(List<SolicitudOrden> casos, BigDecimal meta) {
        List<IndicadorDetalleFila> detalle = new ArrayList<>();
        BigDecimal suma = BigDecimal.ZERO;
        for (SolicitudOrden c : casos) {
            BigDecimal dias = BigDecimal.valueOf(DiasHabiles.entre(c.solicitadaEn(), c.emitidaEn()));
            suma = suma.add(dias);
            detalle.add(new IndicadorDetalleFila(c.orden(), c.proveedor(), "Solicitud " + c.solicitud(), dias,
                    meta == null ? null : dias.compareTo(meta) <= 0));
        }
        detalle.sort(Comparator.comparing(IndicadorDetalleFila::valor).reversed());
        return new Resultado(promedio(suma, casos.size()), casos.size(), null, detalle);
    }

    /**
     * Ahorro en compras (D37): por cada línea, (mediana de las ofertas − precio adjudicado) × cantidad, sobre la
     * mediana × cantidad de todas las líneas. Como dato secundario, el mismo cálculo frente al último precio pagado
     * (solo las líneas que tienen compra anterior). Un valor negativo es sobrecosto.
     *
     * @param lineas líneas adjudicadas del período
     * @return porcentaje de ahorro
     */
    public static Resultado ahorro(List<LineaAhorro> lineas) {
        List<IndicadorDetalleFila> detalle = new ArrayList<>();
        BigDecimal referencia = BigDecimal.ZERO;
        BigDecimal ahorrado = BigDecimal.ZERO;
        BigDecimal referenciaUltimo = BigDecimal.ZERO;
        BigDecimal ahorradoUltimo = BigDecimal.ZERO;
        int casos = 0;
        for (LineaAhorro l : lineas) {
            BigDecimal mediana = mediana(l.ofertas());
            if (mediana == null || l.precioAdjudicado() == null || l.cantidad() == null) {
                continue;
            }
            casos++;
            BigDecimal valorReferencia = mediana.multiply(l.cantidad());
            BigDecimal ahorroLinea = mediana.subtract(l.precioAdjudicado()).multiply(l.cantidad());
            referencia = referencia.add(valorReferencia);
            ahorrado = ahorrado.add(ahorroLinea);
            if (l.ultimoPrecio() != null) {
                referenciaUltimo = referenciaUltimo.add(l.ultimoPrecio().multiply(l.cantidad()));
                ahorradoUltimo = ahorradoUltimo.add(l.ultimoPrecio().subtract(l.precioAdjudicado()).multiply(l.cantidad()));
            }
            String descripcion = l.producto() + " · " + l.ofertas().size() + " oferta(s), mediana "
                    + mediana.setScale(0, RoundingMode.HALF_UP).toPlainString() + ", pagado "
                    + l.precioAdjudicado().setScale(0, RoundingMode.HALF_UP).toPlainString();
            detalle.add(new IndicadorDetalleFila(l.orden(), l.proveedor(), descripcion,
                    ahorroLinea.setScale(ESCALA, RoundingMode.HALF_UP), ahorroLinea.signum() >= 0));
        }
        detalle.sort(Comparator.comparing(IndicadorDetalleFila::valor).reversed());
        return new Resultado(razon(ahorrado, referencia), casos, razon(ahorradoUltimo, referenciaUltimo), detalle);
    }

    /**
     * Compras con contrato: gasto de órdenes por contrato sobre el gasto total.
     *
     * @param ordenes órdenes vigentes emitidas en el período
     * @return porcentaje
     */
    public static Resultado comprasConContrato(List<GastoOrden> ordenes) {
        List<IndicadorDetalleFila> detalle = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal conContrato = BigDecimal.ZERO;
        for (GastoOrden o : ordenes) {
            BigDecimal subtotal = Objects.requireNonNullElse(o.subtotal(), BigDecimal.ZERO);
            total = total.add(subtotal);
            if (o.contrato()) {
                conContrato = conContrato.add(subtotal);
            }
            detalle.add(new IndicadorDetalleFila(o.orden(), o.proveedor(), o.contrato() ? "Por contrato" : "Por RFQ",
                    subtotal, o.contrato()));
        }
        detalle.sort(Comparator.comparing(IndicadorDetalleFila::valor).reversed());
        return new Resultado(total.signum() == 0 ? null : razon(conContrato, total), ordenes.size(), null, detalle);
    }

    /**
     * Días calendario promedio entre la factura y su pago final (un pago anterior a la factura cuenta como 0 días).
     *
     * @param facturas facturas pagadas en el período
     * @param meta     meta vigente, para marcar en el detalle qué casos la cumplen ({@code null} si no se marca)
     * @return promedio en días
     */
    public static Resultado diasPago(List<FacturaPagada> facturas, BigDecimal meta) {
        List<IndicadorDetalleFila> detalle = new ArrayList<>();
        BigDecimal suma = BigDecimal.ZERO;
        for (FacturaPagada f : facturas) {
            BigDecimal dias = BigDecimal.valueOf(Math.max(0, DiasHabiles.calendario(f.fechaFactura(), f.fechaPago())));
            suma = suma.add(dias);
            detalle.add(new IndicadorDetalleFila(f.factura(), f.proveedor(), "Orden " + f.orden(), dias,
                    meta == null ? null : dias.compareTo(meta) <= 0));
        }
        detalle.sort(Comparator.comparing(IndicadorDetalleFila::valor).reversed());
        return new Resultado(promedio(suma, facturas.size()), facturas.size(), null, detalle);
    }

    /**
     * Mediana de una lista de precios (sin los nulos).
     *
     * @param valores precios
     * @return mediana o {@code null} si no hay
     */
    static BigDecimal mediana(List<BigDecimal> valores) {
        List<BigDecimal> ordenados = valores == null ? List.of()
                : valores.stream().filter(Objects::nonNull).sorted().toList();
        int n = ordenados.size();
        if (n == 0) {
            return null;
        }
        if (n % 2 == 1) {
            return ordenados.get(n / 2);
        }
        return ordenados.get(n / 2 - 1).add(ordenados.get(n / 2)).divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);
    }

    private static BigDecimal porcentaje(int parte, int total) {
        return total == 0 ? null
                : BigDecimal.valueOf(parte).multiply(CIEN).divide(BigDecimal.valueOf(total), ESCALA, RoundingMode.HALF_UP);
    }

    private static BigDecimal razon(BigDecimal parte, BigDecimal total) {
        return total.signum() == 0 ? null : parte.multiply(CIEN).divide(total, ESCALA, RoundingMode.HALF_UP);
    }

    private static BigDecimal promedio(BigDecimal suma, int casos) {
        return casos == 0 ? null : suma.divide(BigDecimal.valueOf(casos), ESCALA, RoundingMode.HALF_UP);
    }
}
