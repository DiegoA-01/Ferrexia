package com.proyecto.supply_core.inventario.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.util.Ordenamiento;
import com.proyecto.supply_core.inventario.dto.MovimientoFiltro;
import com.proyecto.supply_core.inventario.dto.MovimientoLoteRequest;
import com.proyecto.supply_core.inventario.dto.MovimientoLoteResponse;
import com.proyecto.supply_core.inventario.dto.MovimientoRequest;
import com.proyecto.supply_core.inventario.dto.MovimientoResponse;
import com.proyecto.supply_core.inventario.dto.RegistroMovimientoResponse;
import com.proyecto.supply_core.inventario.dto.StockResponse;
import com.proyecto.supply_core.inventario.entity.Bodega;
import com.proyecto.supply_core.inventario.entity.MovimientoInventario;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.entity.StockProductoBodega;
import com.proyecto.supply_core.inventario.enums.TipoMovimiento;
import com.proyecto.supply_core.inventario.repository.BodegaRepository;
import com.proyecto.supply_core.inventario.repository.MovimientoInventarioRepository;
import com.proyecto.supply_core.inventario.repository.MovimientoSpecs;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.security.context.Roles;
import com.proyecto.supply_core.security.context.SesionActual;

/**
 * ÚNICO punto del sistema que modifica el stock (UC-03 y regla que no se negocia).
 * <p>Cada cambio: valida producto y bodegas activos → bloquea la(s) fila(s) de stock
 * ({@code SELECT ... FOR UPDATE}) → verifica que no quede negativo → actualiza → registra el
 * movimiento con el saldo resultante. Todo en una transacción: si algo falla no cambia nada.</p>
 * <p>Las entradas por compra y devoluciones al proveedor solo llegan desde la recepción
 * ({@link #registrarEntradaCompra}, {@link #registrarDevolucionProveedor}).</p>
 */
@Service
public class MovimientoInventarioService {

    private static final Logger log = LoggerFactory.getLogger(MovimientoInventarioService.class);
    /** Escala de las cantidades ({@code DECIMAL(18,4)}). */
    private static final int ESCALA = 4;
    /** Campos por los que se puede ordenar el kardex. */
    private static final Set<String> CAMPOS_ORDENABLES = Set.of("creadoEn", "cantidad");

    private final StockProductoBodegaRepository stockRepository;
    private final MovimientoInventarioRepository movimientoRepository;
    private final ProductoRepository productoRepository;
    private final BodegaRepository bodegaRepository;
    private final AuditoriaService auditoriaService;
    private final NotificacionService notificacionService;
    /** Aviso por sede; {@code null} en las pruebas que no lo necesitan. */
    private final AlertaSedeService alertaSedeService;
    /** Faltantes de ventas sin existencia (spec 030); {@code null} en las pruebas que no los usan. */
    private com.proyecto.supply_core.inventario.repository.FaltanteVentaRepository faltanteRepository;

    /**
     * @param faltanteRepository faltantes de ventas sin existencia (spec 030)
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setFaltanteRepository(com.proyecto.supply_core.inventario.repository.FaltanteVentaRepository faltanteRepository) {
        this.faltanteRepository = faltanteRepository;
    }

    /**
     * @param stockRepository      existencias por bodega
     * @param movimientoRepository kardex
     * @param productoRepository   acceso a productos
     * @param bodegaRepository     acceso a bodegas
     * @param auditoriaService     registro de ajustes
     * @param notificacionService  aviso a compradores de stock bajo mínimo
     */
    public MovimientoInventarioService(StockProductoBodegaRepository stockRepository,
            MovimientoInventarioRepository movimientoRepository, ProductoRepository productoRepository,
            BodegaRepository bodegaRepository, AuditoriaService auditoriaService,
            NotificacionService notificacionService) {
        this(stockRepository, movimientoRepository, productoRepository, bodegaRepository, auditoriaService,
                notificacionService, null);
    }

    /**
     * @param stockRepository      existencias por bodega
     * @param movimientoRepository kardex
     * @param productoRepository   acceso a productos
     * @param bodegaRepository     acceso a bodegas
     * @param auditoriaService     registro de ajustes
     * @param notificacionService  aviso a compradores de stock bajo mínimo
     * @param alertaSedeService    aviso cuando una sede se queda corta
     */
    @org.springframework.beans.factory.annotation.Autowired
    public MovimientoInventarioService(StockProductoBodegaRepository stockRepository,
            MovimientoInventarioRepository movimientoRepository, ProductoRepository productoRepository,
            BodegaRepository bodegaRepository, AuditoriaService auditoriaService,
            NotificacionService notificacionService, AlertaSedeService alertaSedeService) {
        this.alertaSedeService = alertaSedeService;
        this.stockRepository = stockRepository;
        this.movimientoRepository = movimientoRepository;
        this.productoRepository = productoRepository;
        this.bodegaRepository = bodegaRepository;
        this.auditoriaService = auditoriaService;
        this.notificacionService = notificacionService;
    }

    /**
     * Registra un movimiento manual del almacenista (el request ya validó las reglas por tipo).
     *
     * @param req salida, ajuste o traslado
     * @return movimiento, stock total del producto y alerta de mínimo
     * @throws NoEncontradoException si el producto o una bodega no existen
     * @throws NegocioException      si están inactivos o el stock no alcanza
     */
    @Transactional
    public RegistroMovimientoResponse registrar(MovimientoRequest req) {
        if (!req.tipo().esManual()) { // respaldo si alguien llama al Service sin @Valid
            throw new NegocioException("TIPO_NO_MANUAL", req.tipo() + " solo se registra desde la recepción");
        }
        return aplicar(req.tipo(), req.productoId(), req.bodegaOrigenId(), req.bodegaDestinoId(), req.cantidad(),
                req.motivo(), null, null);
    }

    /**
     * Anexa varios productos a una bodega (spec 062): un traslado o una existencia inicial por línea, todo en una sola
     * transacción (si una línea falla no cambia nada). Las líneas se aplican en orden de producto para que dos lotes
     * cruzados no se bloqueen entre sí; cada línea pasa por el mismo núcleo que un movimiento individual.
     *
     * @param req lote validado
     * @return un movimiento por línea
     * @throws ParametroInvalidoException (400) {@code TIPO_NO_PERMITIDO_EN_LOTE}, {@code ORIGEN_IGUAL_DESTINO},
     *                               {@code ORIGEN_OBLIGATORIO}, {@code MOTIVO_OBLIGATORIO}, {@code PRODUCTO_REPETIDO}
     * @throws NegocioException      (409) {@code CANTIDAD_INVALIDA},
     *                               producto o bodega inactivos o {@code STOCK_INSUFICIENTE}
     * @throws NoEncontradoException si un producto o una bodega no existen (o son de otra empresa)
     */
    @Transactional
    public MovimientoLoteResponse registrarLote(MovimientoLoteRequest req) {
        TipoMovimiento tipo = req.tipo();
        if (tipo != TipoMovimiento.TRASLADO && tipo != TipoMovimiento.AJUSTE_POSITIVO) {
            throw new ParametroInvalidoException("TIPO_NO_PERMITIDO_EN_LOTE", "Un lote solo admite TRASLADO o AJUSTE_POSITIVO");
        }
        Long origenId = null;
        if (tipo == TipoMovimiento.TRASLADO) {
            origenId = req.bodegaOrigenId();
            if (origenId == null) {
                throw new ParametroInvalidoException("ORIGEN_OBLIGATORIO", "El traslado exige la bodega de origen");
            }
            if (origenId.equals(req.bodegaDestinoId())) {
                throw new ParametroInvalidoException("ORIGEN_IGUAL_DESTINO", "El origen y el destino deben ser distintos");
            }
        } else if (req.motivo() == null || req.motivo().isBlank()) {
            throw new ParametroInvalidoException("MOTIVO_OBLIGATORIO", "La existencia inicial exige motivo");
        }
        if (req.lineas() == null || req.lineas().isEmpty()) {
            throw new ParametroInvalidoException("LOTE_VACIO", "El lote no tiene productos");
        }
        Set<Long> vistos = new java.util.HashSet<>();
        Set<Long> repetidos = new java.util.TreeSet<>();
        for (MovimientoLoteRequest.Linea l : req.lineas()) {
            if (!vistos.add(l.productoId())) {
                repetidos.add(l.productoId());
            }
        }
        if (!repetidos.isEmpty()) {
            throw new ParametroInvalidoException("PRODUCTO_REPETIDO", "Productos repetidos en el lote (ids): " + repetidos);
        }
        List<MovimientoLoteRequest.Linea> ordenadas = req.lineas().stream()
                .sorted(java.util.Comparator.comparing(MovimientoLoteRequest.Linea::productoId)).toList();
        List<RegistroMovimientoResponse> resultado = new java.util.ArrayList<>();
        for (MovimientoLoteRequest.Linea l : ordenadas) {
            resultado.add(aplicar(tipo, l.productoId(), origenId, req.bodegaDestinoId(), l.cantidad(), req.motivo(),
                    "LOTE", null));
        }
        auditoriaService.exito(AccionAuditoria.INVENTARIO_LOTE, EntidadAuditada.MOVIMIENTO_INVENTARIO,
                resultado.get(0).movimiento().id(), "tipo=" + tipo + "; origen=" + origenId + "; destino="
                        + req.bodegaDestinoId() + "; lineas=" + resultado.size() + "; motivo="
                        + (req.motivo() == null || req.motivo().isBlank() ? "" : req.motivo().trim()));
        return new MovimientoLoteResponse(resultado.size(), resultado);
    }

    /**
     * Entrada por recepción de una orden de compra (la llama {@code RecepcionService}).
     * Es el único camino por el que una compra aumenta el stock.
     *
     * @param productoId     producto recibido
     * @param bodegaId       bodega donde se recibe
     * @param cantidad       cantidad aceptada (> 0)
     * @param referenciaTipo documento de origen (p. ej. {@code RECEPCION})
     * @param referenciaId   id del documento de origen
     * @return movimiento registrado
     */
    @Transactional
    public RegistroMovimientoResponse registrarEntradaCompra(Long productoId, Long bodegaId, BigDecimal cantidad,
            String referenciaTipo, Long referenciaId) {
        return registrarEntradaCompra(productoId, bodegaId, cantidad, null, referenciaTipo, referenciaId);
    }

    /**
     * Entrada por recepción con el costo de la compra, que queda en el movimiento (spec 008).
     *
     * @param productoId     producto recibido
     * @param bodegaId       bodega donde se recibe
     * @param cantidad       cantidad aceptada (> 0)
     * @param costoCompra    costo unitario de la compra ({@code null} = el promedio vigente)
     * @param referenciaTipo documento de origen (p. ej. {@code RECEPCION})
     * @param referenciaId   id del documento de origen
     * @return movimiento registrado
     */
    @Transactional
    public RegistroMovimientoResponse registrarEntradaCompra(Long productoId, Long bodegaId, BigDecimal cantidad,
            BigDecimal costoCompra, String referenciaTipo, Long referenciaId) {
        return aplicar(TipoMovimiento.ENTRADA_COMPRA, productoId, null, bodegaId, cantidad, null,
                referenciaTipo, referenciaId, costoCompra);
    }

    /**
     * Salida por devolución al proveedor de mercancía que ya había entrado al stock. Lo rechazado en la
     * recepción nunca entró, así que no pasa por aquí.
     *
     * @param productoId     producto devuelto
     * @param bodegaId       bodega de la que sale
     * @param cantidad       cantidad devuelta (> 0)
     * @param motivo         motivo obligatorio
     * @param referenciaTipo documento de origen
     * @param referenciaId   id del documento de origen
     * @return movimiento registrado
     */
    @Transactional
    public RegistroMovimientoResponse registrarDevolucionProveedor(Long productoId, Long bodegaId, BigDecimal cantidad,
            String motivo, String referenciaTipo, Long referenciaId) {
        if (motivo == null || motivo.isBlank()) {
            throw new NegocioException("MOTIVO_OBLIGATORIO", "La devolución al proveedor exige motivo");
        }
        return aplicar(TipoMovimiento.DEVOLUCION_PROVEEDOR, productoId, bodegaId, null, cantidad, motivo,
                referenciaTipo, referenciaId);
    }

    /**
     * Salida por un despacho confirmado (venta o entrega). Solo la llama {@code DespachoService}.
     *
     * @param productoId     producto despachado
     * @param bodegaId       bodega de la que sale
     * @param cantidad       cantidad en la unidad del producto (> 0)
     * @param referenciaTipo documento de origen ({@code DESPACHO})
     * @param referenciaId   id del despacho
     * @return movimiento registrado
     * @throws NegocioException si el stock no alcanza (STOCK_INSUFICIENTE)
     */
    @Transactional
    public RegistroMovimientoResponse registrarSalidaVenta(Long productoId, Long bodegaId, BigDecimal cantidad,
            String referenciaTipo, Long referenciaId) {
        return aplicar(TipoMovimiento.SALIDA_VENTA, productoId, bodegaId, null, cantidad, null,
                referenciaTipo, referenciaId);
    }

    /**
     * Salida de una venta sin existencia (spec 030, D13): sale lo que haya en la bodega y la diferencia queda como
     * faltante pendiente, que se descuenta cuando entre mercancía. El stock nunca queda negativo. Avisa a compras y
     * bodega.
     *
     * @param productoId producto
     * @param bodegaId   bodega de la caja
     * @param cantidad   cantidad vendida en la unidad del producto (> 0)
     * @param ventaId    venta
     * @param motivo     por qué se vendió sin existencia
     * @return lo que quedó como faltante (0 si la existencia alcanzó)
     */
    @Transactional
    public BigDecimal registrarSalidaVentaConFaltante(Long productoId, Long bodegaId, BigDecimal cantidad, Long ventaId,
            String motivo) {
        BigDecimal pedida = cantidad.setScale(ESCALA, RoundingMode.HALF_UP);
        Producto producto = productoActivo(productoId);
        Bodega bodega = bodegaActiva(bodegaId);
        BigDecimal disponible = bloquear(producto, bodega).getCantidad().max(BigDecimal.ZERO);
        BigDecimal sale = disponible.min(pedida);
        if (sale.signum() > 0) {
            aplicar(TipoMovimiento.SALIDA_VENTA, productoId, bodegaId, null, sale, null, "VENTA", ventaId);
        }
        BigDecimal falta = pedida.subtract(sale);
        if (falta.signum() > 0) {
            com.proyecto.supply_core.inventario.entity.FaltanteVenta f = new com.proyecto.supply_core.inventario.entity.FaltanteVenta();
            f.setVentaId(ventaId);
            f.setProductoId(productoId);
            f.setBodegaId(bodegaId);
            f.setUsuarioId(SesionActual.usuario().id());
            f.setCantidad(falta);
            f.setPendiente(falta);
            f.setMotivo(motivo.trim());
            faltanteRepository.save(f);
            String texto = "Se vendió " + falta.toPlainString() + " de " + producto.getCodigo() + " - " + producto.getNombre()
                    + " sin existencia en " + bodega.getNombre() + " (" + f.getMotivo()
                    + "). Queda pendiente hasta que entre la mercancía.";
            notificacionService.notificarRol(Roles.ADMIN_COMPRAS, EventoNotificacion.VENTA_SIN_EXISTENCIA, texto);
            notificacionService.notificarRol(Roles.ALMACENISTA, EventoNotificacion.VENTA_SIN_EXISTENCIA, texto);
        }
        return falta;
    }

    /**
     * Anula los faltantes pendientes de una venta que se anula (spec 030): lo que nunca salió del stock no vuelve.
     *
     * @param ventaId venta
     * @return lo que estaba pendiente, por producto
     */
    @Transactional
    public java.util.Map<Long, BigDecimal> anularFaltantes(Long ventaId) {
        java.util.Map<Long, BigDecimal> anulado = new java.util.TreeMap<>();
        if (faltanteRepository == null) {
            return anulado;
        }
        for (com.proyecto.supply_core.inventario.entity.FaltanteVenta f : faltanteRepository.deVentaBloqueados(ventaId)) {
            if (f.getEstado() == com.proyecto.supply_core.inventario.entity.FaltanteVenta.Estado.PENDIENTE) {
                anulado.merge(f.getProductoId(), f.getPendiente(), BigDecimal::add);
                f.setPendiente(BigDecimal.ZERO);
                f.setEstado(com.proyecto.supply_core.inventario.entity.FaltanteVenta.Estado.ANULADA);
            }
        }
        return anulado;
    }

    /**
     * Lo devuelto de un producto descuenta primero el faltante pendiente de esa venta (spec 030): esa parte nunca salió
     * del stock, así que no vuelve a entrar.
     *
     * @param ventaId    venta
     * @param productoId producto devuelto
     * @param cantidad   cantidad devuelta en la unidad del producto
     * @return lo que se descontó del faltante (el resto sí entra al stock)
     */
    @Transactional
    public BigDecimal descontarFaltanteDevuelto(Long ventaId, Long productoId, BigDecimal cantidad) {
        BigDecimal resto = cantidad.setScale(ESCALA, RoundingMode.HALF_UP);
        BigDecimal descontado = BigDecimal.ZERO.setScale(ESCALA);
        if (faltanteRepository == null) {
            return descontado;
        }
        for (com.proyecto.supply_core.inventario.entity.FaltanteVenta f : faltanteRepository.deVentaBloqueados(ventaId)) {
            if (resto.signum() <= 0) {
                break;
            }
            if (!f.getProductoId().equals(productoId)
                    || f.getEstado() != com.proyecto.supply_core.inventario.entity.FaltanteVenta.Estado.PENDIENTE) {
                continue;
            }
            BigDecimal q = resto.min(f.getPendiente());
            f.setPendiente(f.getPendiente().subtract(q));
            if (f.getPendiente().signum() == 0) {
                f.setEstado(com.proyecto.supply_core.inventario.entity.FaltanteVenta.Estado.ANULADA);
            }
            resto = resto.subtract(q);
            descontado = descontado.add(q);
        }
        return descontado;
    }

    /**
     * Entrada que devuelve al stock lo de un despacho anulado. Solo la llama {@code DespachoService}.
     *
     * @param productoId     producto
     * @param bodegaId       bodega a la que vuelve
     * @param cantidad       cantidad en la unidad del producto (> 0)
     * @param motivo         motivo de la anulación (obligatorio)
     * @param referenciaTipo documento de origen ({@code DESPACHO})
     * @param referenciaId   id del despacho
     * @return movimiento registrado
     */
    @Transactional
    public RegistroMovimientoResponse registrarAnulacionDespacho(Long productoId, Long bodegaId, BigDecimal cantidad,
            String motivo, String referenciaTipo, Long referenciaId) {
        if (motivo == null || motivo.isBlank()) {
            throw new NegocioException("MOTIVO_OBLIGATORIO", "La anulación de un despacho exige motivo");
        }
        return aplicar(TipoMovimiento.ANULACION_DESPACHO, productoId, null, bodegaId, cantidad, motivo,
                referenciaTipo, referenciaId);
    }

    /**
     * Entrada que devuelve al stock lo de una venta anulada en su turno (spec 006). Solo la llama la anulación.
     *
     * @param productoId producto
     * @param bodegaId   bodega de la caja
     * @param cantidad   cantidad en la unidad del producto (> 0)
     * @param motivo     motivo de la anulación
     * @param ventaId    venta anulada
     * @return movimiento registrado
     */
    @Transactional
    public RegistroMovimientoResponse registrarAnulacionVenta(Long productoId, Long bodegaId, BigDecimal cantidad,
            String motivo, Long ventaId) {
        if (esServicio(productoId)) {
            return null; // spec 032: un servicio (el envío) nunca salió del stock
        }
        return aplicar(TipoMovimiento.ANULACION_VENTA, productoId, null, bodegaId, cantidad, motivo, "VENTA", ventaId);
    }

    /**
     * Entrada por la mercancía que devuelve un cliente (spec 006). Solo la llama la devolución.
     *
     * @param productoId   producto
     * @param bodegaId     bodega de venta (buen estado) o de averías (dañado)
     * @param cantidad     cantidad en la unidad del producto (> 0)
     * @param motivo       motivo de la devolución
     * @param devolucionId devolución
     * @return movimiento registrado
     */
    @Transactional
    public RegistroMovimientoResponse registrarDevolucionCliente(Long productoId, Long bodegaId, BigDecimal cantidad,
            String motivo, Long devolucionId) {
        if (esServicio(productoId)) {
            return null; // spec 032: un servicio no vuelve al stock
        }
        return aplicar(TipoMovimiento.DEVOLUCION_CLIENTE, productoId, null, bodegaId, cantidad, motivo, "DEVOLUCION_VENTA",
                devolucionId);
    }

    /**
     * Salida de la empresa origen al enviar un traslado a otra empresa del grupo (spec 035). Valida stock: nunca queda
     * negativo.
     *
     * @param productoId producto de la empresa origen
     * @param bodegaId   bodega de la que sale
     * @param cantidad   cantidad en la unidad del producto (> 0)
     * @param costo      costo unitario con que sale (el vigente del producto)
     * @param trasladoId traslado que la origina
     * @return movimiento registrado
     * @throws NegocioException si el stock no alcanza (STOCK_INSUFICIENTE)
     */
    @Transactional
    public RegistroMovimientoResponse registrarSalidaTrasladoGrupo(Long productoId, Long bodegaId, BigDecimal cantidad,
            BigDecimal costo, Long trasladoId) {
        return aplicar(TipoMovimiento.SALIDA_TRASLADO_GRUPO, productoId, bodegaId, null, cantidad, null,
                "TRASLADO_GRUPO", trasladoId, costo);
    }

    /**
     * Entrada por un traslado de otra empresa del grupo, o por la anulación de uno propio (devuelve el stock a la
     * origen). Quien llama actualiza antes el costo promedio con {@code CostoPromedioService}.
     *
     * @param productoId producto de la empresa que recibe
     * @param bodegaId   bodega a la que entra
     * @param cantidad   cantidad en la unidad del producto (> 0)
     * @param costo      costo unitario con que salió de la origen
     * @param motivo     motivo (la anulación lo explica) o {@code null}
     * @param trasladoId traslado que la origina
     * @return movimiento registrado
     */
    @Transactional
    public RegistroMovimientoResponse registrarEntradaTrasladoGrupo(Long productoId, Long bodegaId, BigDecimal cantidad,
            BigDecimal costo, String motivo, Long trasladoId) {
        return aplicar(TipoMovimiento.ENTRADA_TRASLADO_GRUPO, productoId, null, bodegaId, cantidad, motivo,
                "TRASLADO_GRUPO", trasladoId, costo);
    }

    /**
     * Kardex con filtros, más recientes primero.
     *
     * @param filtro   filtros validados
     * @param pageable página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de movimientos
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<MovimientoResponse> buscar(MovimientoFiltro filtro, Pageable pageable) {
        return PageResponse.of(movimientoRepository.findAll(MovimientoSpecs.conFiltro(filtro),
                Ordenamiento.validar(pageable, CAMPOS_ORDENABLES)), MovimientoResponse::of);
    }

    /**
     * Existencias por producto y bodega.
     *
     * @param productoId filtro opcional
     * @param bodegaId   filtro opcional
     * @return filas de stock
     */
    @Transactional(readOnly = true)
    public List<StockResponse> existencias(Long productoId, Long bodegaId) {
        return stockRepository.buscar(productoId, bodegaId).stream().map(StockResponse::of).toList();
    }

    // ----------------------------------------------------------------- núcleo

    /**
     * Aplica un movimiento de cualquier tipo de forma atómica y segura ante concurrencia.
     *
     * @param tipo           tipo de movimiento
     * @param productoId     producto
     * @param origenId       bodega de origen ({@code null} si el tipo no la usa)
     * @param destinoId      bodega de destino ({@code null} si el tipo no la usa)
     * @param cantidadBruta  cantidad recibida
     * @param motivo         motivo (puede ser {@code null})
     * @param referenciaTipo documento de origen o {@code null}
     * @param referenciaId   id del documento de origen o {@code null}
     * @return movimiento, total del producto y alerta
     * @throws NoEncontradoException si producto o bodega no existen
     * @throws NegocioException      si están inactivos, la cantidad no es positiva o el stock no alcanza
     */
    private RegistroMovimientoResponse aplicar(TipoMovimiento tipo, Long productoId, Long origenId, Long destinoId,
            BigDecimal cantidadBruta, String motivo, String referenciaTipo, Long referenciaId) {
        return aplicar(tipo, productoId, origenId, destinoId, cantidadBruta, motivo, referenciaTipo, referenciaId, null);
    }

    /**
     * Igual que la otra versión, con el costo unitario del movimiento.
     *
     * @param tipo           tipo de movimiento
     * @param productoId     producto
     * @param origenId       bodega de origen o {@code null}
     * @param destinoId      bodega de destino o {@code null}
     * @param cantidadBruta  cantidad (> 0)
     * @param motivo         motivo o {@code null}
     * @param referenciaTipo documento de origen o {@code null}
     * @param referenciaId   id del documento de origen o {@code null}
     * @param costo          costo unitario ({@code null} = el costo vigente del producto)
     * @return movimiento, total del producto y alerta
     */
    private RegistroMovimientoResponse aplicar(TipoMovimiento tipo, Long productoId, Long origenId, Long destinoId,
            BigDecimal cantidadBruta, String motivo, String referenciaTipo, Long referenciaId, BigDecimal costo) {
        BigDecimal cantidad = cantidadBruta.setScale(ESCALA, RoundingMode.HALF_UP);
        if (cantidad.signum() <= 0) {
            throw new NegocioException("CANTIDAD_INVALIDA", "La cantidad debe ser mayor que cero");
        }
        Producto producto = productoActivo(productoId);
        Bodega origen = tipo.usaOrigen() ? bodegaActiva(origenId) : null;
        Bodega destino = tipo.usaDestino() ? bodegaActiva(destinoId) : null;

        // Bloqueo en orden de id de bodega: dos traslados cruzados (A→B y B→A) no se bloquean mutuamente
        StockProductoBodega stockOrigen = null;
        StockProductoBodega stockDestino = null;
        if (origen != null && destino != null && destino.getId() < origen.getId()) {
            stockDestino = bloquear(producto, destino);
            stockOrigen = bloquear(producto, origen);
        } else {
            stockOrigen = origen == null ? null : bloquear(producto, origen);
            stockDestino = destino == null ? null : bloquear(producto, destino);
        }

        if (stockOrigen != null) {
            BigDecimal saldo = stockOrigen.getCantidad().subtract(cantidad);
            if (saldo.signum() < 0) {
                throw new NegocioException("STOCK_INSUFICIENTE", "Stock insuficiente de " + producto.getCodigo()
                        + " en " + origen.getNombre() + ": disponible " + stockOrigen.getCantidad().toPlainString()
                        + ", solicitado " + cantidad.toPlainString());
            }
            stockOrigen.setCantidad(saldo);
        }
        if (stockDestino != null) {
            stockDestino.setCantidad(stockDestino.getCantidad().add(cantidad));
        }

        MovimientoInventario m = new MovimientoInventario();
        m.setProducto(producto);
        m.setBodegaOrigen(origen);
        m.setBodegaDestino(destino);
        m.setUsuarioId(SesionActual.usuario().id());
        m.setTipo(tipo);
        m.setCantidad(cantidad);
        m.setStockResultante(stockOrigen != null ? stockOrigen.getCantidad() : stockDestino.getCantidad());
        m.setStockResultanteDestino(tipo == TipoMovimiento.TRASLADO ? stockDestino.getCantidad() : null);
        m.setMotivo(motivo == null || motivo.isBlank() ? null : motivo.trim());
        m.setReferenciaTipo(referenciaTipo);
        m.setReferenciaId(referenciaId);
        m.setCostoUnitario(costo != null ? costo : producto.costoVigente());
        MovimientoInventario guardado = movimientoRepository.save(m);

        if (tipo == TipoMovimiento.AJUSTE_POSITIVO || tipo == TipoMovimiento.AJUSTE_NEGATIVO) {
            auditoriaService.exito(AccionAuditoria.INVENTARIO_AJUSTE, EntidadAuditada.MOVIMIENTO_INVENTARIO,
                    guardado.getId(), tipo + " " + cantidad.toPlainString() + " de " + producto.getCodigo()
                            + "; motivo=" + guardado.getMotivo());
        }

        if (alertaSedeService != null && origen != null) {
            alertaSedeService.revisar(producto, origen, destino, cantidad);
        }
        // spec 030 (D13): lo que entra a una bodega descuenta primero los faltantes pendientes de ventas sin existencia
        if (destino != null && faltanteRepository != null) {
            regularizar(producto, destino);
        }
        BigDecimal total = stockRepository.totalDeProducto(producto.getId());
        boolean bajoMinimo = total.compareTo(producto.getStockMinimo()) < 0;
        if (bajoMinimo) {
            log.warn("Producto {} bajo stock mínimo: total {} < mínimo {}", producto.getCodigo(),
                    total.toPlainString(), producto.getStockMinimo().toPlainString());
            if (cruzoMinimo(tipo, cantidad, total, producto.getStockMinimo())) {
                notificacionService.notificarRol(Roles.COMPRADOR, EventoNotificacion.STOCK_BAJO_MINIMO,
                        "El producto " + producto.getCodigo() + " - " + producto.getNombre()
                                + " quedó bajo el stock mínimo: total " + total.toPlainString() + " < mínimo "
                                + producto.getStockMinimo().toPlainString());
            }
        }
        // spec 026 (D17): superar el máximo no bloquea; se avisa a compras al cruzarlo
        if (cruzoMaximo(tipo, cantidad, total, producto.getStockMaximo())) {
            log.info("Producto {} sobre el stock máximo: total {} > máximo {}", producto.getCodigo(),
                    total.toPlainString(), producto.getStockMaximo().toPlainString());
            notificacionService.notificarRol(Roles.COMPRADOR, EventoNotificacion.STOCK_SOBRE_MAXIMO,
                    "El producto " + producto.getCodigo() + " - " + producto.getNombre()
                            + " quedó sobre el stock máximo: total " + total.toPlainString() + " > máximo "
                            + producto.getStockMaximo().toPlainString());
        }
        return new RegistroMovimientoResponse(MovimientoResponse.of(guardado), total, bajoMinimo);
    }

    /**
     * @param productoId producto
     * @return {@code true} si es un servicio (no mueve stock, spec 032)
     */
    private boolean esServicio(Long productoId) {
        return productoRepository.findById(productoId).map(Producto::isEsServicio).orElse(false);
    }

    /**
     * Descuenta los faltantes pendientes del producto en la bodega, del más viejo al más nuevo, hasta donde alcance el
     * stock (spec 030). Cada descuento es una {@code SALIDA_VENTA} que apunta a su venta, con la fila de stock
     * bloqueada: nunca queda negativo.
     *
     * @param producto producto que entró
     * @param bodega   bodega a la que entró
     */
    private void regularizar(Producto producto, Bodega bodega) {
        for (com.proyecto.supply_core.inventario.entity.FaltanteVenta f
                : faltanteRepository.pendientesBloqueados(producto.getId(), bodega.getId())) {
            BigDecimal disponible = bloquear(producto, bodega).getCantidad();
            if (disponible.signum() <= 0) {
                return;
            }
            BigDecimal q = disponible.min(f.getPendiente());
            aplicar(TipoMovimiento.SALIDA_VENTA, producto.getId(), bodega.getId(), null, q,
                    "Regulariza una venta sin existencia", "VENTA", f.getVentaId());
            f.setPendiente(f.getPendiente().subtract(q));
            if (f.getPendiente().signum() == 0) {
                f.setEstado(com.proyecto.supply_core.inventario.entity.FaltanteVenta.Estado.REGULARIZADA);
                f.setRegularizadaEn(java.time.LocalDateTime.now());
            }
        }
    }

    /**
     * Indica si este movimiento hizo que el total pasara de "en o sobre el mínimo" a "bajo el mínimo".
     * Así se avisa una sola vez al cruzar el umbral y no en cada salida posterior.
     *
     * @param tipo       tipo de movimiento
     * @param cantidad   cantidad movida
     * @param totalAhora total del producto después del movimiento
     * @param minimo     stock mínimo del producto
     * @return {@code true} si antes del movimiento no estaba bajo el mínimo
     */
    static boolean cruzoMinimo(TipoMovimiento tipo, BigDecimal cantidad, BigDecimal totalAhora, BigDecimal minimo) {
        BigDecimal totalAntes = totalAhora;
        if (tipo.usaOrigen() && !tipo.usaDestino()) {
            totalAntes = totalAhora.add(cantidad);
        } else if (tipo.usaDestino() && !tipo.usaOrigen()) {
            totalAntes = totalAhora.subtract(cantidad);
        }
        return totalAhora.compareTo(minimo) < 0 && totalAntes.compareTo(minimo) >= 0;
    }

    /**
     * Indica si una entrada hizo que el total pasara de "en o bajo el máximo" a "sobre el máximo" (spec 026, D17). Así
     * se avisa una sola vez al cruzar el umbral y no en cada entrada posterior.
     *
     * @param tipo       tipo de movimiento
     * @param cantidad   cantidad movida
     * @param totalAhora total del producto después del movimiento
     * @param maximo     stock máximo del producto ({@code null} = sin máximo)
     * @return {@code true} si antes del movimiento no estaba sobre el máximo y ahora sí
     */
    static boolean cruzoMaximo(TipoMovimiento tipo, BigDecimal cantidad, BigDecimal totalAhora, BigDecimal maximo) {
        if (maximo == null || !tipo.usaDestino() || tipo.usaOrigen()) {
            return false;
        }
        BigDecimal totalAntes = totalAhora.subtract(cantidad);
        return totalAhora.compareTo(maximo) > 0 && totalAntes.compareTo(maximo) <= 0;
    }

    /**
     * Crea la fila de stock si no existe y la bloquea hasta el fin de la transacción.
     *
     * @param producto producto
     * @param bodega   bodega
     * @return fila bloqueada
     */
    private StockProductoBodega bloquear(Producto producto, Bodega bodega) {
        stockRepository.crearSiNoExiste(producto.getId(), bodega.getId());
        return stockRepository.bloquear(producto.getId(), bodega.getId())
                .orElseThrow(() -> new IllegalStateException("No se pudo bloquear el stock de "
                        + producto.getCodigo() + " en " + bodega.getNombre()));
    }

    /**
     * Carga el producto y verifica que esté activo (UC-03: precondición).
     *
     * @param id id del producto
     * @return producto
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si está inactivo
     */
    private Producto productoActivo(Long id) {
        Producto p = productoRepository.findWithRelacionesById(id).orElseThrow(() -> new NoEncontradoException("Producto", id));
        if (!p.isActivo()) {
            throw new NegocioException("PRODUCTO_INACTIVO", "El producto " + p.getCodigo() + " está inactivo");
        }
        // spec 028: el agrupador no tiene stock; se mueve una de sus variantes. Spec 032: un servicio tampoco
        p.exigirNoAgrupador();
        p.exigirNoServicio();
        return p;
    }

    /**
     * Carga la bodega y verifica que esté activa.
     *
     * @param id id de la bodega
     * @return bodega
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si está inactiva
     */
    private Bodega bodegaActiva(Long id) {
        Bodega b = bodegaRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Bodega", id));
        if (!b.isActivo()) {
            throw new NegocioException("BODEGA_INACTIVA", "La bodega " + b.getNombre() + " está inactiva");
        }
        return b;
    }
}
