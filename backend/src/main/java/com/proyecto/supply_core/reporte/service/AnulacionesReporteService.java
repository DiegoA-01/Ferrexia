package com.proyecto.supply_core.reporte.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.reporte.dto.AnulacionesReporte;
import com.proyecto.supply_core.reporte.dto.AnulacionesReporte.Fila;
import com.proyecto.supply_core.reporte.dto.AnulacionesReporte.Opcion;
import com.proyecto.supply_core.reporte.dto.AnulacionesReporte.PorPersona;
import com.proyecto.supply_core.reporte.dto.AnulacionesReporte.Totales;

/**
 * Reporte de ventas anuladas (spec 049). Una sola consulta por empresa trae las anulaciones del periodo (por fecha de
 * anulación); Java aplica los filtros de caja, cajero y quien anuló, calcula los totales y pagina. Solo lectura, con
 * {@code empresa_id} a mano. Lo ven quienes tienen el permiso de reportes del dueño.
 */
@Service
public class AnulacionesReporteService {

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private final JdbcTemplate jdbc;

    /**
     * @param jdbc consultas de solo lectura
     */
    public AnulacionesReporteService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Anulaciones del periodo con sus totales y una página de filas.
     *
     * @param desde        primer día de anulación (vacío = primer día del mes)
     * @param hasta        último día de anulación (vacío = hoy)
     * @param cajaId       solo esa caja (opcional)
     * @param cajeroId     solo las ventas de ese cajero (opcional)
     * @param anuladaPorId solo las anuladas por esa persona (opcional)
     * @param sedeId       solo las cajas de esa sede (opcional)
     * @param pageable     página pedida (va de la anulación más reciente a la más antigua)
     * @return reporte con la página, los totales de todo el filtro y las anulaciones por persona
     * @throws NoEncontradoException si la sede no existe en la empresa
     */
    @Transactional(readOnly = true)
    public AnulacionesReporte reporte(LocalDate desde, LocalDate hasta, Long cajaId, Long cajeroId, Long anuladaPorId,
            Long sedeId, Pageable pageable) {
        LocalDate[] p = VentaReporteService.periodo(desde, hasta);
        List<Fila> periodo = leer(p[0], p[1], sedeId);
        return armar(p[0], p[1], periodo, filtrar(periodo, cajaId, cajeroId, anuladaPorId), pageable);
    }

    /**
     * Todas las anulaciones del filtro, sin paginar (para exportar).
     *
     * @param desde        primer día de anulación (vacío = primer día del mes)
     * @param hasta        último día de anulación (vacío = hoy)
     * @param cajaId       solo esa caja (opcional)
     * @param cajeroId     solo ese cajero (opcional)
     * @param anuladaPorId solo quien anuló (opcional)
     * @param sedeId       solo esa sede (opcional)
     * @return reporte con todas las filas en una sola página
     * @throws NoEncontradoException si la sede no existe en la empresa
     */
    @Transactional(readOnly = true)
    public AnulacionesReporte todas(LocalDate desde, LocalDate hasta, Long cajaId, Long cajeroId, Long anuladaPorId,
            Long sedeId) {
        LocalDate[] p = VentaReporteService.periodo(desde, hasta);
        List<Fila> periodo = leer(p[0], p[1], sedeId);
        return armar(p[0], p[1], periodo, filtrar(periodo, cajaId, cajeroId, anuladaPorId), null);
    }

    /**
     * @param desde  primer día
     * @param hasta  último día
     * @param sedeId sede o {@code null}
     * @return anulaciones del periodo de la empresa, la más reciente primero
     */
    private List<Fila> leer(LocalDate desde, LocalDate hasta, Long sedeId) {
        Long empresa = EmpresaContexto.requerida();
        List<Object> args = new ArrayList<>(List.of(empresa, Timestamp.valueOf(desde.atStartOfDay()),
                Timestamp.valueOf(hasta.plusDays(1).atStartOfDay())));
        String filtroSede = "";
        if (sedeId != null) {
            Integer existe = jdbc.queryForObject("SELECT COUNT(*) FROM sede WHERE id = ? AND empresa_id = ?",
                    Integer.class, sedeId, empresa);
            if (existe == null || existe == 0) {
                throw new NoEncontradoException("Sede", sedeId);
            }
            filtroSede = " AND c.sede_id = ?";
            args.add(sedeId);
        }
        return jdbc.query("""
                SELECT v.id, v.consecutivo, v.confirmada_en, v.anulada_en, v.caja_id, c.nombre AS caja,
                       v.cajero_usuario_id, uc.nombre_completo AS cajero, v.anulada_por_usuario_id,
                       ua.nombre_completo AS anulo, us.nombre_completo AS autorizo, v.motivo_anulacion,
                       v.total + v.redondeo AS total, t.cerrado_en AS turno_cerrado_en
                FROM venta v
                JOIN caja c ON c.id = v.caja_id AND c.empresa_id = v.empresa_id
                JOIN turno_caja t ON t.id = v.turno_id AND t.empresa_id = v.empresa_id
                JOIN usuario uc ON uc.id = v.cajero_usuario_id
                LEFT JOIN usuario ua ON ua.id = v.anulada_por_usuario_id
                LEFT JOIN usuario us ON us.id = v.anulacion_autorizada_por_usuario_id
                WHERE v.empresa_id = ? AND v.estado = 'ANULADA' AND v.anulada_en >= ? AND v.anulada_en < ?
                """ + filtroSede + " ORDER BY v.anulada_en DESC, v.id DESC",
                (rs, i) -> fila(rs), args.toArray());
    }

    /**
     * @param rs fila de la consulta
     * @return la anulación; es de turno cerrado si el turno de la venta ya se había cerrado al anularla
     * @throws SQLException si falta una columna
     */
    private static Fila fila(ResultSet rs) throws SQLException {
        LocalDateTime anuladaEn = fecha(rs, "anulada_en");
        LocalDateTime cierre = fecha(rs, "turno_cerrado_en");
        String origen = cierre != null && !cierre.isAfter(anuladaEn) ? "TURNO_CERRADO" : "MISMO_TURNO";
        return new Fila(rs.getLong("id"), rs.getString("consecutivo"), fecha(rs, "confirmada_en"), anuladaEn,
                rs.getLong("caja_id"), rs.getString("caja"), rs.getLong("cajero_usuario_id"), rs.getString("cajero"),
                (Long) rs.getObject("anulada_por_usuario_id"), rs.getString("anulo"), rs.getString("autorizo"),
                rs.getString("motivo_anulacion"), rs.getBigDecimal("total"), origen);
    }

    /**
     * @param filas        anulaciones del periodo
     * @param cajaId       caja o {@code null}
     * @param cajeroId     cajero o {@code null}
     * @param anuladaPorId quien anuló o {@code null}
     * @return las filas que cumplen todos los filtros dados
     */
    static List<Fila> filtrar(List<Fila> filas, Long cajaId, Long cajeroId, Long anuladaPorId) {
        return filas.stream()
                .filter(f -> cajaId == null || cajaId.equals(f.cajaId()))
                .filter(f -> cajeroId == null || cajeroId.equals(f.cajeroId()))
                .filter(f -> anuladaPorId == null || anuladaPorId.equals(f.anuladaPorId()))
                .toList();
    }

    /**
     * Arma el reporte en Java (se prueba sin base de datos).
     *
     * @param desde     primer día
     * @param hasta     último día
     * @param periodo   anulaciones del periodo, sin filtros de persona ni caja (alimentan los selectores)
     * @param filtradas anulaciones que cumplen el filtro
     * @param pageable  página pedida, o {@code null} para todo en una sola página
     * @return reporte
     */
    static AnulacionesReporte armar(LocalDate desde, LocalDate hasta, List<Fila> periodo, List<Fila> filtradas,
            Pageable pageable) {
        BigDecimal total = filtradas.stream().map(Fila::total).reduce(CERO, BigDecimal::add);
        long cerradas = filtradas.stream().filter(f -> "TURNO_CERRADO".equals(f.origen())).count();

        Map<Long, long[]> cuentas = new LinkedHashMap<>();
        Map<Long, BigDecimal> sumas = new LinkedHashMap<>();
        Map<Long, String> nombres = new LinkedHashMap<>();
        for (Fila f : filtradas) {
            Long quien = f.anuladaPorId();
            cuentas.computeIfAbsent(quien, k -> new long[1])[0]++;
            sumas.merge(quien, f.total(), BigDecimal::add);
            nombres.putIfAbsent(quien, f.anuladaPor() == null ? "Sin dato" : f.anuladaPor());
        }
        List<PorPersona> porPersona = new ArrayList<>();
        cuentas.forEach((id, n) -> porPersona.add(new PorPersona(id, nombres.get(id), n[0], sumas.get(id))));
        porPersona.sort(Comparator.comparingLong(PorPersona::anulaciones).reversed()
                .thenComparing(Comparator.comparing(PorPersona::total).reversed())
                .thenComparing(PorPersona::nombre));

        int tamano = pageable == null ? Math.max(1, filtradas.size()) : Math.max(1, pageable.getPageSize());
        int pagina = pageable == null ? 0 : Math.max(0, pageable.getPageNumber());
        int desdeFila = (int) Math.min((long) pagina * tamano, filtradas.size());
        List<Fila> contenido = filtradas.subList(desdeFila, Math.min(desdeFila + tamano, filtradas.size()));
        int paginas = (int) Math.ceil(filtradas.size() / (double) tamano);

        return new AnulacionesReporte(desde, hasta,
                new PageResponse<>(contenido, pagina, tamano, filtradas.size(), paginas),
                new Totales(filtradas.size(), total, cerradas), porPersona,
                opciones(periodo, Fila::cajaId, Fila::caja), opciones(periodo, Fila::cajeroId, Fila::cajero),
                opciones(periodo, Fila::anuladaPorId, Fila::anuladaPor));
    }

    /**
     * @param filas  anulaciones
     * @param id     id de la persona o la caja
     * @param nombre nombre para mostrar
     * @return opciones distintas, por nombre
     */
    private static List<Opcion> opciones(List<Fila> filas, Function<Fila, Long> id, Function<Fila, String> nombre) {
        Map<Long, String> distintas = new LinkedHashMap<>();
        filas.stream().filter(f -> id.apply(f) != null)
                .forEach(f -> distintas.putIfAbsent(id.apply(f), nombre.apply(f)));
        return distintas.entrySet().stream().map(e -> new Opcion(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(Opcion::nombre, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    /**
     * @param rs    fila
     * @param campo columna de fecha y hora
     * @return fecha y hora ({@code null} si está vacía)
     * @throws SQLException si la columna no existe
     */
    private static LocalDateTime fecha(ResultSet rs, String campo) throws SQLException {
        Timestamp t = rs.getTimestamp(campo);
        return t == null ? null : t.toLocalDateTime();
    }
}
