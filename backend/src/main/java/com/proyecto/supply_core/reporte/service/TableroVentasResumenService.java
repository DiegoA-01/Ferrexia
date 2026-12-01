package com.proyecto.supply_core.reporte.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.reporte.dto.TableroVentasResumen;
import com.proyecto.supply_core.reporte.dto.VentaReporte;
import com.proyecto.supply_core.reporte.enums.AgrupacionVenta;
import com.proyecto.supply_core.reporte.enums.PeriodoTablero;
import com.proyecto.supply_core.reporte.enums.ReferenciaMeta;

/**
 * Resumen de ventas del tablero por periodo (spec 040): reutiliza el reporte de ventas para el neto, las ventas y el
 * ticket (así coinciden con Reportes de ventas) y suma aquí la serie por hora o por día, las anuladas y el avance
 * contra la meta o el promedio de 30 días. Todo el SQL lleva {@code empresa_id} a mano.
 */
@Service
public class TableroVentasResumenService {

    /** Primera hora que siempre muestra la gráfica de hoy. */
    static final int HORA_INICIAL = 7;
    /** Última hora que siempre muestra la gráfica de hoy. */
    static final int HORA_FINAL = 21;
    /** Días del promedio de respaldo. */
    static final int DIAS_PROMEDIO = 30;

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter ETIQUETA_DIA = DateTimeFormatter.ofPattern("EEE d", ES);

    private final VentaReporteService ventaReporte;
    private final JdbcTemplate jdbc;

    /**
     * @param ventaReporte ventas netas (mismas cifras que Reportes de ventas)
     * @param jdbc         consultas de solo lectura
     */
    public TableroVentasResumenService(VentaReporteService ventaReporte, JdbcTemplate jdbc) {
        this.ventaReporte = ventaReporte;
        this.jdbc = jdbc;
    }

    /**
     * Resumen de ventas del periodo.
     *
     * @param periodo periodo (vacío = HOY)
     * @param medio   código del medio de pago por el que se filtra la serie (vacío = todos)
     * @param sedeId  solo las cajas de esa sede (vacío = toda la empresa; una sede de otra empresa da 404)
     * @return resumen calculado
     * @throws ParametroInvalidoException si el medio no existe
     */
    @Transactional(readOnly = true)
    public TableroVentasResumen resumen(PeriodoTablero periodo, String medio, Long sedeId) {
        PeriodoTablero p = periodo == null ? PeriodoTablero.HOY : periodo;
        String filtroMedio = medio == null || medio.isBlank() ? null : medio.trim().toUpperCase(Locale.ROOT);
        if (filtroMedio != null && (!VentaReporteService.MEDIOS.containsKey(filtroMedio)
                || AgregadorVentas.A_CUENTA.equals(filtroMedio))) {
            throw new ParametroInvalidoException("Medio de pago desconocido: " + medio);
        }
        LocalDate hoy = LocalDate.now();
        LocalDate desde = desde(p, hoy);
        int dias = (int) ChronoUnit.DAYS.between(desde, hoy) + 1;

        VentaReporte total = ventaReporte.deEmpresa(desde, hoy, AgrupacionVenta.MEDIO_PAGO, sedeId);
        VentaReporte.Totales t = total.totales();
        List<TableroVentasResumen.Medio> porMedio = total.filas().stream()
                .filter(f -> !AgregadorVentas.A_CUENTA.equals(f.clave()))
                .map(f -> new TableroVentasResumen.Medio(f.clave(), f.nombre(), f.neto())).toList();

        BigDecimal meta = jdbc.queryForObject("SELECT meta_ventas_dia FROM empresa WHERE id = ?", BigDecimal.class,
                EmpresaContexto.requerida());
        BigDecimal promedio30 = promedio(sedeId, hoy);
        ReferenciaMeta referencia = meta != null ? ReferenciaMeta.META
                : promedio30.signum() > 0 ? ReferenciaMeta.PROMEDIO : null;
        BigDecimal diaria = referencia == ReferenciaMeta.META ? meta : referencia == null ? null : promedio30;
        BigDecimal objetivo = diaria == null ? null
                : diaria.multiply(BigDecimal.valueOf(dias)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal avance = objetivo == null ? null : AgregadorVentas.porcentaje(t.neto(), objetivo);

        List<TableroVentasResumen.Punto> serie = serie(p, desde, hoy, filtroMedio, sedeId);
        BigDecimal totalSerie = serie.stream().map(TableroVentasResumen.Punto::neto)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new TableroVentasResumen(p, desde, hoy, dias, t.neto(), t.ventas(), t.ticketPromedio(),
                anuladas(desde, hoy, sedeId), meta, promedio30, referencia, objetivo, avance, filtroMedio, serie,
                totalSerie, porMedio, pico(serie));
    }

    /**
     * @param periodo periodo
     * @param hoy     hoy
     * @return primer día del periodo
     */
    static LocalDate desde(PeriodoTablero periodo, LocalDate hoy) {
        return switch (periodo) {
            case HOY -> hoy;
            case SEMANA -> hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MES -> hoy.withDayOfMonth(1);
        };
    }

    /**
     * @param serie puntos de la gráfica
     * @return el punto con más ventas (el primero si empatan), o {@code null} si todos están en cero
     */
    static TableroVentasResumen.Punto pico(List<TableroVentasResumen.Punto> serie) {
        TableroVentasResumen.Punto mejor = null;
        for (TableroVentasResumen.Punto s : serie) {
            if (s.neto().signum() > 0 && (mejor == null || s.neto().compareTo(mejor.neto()) > 0)) {
                mejor = s;
            }
        }
        return mejor;
    }

    /**
     * @param hora hora del día (0 a 23)
     * @return texto como "7 a. m." o "12 p. m."
     */
    static String etiquetaHora(int hora) {
        int h = hora % 12 == 0 ? 12 : hora % 12;
        return h + (hora < 12 ? " a. m." : " p. m.");
    }

    /**
     * Promedio diario de los {@value #DIAS_PROMEDIO} días anteriores a hoy (los días sin ventas cuentan como cero).
     *
     * @param sedeId sede (vacío = toda la empresa)
     * @param hoy    hoy
     * @return neto de esos días / {@value #DIAS_PROMEDIO}
     */
    private BigDecimal promedio(Long sedeId, LocalDate hoy) {
        BigDecimal neto = ventaReporte
                .deEmpresa(hoy.minusDays(DIAS_PROMEDIO), hoy.minusDays(1), AgrupacionVenta.DIA, sedeId).totales().neto();
        return neto.divide(BigDecimal.valueOf(DIAS_PROMEDIO), 2, RoundingMode.HALF_UP);
    }

    /**
     * @param desde  primer día
     * @param hasta  último día
     * @param sedeId sede (vacío = todas)
     * @return ventas anuladas en el periodo (por la fecha de anulación)
     */
    private long anuladas(LocalDate desde, LocalDate hasta, Long sedeId) {
        List<Object> args = new ArrayList<>(List.of(EmpresaContexto.requerida(), Timestamp.valueOf(desde.atStartOfDay()),
                Timestamp.valueOf(hasta.plusDays(1).atStartOfDay())));
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM venta v WHERE v.empresa_id = ? AND v.estado = 'ANULADA'"
                + " AND v.anulada_en >= ? AND v.anulada_en < ?" + filtroSede(sedeId, args), Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    /**
     * @param sedeId sede ({@code null} = sin filtro)
     * @param args   argumentos de la consulta; se le agregan los de la sede
     * @return fragmento SQL para filtrar las ventas {@code v} por la sede de su caja
     */
    private static String filtroSede(Long sedeId, List<Object> args) {
        if (sedeId == null) {
            return "";
        }
        args.add(sedeId);
        args.add(EmpresaContexto.requerida());
        return " AND v.caja_id IN (SELECT cj.id FROM caja cj WHERE cj.sede_id = ? AND cj.empresa_id = ?)";
    }

    /**
     * Ventas por hora (HOY) o por día (SEMANA y MES): lo cobrado por los pagos de las ventas confirmadas menos lo
     * reembolsado en devoluciones (por el medio filtrado, o todo el reembolso si no hay filtro).
     *
     * @param p      periodo
     * @param desde  primer día
     * @param hoy    último día
     * @param medio  medio de pago (vacío = todos)
     * @param sedeId sede (vacío = todas)
     * @return puntos en orden de tiempo, con ceros donde no hubo ventas
     */
    private List<TableroVentasResumen.Punto> serie(PeriodoTablero p, LocalDate desde, LocalDate hoy, String medio,
            Long sedeId) {
        boolean porHora = p == PeriodoTablero.HOY;
        String bucketVenta = porHora ? "HOUR(v.confirmada_en)" : "DATE(v.confirmada_en)";
        String bucketDevolucion = porHora ? "HOUR(d.creado_en)" : "DATE(d.creado_en)";
        Timestamp ini = Timestamp.valueOf(desde.atStartOfDay());
        Timestamp fin = Timestamp.valueOf(hoy.plusDays(1).atStartOfDay());
        Long empresa = EmpresaContexto.requerida();

        Map<String, BigDecimal> montos = new TreeMap<>();
        List<Object> a1 = new ArrayList<>(List.of(empresa, ini, fin));
        String sedeV = filtroSede(sedeId, a1);
        String sqlVentas = "SELECT " + bucketVenta + " AS b, SUM(pg.monto) AS m FROM venta_pago pg"
                + " JOIN venta v ON v.id = pg.venta_id WHERE v.empresa_id = ? AND v.estado = 'CONFIRMADA'"
                + " AND v.confirmada_en >= ? AND v.confirmada_en < ?" + sedeV;
        if (medio != null) {
            sqlVentas += " AND pg.medio = ?";
            a1.add(medio);
        }
        jdbc.query(sqlVentas + " GROUP BY b", rs -> {
            montos.merge(clave(rs.getObject("b"), porHora), rs.getBigDecimal("m"), BigDecimal::add);
        }, a1.toArray());

        List<Object> a2 = new ArrayList<>(List.of(empresa, ini, fin));
        String sedeD = filtroSede(sedeId, a2);
        String sqlDev;
        if (medio == null) {
            sqlDev = "SELECT " + bucketDevolucion + " AS b, SUM(d.total_reembolso) AS m FROM devolucion_venta d"
                    + " JOIN venta v ON v.id = d.venta_id WHERE d.empresa_id = ? AND v.estado = 'CONFIRMADA'"
                    + " AND d.creado_en >= ? AND d.creado_en < ?" + sedeD + " GROUP BY b";
        } else {
            sqlDev = "SELECT " + bucketDevolucion + " AS b, -SUM(mc.monto) AS m FROM devolucion_venta d"
                    + " JOIN venta v ON v.id = d.venta_id JOIN movimiento_caja mc ON mc.empresa_id = d.empresa_id"
                    + " AND mc.tipo = 'DEVOLUCION' AND mc.referencia_tipo = 'DEVOLUCION_VENTA' AND mc.referencia_id = d.id"
                    + " AND mc.medio_pago = ? WHERE d.empresa_id = ? AND v.estado = 'CONFIRMADA'"
                    + " AND d.creado_en >= ? AND d.creado_en < ?" + sedeD + " GROUP BY b";
            a2.add(0, medio);
        }
        jdbc.query(sqlDev, rs -> {
            montos.merge(clave(rs.getObject("b"), porHora), rs.getBigDecimal("m").negate(), BigDecimal::add);
        }, a2.toArray());

        return construir(porHora, desde, hoy, montos);
    }

    /**
     * @param valor   valor de la columna del bucket (hora o fecha)
     * @param porHora si el bucket es una hora
     * @return clave del punto
     */
    private static String clave(Object valor, boolean porHora) {
        if (porHora) {
            return "%02d".formatted(((Number) valor).intValue());
        }
        return valor.toString();
    }

    /**
     * Arma los puntos de la gráfica rellenando con ceros.
     *
     * @param porHora si la serie es por hora
     * @param desde   primer día
     * @param hoy     último día
     * @param montos  monto por clave ({@code "07"} o fecha ISO)
     * @return puntos en orden
     */
    static List<TableroVentasResumen.Punto> construir(boolean porHora, LocalDate desde, LocalDate hoy,
            Map<String, BigDecimal> montos) {
        Map<String, TableroVentasResumen.Punto> puntos = new LinkedHashMap<>();
        if (porHora) {
            int ini = HORA_INICIAL;
            int fin = HORA_FINAL;
            for (String k : montos.keySet()) {
                int h = Integer.parseInt(k);
                ini = Math.min(ini, h);
                fin = Math.max(fin, h);
            }
            for (int h = ini; h <= fin; h++) {
                String k = "%02d".formatted(h);
                puntos.put(k, new TableroVentasResumen.Punto(k, etiquetaHora(h), dinero(montos.get(k))));
            }
        } else {
            for (LocalDate d = desde; !d.isAfter(hoy); d = d.plusDays(1)) {
                puntos.put(d.toString(), new TableroVentasResumen.Punto(d.toString(),
                        d.format(ETIQUETA_DIA).replace(".", ""), dinero(montos.get(d.toString()))));
            }
        }
        return new ArrayList<>(puntos.values());
    }

    /**
     * @param v valor o {@code null}
     * @return con 2 decimales (0 si es {@code null})
     */
    private static BigDecimal dinero(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
    }
}
