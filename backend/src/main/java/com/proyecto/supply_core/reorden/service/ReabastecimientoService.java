package com.proyecto.supply_core.reorden.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.util.DiasHabiles;
import com.proyecto.supply_core.compra.clasificacion.dto.ClaseAbcXyz;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService;
import com.proyecto.supply_core.compra.solicitud.dto.LineaSolicitudRequest;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudRequest;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudResponse;
import com.proyecto.supply_core.compra.solicitud.service.SolicitudService;
import com.proyecto.supply_core.contrato.repository.ContratoRepository;
import com.proyecto.supply_core.empresa.dto.EmpresaResponse;
import com.proyecto.supply_core.empresa.service.EmpresaService;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.reorden.dto.CronogramaResponse;
import com.proyecto.supply_core.reorden.dto.EntregaHistorica;
import com.proyecto.supply_core.reorden.dto.ReabastecimientoBorradorRequest;
import com.proyecto.supply_core.reorden.dto.ReabastecimientoItem;
import com.proyecto.supply_core.reorden.dto.ReabastecimientoResponse;
import com.proyecto.supply_core.reorden.dto.ResumenSede;
import com.proyecto.supply_core.inventario.entity.ProductoSede;
import com.proyecto.supply_core.inventario.repository.ProductoSedeRepository;
import com.proyecto.supply_core.reorden.enums.EstadoReabastecimiento;
import com.proyecto.supply_core.reorden.repository.ReordenRepository;
import com.proyecto.supply_core.reporte.dto.RotacionItem;
import com.proyecto.supply_core.reporte.dto.RotacionResponse;
import com.proyecto.supply_core.reporte.service.RotacionService;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.SesionActual;

/**
 * Plan de reabastecimiento: pedir a tiempo según lo que se consume y lo que tarda el proveedor.
 * <p>Para cada producto activo, con L = días de calendario hasta que llega un pedido hecho hoy (plazo en días
 * hábiles), S = días de calendario del colchón de seguridad y C = días de cobertura de la empresa:</p>
 * <pre>
 * consumo diario  = salidas de los últimos {@value RotacionService#DIAS_POR_DEFECTO} días ÷ días
 * disponible      = stock + por recibir de órdenes + ya pedido en solicitudes
 * punto de pedido = máx(consumo × (L + S), stock mínimo)
 * cantidad        = máx(consumo × (L + S + C), stock mínimo) − disponible, redondeada hacia arriba
 *                   (sin pasar del stock máximo si lo tiene)
 * </pre>
 * <ul>
 *   <li>{@code URGENTE}: stock + por recibir no alcanza ni para L días: se acaba antes de que llegue lo que se pida hoy.</li>
 *   <li>{@code PEDIR_YA}: disponible ≤ punto de pedido, o stock bajo el mínimo.</li>
 *   <li>{@code PRONTO}: el disponible llega al punto de pedido en {@value #DIAS_PRONTO} días hábiles o menos.</li>
 *   <li>{@code SIN_CONSUMO}: sin salidas en el período y sobre el mínimo.</li>
 * </ul>
 * <p>Los días hábiles excluyen sábados, domingos y festivos de Colombia ({@link DiasHabiles}). El plazo histórico
 * (promedio de lo que tardaron las entregas del último año) es solo una pista para ajustar el plazo del producto.</p>
 * <p><b>Solo sugiere</b> (regla de oro 1): el borrador es una solicitud BORRADOR que sigue el flujo normal.</p>
 */
@Service
public class ReabastecimientoService {

    /** Días hábiles hacia adelante en los que un pedido se considera "pronto". */
    public static final int DIAS_PRONTO = 5;
    /** Días hacia atrás de órdenes usadas para el plazo histórico. */
    static final int DIAS_HISTORIAL = 365;
    /** Máximo de meses del cronograma de compras. */
    static final int MESES_MAXIMOS = 6;
    /** Texto del motivo de las solicitudes creadas desde el plan. */
    static final String MOTIVO_BORRADOR = "Reabastecimiento por consumo y plazo de entrega";
    private static final int ESCALA = 4;
    /** Fechas de los motivos como se leen en Colombia: "25 de noviembre". */
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es-CO"));
    /** Igual que {@link #FECHA} pero con el año, para fechas de otro año. */
    private static final DateTimeFormatter FECHA_ANIO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy",
            Locale.forLanguageTag("es-CO"));

    private final RotacionService rotacionService;
    private final ProductoRepository productoRepository;
    private final ReordenService reordenService;
    private final ReordenRepository reordenRepository;
    private final EmpresaService empresaService;
    private final SolicitudService solicitudService;
    private final AuditoriaService auditoriaService;
    private final ProductoSedeRepository productoSedeRepository;
    private final ClasificacionService clasificacionService;
    private final ContratoRepository contratoRepository;
    private final Clock reloj;

    /**
     * @param rotacionService    consumo de cada producto en el período
     * @param productoRepository plazos propios, máximos y unidad de cada producto
     * @param reordenService     lo que viene en camino (órdenes y solicitudes)
     * @param reordenRepository  historial de entregas
     * @param empresaService     valores por defecto de la empresa
     * @param solicitudService   creación del borrador
     * @param auditoriaService   registro de borradores generados
     * @param productoSedeRepository mínimos y máximos propios de cada sede
     * @param clasificacionService   clase ABC-XYZ y cuadrante vigentes de cada producto
     * @param contratoRepository     contratos que vencen (cronograma de compras)
     */
    @Autowired
    public ReabastecimientoService(RotacionService rotacionService, ProductoRepository productoRepository,
            ReordenService reordenService, ReordenRepository reordenRepository, EmpresaService empresaService,
            SolicitudService solicitudService, AuditoriaService auditoriaService,
            ProductoSedeRepository productoSedeRepository, ClasificacionService clasificacionService,
            ContratoRepository contratoRepository) {
        this(rotacionService, productoRepository, reordenService, reordenRepository, empresaService, solicitudService,
                auditoriaService, productoSedeRepository, clasificacionService, contratoRepository,
                Clock.systemDefaultZone());
    }

    /**
     * @param rotacionService    consumo de cada producto en el período
     * @param productoRepository plazos propios, máximos y unidad de cada producto
     * @param reordenService     lo que viene en camino (órdenes y solicitudes)
     * @param reordenRepository  historial de entregas
     * @param empresaService     valores por defecto de la empresa
     * @param solicitudService   creación del borrador
     * @param auditoriaService   registro de borradores generados
     * @param productoSedeRepository mínimos y máximos propios de cada sede
     * @param clasificacionService   clase ABC-XYZ y cuadrante vigentes de cada producto
     * @param contratoRepository     contratos que vencen (cronograma de compras)
     * @param reloj              reloj para saber qué día es hoy (se cambia en las pruebas)
     */
    ReabastecimientoService(RotacionService rotacionService, ProductoRepository productoRepository,
            ReordenService reordenService, ReordenRepository reordenRepository, EmpresaService empresaService,
            SolicitudService solicitudService, AuditoriaService auditoriaService,
            ProductoSedeRepository productoSedeRepository, ClasificacionService clasificacionService,
            ContratoRepository contratoRepository, Clock reloj) {
        this.productoSedeRepository = productoSedeRepository;
        this.clasificacionService = clasificacionService;
        this.contratoRepository = contratoRepository;
        this.rotacionService = rotacionService;
        this.productoRepository = productoRepository;
        this.reordenService = reordenService;
        this.reordenRepository = reordenRepository;
        this.empresaService = empresaService;
        this.solicitudService = solicitudService;
        this.auditoriaService = auditoriaService;
        this.reloj = reloj;
    }

    /**
     * Plan de reabastecimiento de todos los productos activos de la empresa de la sesión.
     *
     * @return plan con resumen, de más a menos urgente
     */
    @Transactional(readOnly = true)
    public ReabastecimientoResponse plan() {
        return plan(null);
    }

    /**
     * Plan de reabastecimiento de la empresa o de una sede. Por sede cuentan el stock y el consumo de sus bodegas, las
     * órdenes que llegan a ellas y el mínimo y máximo propios de la sede (si no tiene, se guía solo por su consumo);
     * no se descuentan las solicitudes, que no tienen sede. En la vista por sede, si otra sede tiene sobrante del
     * producto, se sugiere trasladar antes de comprar.
     *
     * @param sedeId sede, o {@code null} para toda la empresa
     * @return plan con resumen, de más a menos urgente
     * @throws com.proyecto.supply_core.common.exception.NoEncontradoException si la sede no es de la empresa
     */
    @Transactional(readOnly = true)
    public ReabastecimientoResponse plan(Long sedeId) {
        if (sedeId == null) {
            return planBase(null);
        }
        ReabastecimientoResponse propio = planBase(sedeId);   // valida la sede (404 si no es de la empresa)
        Map<Long, ReabastecimientoResponse> planes = planesDeSedes();
        planes.put(sedeId, propio);
        return conTraslados(sedeId, propio, planes, nombresDeSedes());
    }

    /**
     * Comparación de las sedes activas: cuántos productos tiene cada una en cada estado y cuántos podría cubrir
     * trasladando desde otra sede.
     *
     * @return una fila por sede activa, por nombre
     */
    @Transactional(readOnly = true)
    public List<ResumenSede> resumenSedes() {
        Map<Long, ReabastecimientoResponse> planes = planesDeSedes();
        Map<Long, String> nombres = nombresDeSedes();
        List<ResumenSede> filas = new ArrayList<>();
        nombres.forEach((id, nombre) -> {
            ReabastecimientoResponse p = conTraslados(id, planes.get(id), planes, nombres);
            filas.add(new ResumenSede(id, nombre, p.items().size(), p.urgentes(), p.pedirYa(), p.pronto(), p.ok(),
                    p.sinConsumo(), p.items().stream().filter(i -> i.cantidadTraslado().signum() > 0).count()));
        });
        return filas;
    }

    /**
     * Planes con traslados de cada sede activa (para el resumen diario por sede).
     *
     * @return plan por nombre de sede, en orden alfabético; vacío si la empresa tiene menos de dos sedes
     */
    @Transactional(readOnly = true)
    public Map<String, ReabastecimientoResponse> planesPorSede() {
        Map<Long, String> nombres = nombresDeSedes();
        if (nombres.size() < 2) {
            return Map.of();
        }
        Map<Long, ReabastecimientoResponse> planes = planesDeSedes();
        Map<String, ReabastecimientoResponse> resultado = new LinkedHashMap<>();
        nombres.forEach((id, nombre) -> resultado.put(nombre, conTraslados(id, planes.get(id), planes, nombres)));
        return resultado;
    }

    /**
     * @return id y nombre de las sedes activas, en orden alfabético
     */
    private Map<Long, String> nombresDeSedes() {
        Map<Long, String> nombres = new LinkedHashMap<>();
        productoSedeRepository.sedesActivas().forEach(s -> nombres.put(s.getId(), s.getNombre()));
        return nombres;
    }

    /**
     * @return plan sin traslados de cada sede activa
     */
    private Map<Long, ReabastecimientoResponse> planesDeSedes() {
        Map<Long, ReabastecimientoResponse> planes = new HashMap<>();
        nombresDeSedes().keySet().forEach(id -> planes.put(id, planBase(id)));
        return planes;
    }

    /**
     * Agrega al plan de una sede el traslado sugerido desde la sede con más sobrante de cada producto que necesita.
     *
     * @param sedeId  sede del plan
     * @param plan    plan de la sede sin traslados
     * @param planes  planes de todas las sedes
     * @param nombres nombres de las sedes
     * @return plan con traslados
     */
    static ReabastecimientoResponse conTraslados(Long sedeId, ReabastecimientoResponse plan,
            Map<Long, ReabastecimientoResponse> planes, Map<Long, String> nombres) {
        List<ReabastecimientoItem> items = plan.items().stream().map(i -> {
            if (i.cantidadSugerida() == null || i.cantidadSugerida().signum() <= 0) {
                return i;
            }
            Long mejorSede = null;
            BigDecimal mejorSobrante = BigDecimal.ZERO;
            for (Map.Entry<Long, ReabastecimientoResponse> otra : planes.entrySet()) {
                if (otra.getKey().equals(sedeId)) {
                    continue;
                }
                for (ReabastecimientoItem o : otra.getValue().items()) {
                    if (o.productoId().equals(i.productoId()) && o.sobrante().compareTo(mejorSobrante) > 0) {
                        mejorSobrante = o.sobrante();
                        mejorSede = otra.getKey();
                    }
                }
            }
            if (mejorSede == null) {
                return i;
            }
            BigDecimal traslado = i.cantidadSugerida().min(mejorSobrante).setScale(0, RoundingMode.FLOOR)
                    .setScale(ESCALA);
            return traslado.signum() > 0 ? i.conTraslado(traslado, mejorSede, nombres.get(mejorSede)) : i;
        }).toList();
        return new ReabastecimientoResponse(plan.hoy(), plan.diasConsumo(), plan.plazoEntregaDefecto(),
                plan.seguridadDefecto(), plan.coberturaDefecto(), plan.urgentes(), plan.pedirYa(), plan.pronto(),
                plan.ok(), plan.sinConsumo(), items);
    }

    /**
     * Plan sin traslados de la empresa o de una sede.
     *
     * @param sedeId sede, o {@code null} para toda la empresa
     * @return plan con resumen
     */
    private ReabastecimientoResponse planBase(Long sedeId) {
        LocalDate hoy = LocalDate.now(reloj);
        EmpresaResponse empresa = empresaService.obtener();
        RotacionResponse rotacion = rotacionService.rotacion(null, hoy, null, sedeId);
        List<Long> ids = rotacion.items().stream().map(RotacionItem::productoId).toList();
        if (ids.isEmpty()) {
            return new ReabastecimientoResponse(hoy, rotacion.dias(), empresa.plazoEntregaDiasDefecto(),
                    empresa.diasSeguridadDefecto(), empresa.diasCoberturaDefecto(), 0, 0, 0, 0, 0, List.of());
        }
        Map<Long, Producto> productos = productoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        // dos consultas por plan (no por producto); sin sesión (tarea del aviso diario) no hay etiquetas
        Map<Long, ClaseAbcXyz> clases = clasificacionService.clasesDe(ids);
        boolean verClasificacion = SesionActual.opcional().map(u -> u.tienePermiso(Permisos.KRALJIC_VER)).orElse(false);
        Map<Long, Cuadrante> cuadrantes = verClasificacion ? clasificacionService.cuadrantesDe(ids) : Map.of();
        Map<Long, BigDecimal> porRecibir = reordenService.porRecibir(ids, sedeId);
        Map<Long, BigDecimal> enSolicitudes = sedeId == null ? reordenService.enSolicitudes(ids) : Map.of();
        Map<Long, Historial> historial = historial(ids, hoy);
        Map<Long, ProductoSede> limitesSede = sedeId == null ? Map.of()
                : productoSedeRepository.deSede(sedeId, ids).stream()
                        .collect(Collectors.toMap(ps -> ps.getProducto().getId(), Function.identity()));

        List<ReabastecimientoItem> items = new ArrayList<>();
        for (RotacionItem r : rotacion.items()) {
            Producto p = productos.get(r.productoId());
            if (p == null) {
                continue;
            }
            ClaseAbcXyz clase = clases.get(r.productoId());
            // los días propios del producto mandan sobre la seguridad; "bajo pedido" (CZ) aplica siempre
            Parametros parametros = new Parametros(
                    p.getPlazoEntregaDias() != null ? p.getPlazoEntregaDias() : empresa.plazoEntregaDiasDefecto(),
                    p.getPlazoEntregaDias() != null,
                    p.getDiasSeguridad() != null ? p.getDiasSeguridad()
                            : seguridadPorClase(empresa.diasSeguridadDefecto(), clase),
                    empresa.diasCoberturaDefecto(), esBajoPedido(clase));
            ProductoSede limite = limitesSede.get(r.productoId());
            RotacionItem base = sedeId == null ? r
                    : conMinimo(r, limite == null ? BigDecimal.ZERO : limite.getStockMinimo());
            BigDecimal maximo = sedeId == null ? p.getStockMaximo() : limite == null ? null : limite.getStockMaximo();
            ReabastecimientoItem item = calcular(base, maximo,
                    porRecibir.getOrDefault(r.productoId(), BigDecimal.ZERO),
                    enSolicitudes.getOrDefault(r.productoId(), BigDecimal.ZERO), rotacion.dias(), parametros,
                    historial.get(r.productoId()), hoy);
            if (verClasificacion) {
                Cuadrante cuadrante = cuadrantes.get(r.productoId());
                item = item.conClasificacion(clase == null ? null : clase.abc(), clase == null ? null : clase.xyz(),
                        cuadrante == null ? null : cuadrante.nombre());
            }
            items.add(item);
        }
        items.sort(Comparator.comparing(ReabastecimientoItem::estado)
                .thenComparing(ReabastecimientoItem::pedirAntesDe, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ReabastecimientoItem::nombre));
        Map<EstadoReabastecimiento, Long> conteo = items.stream()
                .collect(Collectors.groupingBy(ReabastecimientoItem::estado, Collectors.counting()));
        return new ReabastecimientoResponse(hoy, rotacion.dias(), empresa.plazoEntregaDiasDefecto(),
                empresa.diasSeguridadDefecto(), empresa.diasCoberturaDefecto(),
                conteo.getOrDefault(EstadoReabastecimiento.URGENTE, 0L),
                conteo.getOrDefault(EstadoReabastecimiento.PEDIR_YA, 0L),
                conteo.getOrDefault(EstadoReabastecimiento.PRONTO, 0L),
                conteo.getOrDefault(EstadoReabastecimiento.OK, 0L),
                conteo.getOrDefault(EstadoReabastecimiento.SIN_CONSUMO, 0L), List.copyOf(items));
    }

    /**
     * Cronograma de compras de los próximos meses, desde el mes de hoy: lo que el plan prevé pedir (con su costo
     * vigente, para estimar el valor) y los contratos activos que vencen. Parte del plan de toda la empresa (no es por
     * sede ni lleva traslados). Todo lo calcula Java; no compra nada.
     *
     * @param meses cuántos meses mostrar, de 1 a {@value #MESES_MAXIMOS}
     * @return un renglón por mes, aunque no tenga nada
     * @throws ParametroInvalidoException {@code MESES_INVALIDO} si {@code meses} no está entre 1 y {@value #MESES_MAXIMOS}
     */
    @Transactional(readOnly = true)
    public CronogramaResponse cronograma(int meses) {
        if (meses < 1 || meses > MESES_MAXIMOS) {
            throw new ParametroInvalidoException("MESES_INVALIDO",
                    "Los meses del cronograma van de 1 a " + MESES_MAXIMOS + ".");
        }
        LocalDate hoy = LocalDate.now(reloj);
        YearMonth primero = YearMonth.from(hoy);
        YearMonth ultimo = primero.plusMonths(meses - 1L);

        // lo que se prevé pedir: la fecha es el último día para pedir (hoy si ya hay que pedir)
        List<ReabastecimientoItem> previstas = plan(null).items().stream()
                .filter(i -> i.cantidadProximaCompra() != null && i.cantidadProximaCompra().signum() > 0)
                .filter(i -> !YearMonth.from(fechaDe(i, hoy)).isAfter(ultimo))
                .sorted(Comparator.comparing((ReabastecimientoItem i) -> fechaDe(i, hoy))
                        .thenComparing(ReabastecimientoItem::nombre))
                .toList();
        Map<Long, Producto> productos = previstas.isEmpty() ? Map.of()
                : productoRepository.findAllById(previstas.stream().map(ReabastecimientoItem::productoId).toList())
                        .stream().collect(Collectors.toMap(Producto::getId, Function.identity()));

        Map<YearMonth, List<CronogramaResponse.CompraPrevista>> comprasPorMes = new HashMap<>();
        for (ReabastecimientoItem i : previstas) {
            Producto p = productos.get(i.productoId());
            BigDecimal costo = p == null ? null : p.costoVigente();
            BigDecimal valor = costo == null ? null
                    : i.cantidadProximaCompra().multiply(costo).setScale(2, RoundingMode.HALF_UP);
            LocalDate fecha = fechaDe(i, hoy);
            comprasPorMes.computeIfAbsent(YearMonth.from(fecha), k -> new ArrayList<>())
                    .add(new CronogramaResponse.CompraPrevista(i.productoId(), i.codigo(), i.nombre(), i.unidad(),
                            i.estado(), fecha, i.cantidadProximaCompra(), costo, valor, i.bajoPedido()));
        }

        Map<YearMonth, List<CronogramaResponse.ContratoPorVencer>> contratosPorMes = new HashMap<>();
        contratoRepository.activosQueVencenEntre(hoy, ultimo.atEndOfMonth()).forEach(c ->
                contratosPorMes.computeIfAbsent(YearMonth.from(c.getVigenteHasta()), k -> new ArrayList<>())
                        .add(new CronogramaResponse.ContratoPorVencer(c.getId(), c.getNumero(),
                                c.getProveedor().getRazonSocial(), c.getVigenteHasta(),
                                ChronoUnit.DAYS.between(hoy, c.getVigenteHasta()))));

        List<CronogramaResponse.MesCronograma> filas = new ArrayList<>();
        for (YearMonth mes = primero; !mes.isAfter(ultimo); mes = mes.plusMonths(1)) {
            List<CronogramaResponse.CompraPrevista> compras = comprasPorMes.getOrDefault(mes, List.of());
            BigDecimal total = compras.stream().map(CronogramaResponse.CompraPrevista::valorEstimado)
                    .filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
            int sinCosto = (int) compras.stream().filter(c -> c.valorEstimado() == null).count();
            filas.add(new CronogramaResponse.MesCronograma(mes.toString(), List.copyOf(compras),
                    List.copyOf(contratosPorMes.getOrDefault(mes, List.of())), total, sinCosto));
        }
        return new CronogramaResponse(hoy, List.copyOf(filas));
    }

    /**
     * Fecha en que se prevé pedir un producto del plan.
     *
     * @param i   producto del plan
     * @param hoy día del cálculo
     * @return el último día para pedir, o hoy si el plan no trae fecha
     */
    private static LocalDate fechaDe(ReabastecimientoItem i, LocalDate hoy) {
        return i.pedirAntesDe() != null ? i.pedirAntesDe() : hoy;
    }

    /**
     * Crea una solicitud BORRADOR del usuario de la sesión con la cantidad sugerida de los productos elegidos.
     *
     * @param req fecha requerida y productos
     * @return solicitud en BORRADOR
     * @throws NegocioException si algún producto no tiene cantidad sugerida
     */
    @Transactional
    public SolicitudResponse crearBorrador(ReabastecimientoBorradorRequest req) {
        Set<Long> pedidos = new HashSet<>(req.productoIds());
        // por sede se compra solo lo que no se cubre trasladando desde otra sede
        List<ReabastecimientoItem> elegidos = plan(req.sedeId()).items().stream()
                .filter(i -> pedidos.contains(i.productoId()))
                .filter(i -> i.cantidadComprar() != null && i.cantidadComprar().signum() > 0)
                .toList();
        Set<Long> faltan = new HashSet<>(pedidos);
        elegidos.forEach(i -> faltan.remove(i.productoId()));
        if (!faltan.isEmpty()) {
            throw new NegocioException("PRODUCTO_SIN_SUGERENCIA",
                    "Estos productos no tienen cantidad para pedir (ya alcanzan o no tienen consumo): " + faltan);
        }
        Map<Long, Producto> productos = productoRepository.findAllById(pedidos).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        List<LineaSolicitudRequest> lineas = elegidos.stream()
                .map(i -> new LineaSolicitudRequest(i.productoId(),
                        productos.get(i.productoId()).getUnidadMedida().getId(), i.cantidadSugerida()))
                .toList();
        SolicitudResponse borrador = solicitudService.crear(new SolicitudRequest(MOTIVO_BORRADOR,
                req.fechaRequerida(), lineas));
        auditoriaService.exito(AccionAuditoria.REORDEN_GENERAR, EntidadAuditada.SOLICITUD_COMPRA, borrador.id(),
                borrador.consecutivo() + "; reabastecimiento" + (req.sedeId() == null ? "" : "; sede=" + req.sedeId()) + "; productos="
                        + elegidos.stream().map(ReabastecimientoItem::codigo).collect(Collectors.joining(",")));
        return borrador;
    }

    // ----------------------------------------------------------------- cálculo

    /**
     * Plazo, seguridad y cobertura que se aplican a un producto.
     *
     * @param plazo       días hábiles de entrega
     * @param plazoPropio {@code true} si el plazo es del producto
     * @param seguridad   días hábiles de colchón
     * @param cobertura   días de calendario que debe cubrir el pedido al llegar
     * @param bajoPedido  {@code true} si es CZ (poco valor y consumo irregular): se compra bajo pedido, sin proyectar
     */
    record Parametros(int plazo, boolean plazoPropio, int seguridad, int cobertura, boolean bajoPedido) {
    }

    /**
     * Días de seguridad según la clase ABC-XYZ (D48; los factores son constantes, no se editan): AY o BZ suben la
     * seguridad a 1,5 veces (hacia arriba), AZ al doble; cualquier otra clase, o sin clasificar, queda igual.
     *
     * @param defecto días de seguridad por defecto de la empresa
     * @param clase   clase vigente del producto, o {@code null}
     * @return días de seguridad que se aplican
     */
    static int seguridadPorClase(int defecto, ClaseAbcXyz clase) {
        if (clase == null || clase.abc() == null || clase.xyz() == null) {
            return defecto;
        }
        String c = clase.abc() + clase.xyz();
        if ("AZ".equals(c)) {
            return defecto * 2;
        }
        if ("AY".equals(c) || "BZ".equals(c)) {
            return (defecto * 3 + 1) / 2;   // techo de defecto × 1,5
        }
        return defecto;
    }

    /**
     * Indica si la clase obliga a comprar bajo pedido en vez de proyectar por consumo.
     *
     * @param clase clase vigente del producto, o {@code null}
     * @return {@code true} si es CZ: se compra bajo pedido en vez de proyectar por consumo
     */
    static boolean esBajoPedido(ClaseAbcXyz clase) {
        return clase != null && "C".equals(clase.abc()) && "Z".equals(clase.xyz());
    }

    /**
     * Promedio de lo que tardaron las entregas de un producto.
     *
     * @param promedio días hábiles promedio
     * @param entregas cuántas entregas
     */
    record Historial(BigDecimal promedio, int entregas) {
    }

    /**
     * Calcula el plan de un producto. Es estático y sin base de datos para poder probarlo con números a mano.
     *
     * @param r             rotación del producto (stock, mínimo y salidas del período)
     * @param stockMaximo   máximo del producto o {@code null}
     * @param porRecibir    lo que falta por llegar de órdenes
     * @param enSolicitudes lo pedido en solicitudes en curso
     * @param diasPeriodo   días del período de la rotación
     * @param prm           plazo, seguridad y cobertura
     * @param historial     plazo histórico o {@code null}
     * @param hoy           día del cálculo
     * @return plan del producto
     */
    static ReabastecimientoItem calcular(RotacionItem r, BigDecimal stockMaximo, BigDecimal porRecibir,
            BigDecimal enSolicitudes, int diasPeriodo, Parametros prm, Historial historial, LocalDate hoy) {
        BigDecimal stock = r.stock();
        BigDecimal minimo = r.stockMinimo() == null ? BigDecimal.ZERO : r.stockMinimo();
        BigDecimal consumo = r.salidas().divide(BigDecimal.valueOf(diasPeriodo), 6, RoundingMode.HALF_UP);
        boolean hayConsumo = consumo.signum() > 0;
        BigDecimal disponible = stock.add(porRecibir).add(enSolicitudes);

        LocalDate llegada = DiasHabiles.sumar(hoy, prm.plazo());
        long diasLlegada = DiasHabiles.calendario(hoy, llegada);
        long diasSeguridad = DiasHabiles.calendario(llegada, DiasHabiles.sumar(llegada, prm.seguridad()));

        // se multiplica antes de dividir para no arrastrar el redondeo del consumo diario
        BigDecimal puntoPedido = consumoEn(r.salidas(), diasLlegada + diasSeguridad, diasPeriodo).max(minimo)
                .setScale(ESCALA, RoundingMode.CEILING);
        BigDecimal objetivo = consumoEn(r.salidas(), diasLlegada + diasSeguridad + prm.cobertura(), diasPeriodo)
                .max(minimo);
        // lo que la sede puede ceder: el stock físico por encima de lo que ella misma necesita (nunca su mínimo)
        BigDecimal sobrante = stock.subtract(objetivo).max(BigDecimal.ZERO).setScale(0, RoundingMode.FLOOR)
                .setScale(ESCALA);
        if (stockMaximo != null) {
            // sin consumo (solo bajo el mínimo) se repone hasta el máximo, como la reorden por mínimo
            objetivo = hayConsumo ? objetivo.min(stockMaximo.max(puntoPedido)) : stockMaximo;
        }
        boolean bajoMinimo = stock.compareTo(minimo) < 0;
        // sin consumo no hay con qué proyectar: solo se repone si está bajo el mínimo; bajo pedido (CZ, D51 a) tampoco
        // se proyecta: solo se repone hasta el mínimo
        BigDecimal cantidad = prm.bajoPedido()
                ? (bajoMinimo ? minimo.subtract(disponible).max(BigDecimal.ZERO).setScale(0, RoundingMode.CEILING)
                        : BigDecimal.ZERO).setScale(ESCALA)
                : !hayConsumo && !bajoMinimo ? BigDecimal.ZERO.setScale(ESCALA)
                : objetivo.subtract(disponible).max(BigDecimal.ZERO).setScale(0, RoundingMode.CEILING).setScale(ESCALA);

        BigDecimal cobertura = null;
        LocalDate agotamiento = null;
        LocalDate pedirAntesDe = null;
        if (hayConsumo) {
            cobertura = stock.signum() <= 0 ? BigDecimal.ZERO.setScale(1)
                    : stock.divide(consumo, 1, RoundingMode.HALF_UP);
            agotamiento = hoy.plusDays(cobertura.longValue());
            BigDecimal margen = disponible.subtract(puntoPedido);
            pedirAntesDe = margen.signum() <= 0 ? hoy
                    : ultimoHabilHasta(hoy.plusDays(margen.divide(consumo, 0, RoundingMode.FLOOR).longValue()), hoy);
        }

        EstadoReabastecimiento estado;
        String motivo;
        if (prm.bajoPedido()) {
            if (cantidad.signum() > 0) {
                estado = EstadoReabastecimiento.PEDIR_YA;
                motivo = "Comprar bajo pedido (CZ): está bajo el mínimo.";
                pedirAntesDe = hoy;
            } else {
                estado = EstadoReabastecimiento.OK;
                motivo = "Comprar bajo pedido (CZ): se pide cuando haya un pedido del cliente.";
                pedirAntesDe = null;
            }
        } else if (hayConsumo && stock.add(porRecibir).compareTo(consumoEn(r.salidas(), diasLlegada, diasPeriodo)) < 0) {
            estado = EstadoReabastecimiento.URGENTE;
            motivo = "Se acaba hacia el " + texto(agotamiento, hoy) + " y un pedido hecho hoy llega el "
                    + texto(llegada, hoy) + " (" + prm.plazo() + " días hábiles).";
        } else if (disponible.compareTo(puntoPedido) <= 0 && (hayConsumo || bajoMinimo)) {
            estado = EstadoReabastecimiento.PEDIR_YA;
            motivo = bajoMinimo && !hayConsumo ? "Está bajo el stock mínimo."
                    : "Lo disponible ya no cubre el plazo de entrega más la seguridad: hay que pedir hoy.";
        } else if (!hayConsumo) {
            estado = EstadoReabastecimiento.SIN_CONSUMO;
            motivo = "Sin salidas en los últimos " + diasPeriodo + " días.";
        } else if (DiasHabiles.entre(hoy, pedirAntesDe) <= DIAS_PRONTO) {
            estado = EstadoReabastecimiento.PRONTO;
            motivo = "Hay que pedir a más tardar el " + texto(pedirAntesDe, hoy) + ".";
        } else {
            estado = EstadoReabastecimiento.OK;
            motivo = "Alcanza; pedir a más tardar el " + texto(pedirAntesDe, hoy) + ".";
        }

        // lo que se pediría el día en que lo disponible baje al punto de pedido (lo usa el cronograma de compras)
        BigDecimal proxima = cantidad.signum() > 0 ? cantidad
                : hayConsumo && !prm.bajoPedido()
                        ? objetivo.subtract(puntoPedido).max(BigDecimal.ZERO).setScale(0, RoundingMode.CEILING).setScale(ESCALA)
                        : BigDecimal.ZERO.setScale(ESCALA);

        return new ReabastecimientoItem(r.productoId(), r.codigo(), r.nombre(), r.categoria(), r.unidad(), stock,
                minimo, stockMaximo, porRecibir.setScale(ESCALA, RoundingMode.HALF_UP),
                enSolicitudes.setScale(ESCALA, RoundingMode.HALF_UP), consumo.setScale(ESCALA, RoundingMode.HALF_UP),
                cobertura, agotamiento, prm.plazo(), prm.plazoPropio(), prm.seguridad(),
                historial == null ? null : historial.promedio(), historial == null ? 0 : historial.entregas(),
                llegada, puntoPedido, pedirAntesDe, cantidad, estado, motivo, sobrante,
                BigDecimal.ZERO.setScale(ESCALA), null, null, cantidad, null, null, null, prm.bajoPedido(), proxima);
    }

    /**
     * @param fecha fecha del motivo
     * @param hoy   día del cálculo
     * @return "25 de noviembre", o "19 de enero de 2028" si es de otro año
     */
    private static String texto(LocalDate fecha, LocalDate hoy) {
        return fecha.format(fecha.getYear() == hoy.getYear() ? FECHA : FECHA_ANIO);
    }

    /**
     * Consumo esperado en un número de días al ritmo del período: {@code salidas × dias ÷ diasPeriodo}.
     *
     * @param salidas     salidas del período
     * @param dias        días a cubrir
     * @param diasPeriodo días del período
     * @return consumo esperado con {@value #ESCALA} decimales
     */
    private static BigDecimal consumoEn(BigDecimal salidas, long dias, int diasPeriodo) {
        return salidas.multiply(BigDecimal.valueOf(dias)).divide(BigDecimal.valueOf(diasPeriodo), ESCALA,
                RoundingMode.HALF_UP);
    }

    /**
     * La misma rotación con el mínimo de la sede: en la vista por sede el mínimo del producto (total de la empresa)
     * no aplica; aplica el de la sede, o ninguno.
     *
     * @param r      rotación del producto en la sede
     * @param minimo mínimo propio de la sede (0 si no tiene)
     * @return copia con ese mínimo
     */
    private static RotacionItem conMinimo(RotacionItem r, BigDecimal minimo) {
        return new RotacionItem(r.productoId(), r.codigo(), r.nombre(), r.categoria(), r.unidad(), r.stock(),
                minimo, r.salidas(), r.comprado(), r.consumoDiario(), r.diasCobertura(),
                r.fechaEstimadaAgotamiento(), r.ultimaSalida(), r.diasSinSalida(), r.valorStock(), r.clase(),
                r.porAgotarse());
    }

    /**
     * Último día hábil en o antes de {@code fecha}, sin bajar de {@code hoy} (los pedidos se hacen en días hábiles).
     *
     * @param fecha fecha límite calculada
     * @param hoy   día del cálculo
     * @return la fecha si es hábil; si no, el día hábil anterior (o hoy)
     */
    private static LocalDate ultimoHabilHasta(LocalDate fecha, LocalDate hoy) {
        LocalDate f = fecha;
        while (f.isAfter(hoy) && !DiasHabiles.esHabil(f)) {
            f = f.minusDays(1);
        }
        return f;
    }

    /**
     * Promedio de días hábiles entre la emisión de la orden y su primera recepción, por producto, en el último año.
     *
     * @param ids productos
     * @param hoy día del cálculo
     * @return historial por producto (solo los que tienen entregas)
     */
    private Map<Long, Historial> historial(List<Long> ids, LocalDate hoy) {
        Map<Long, List<Integer>> dias = new HashMap<>();
        for (EntregaHistorica e : reordenRepository.entregasHistoricas(ids, hoy.minusDays(DIAS_HISTORIAL).atStartOfDay())) {
            dias.computeIfAbsent(e.productoId(), k -> new ArrayList<>())
                    .add(DiasHabiles.entre(e.pedidoEn().toLocalDate(), e.recibidoEn().toLocalDate()));
        }
        Map<Long, Historial> resultado = new HashMap<>();
        dias.forEach((id, lista) -> resultado.put(id, new Historial(BigDecimal.valueOf(
                lista.stream().mapToInt(Integer::intValue).sum()).divide(BigDecimal.valueOf(lista.size()), 1,
                        RoundingMode.HALF_UP), lista.size())));
        return resultado;
    }
}
