package com.proyecto.supply_core.inventario.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.catalogo.entity.UnidadMedida;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.catalogo.repository.UnidadMedidaRepository;
import com.proyecto.supply_core.common.dto.PageResponse;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.service.DocumentosAbiertosService;
import com.proyecto.supply_core.common.util.Ordenamiento;
import com.proyecto.supply_core.inventario.dto.ProductoPlazoRequest;
import com.proyecto.supply_core.inventario.dto.ProductoRequest;
import com.proyecto.supply_core.inventario.dto.ProductoResponse;
import com.proyecto.supply_core.inventario.dto.ProductoUpdateRequest;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.MovimientoInventarioRepository;
import com.proyecto.supply_core.inventario.repository.ProductoPresentacionRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository.TotalPorProducto;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * UC-02 Gestionar catálogo de productos. Código único; desactivar impide usarlo en nuevas
 * operaciones sin borrar su historial. Este Service NO toca el stock.
 */
@Service
public class ProductoService {

    /** Campos por los que se puede ordenar el listado. */
    private static final Set<String> CAMPOS_ORDENABLES = Set.of("codigo", "nombre");

    private final ProductoRepository productoRepository;
    private final CategoriaProductoRepository categoriaRepository;
    private final UnidadMedidaRepository unidadRepository;
    private final StockProductoBodegaRepository stockRepository;
    private final MovimientoInventarioRepository movimientoRepository;
    private final AuditoriaService auditoriaService;
    /** Impuesto de venta por defecto de los productos nuevos; {@code null} en pruebas que no lo usan. */
    private final com.proyecto.supply_core.venta.repository.TarifaImpuestoRepository tarifaRepository;
    /** Proveedor del costo de referencia (spec 026); {@code null} en pruebas que no lo usan. */
    private final com.proyecto.supply_core.proveedor.repository.ProveedorRepository proveedorRepository;
    /** Revisa documentos abiertos antes de eliminar (spec 046); {@code null} en pruebas que no lo usan. */
    private final DocumentosAbiertosService documentosAbiertos;
    /** Para guardar quién elimina (spec 046); {@code null} en pruebas que no lo usan. */
    private final UsuarioRepository usuarioRepository;
    /** Para que los códigos de barras no choquen con los de las presentaciones (spec 045); {@code null} en pruebas. */
    private final ProductoPresentacionRepository presentacionRepository;

    /**
     * @param productoRepository   acceso a productos
     * @param categoriaRepository  acceso a categorías
     * @param unidadRepository     acceso a unidades
     * @param stockRepository      totales de stock (solo lectura)
     * @param movimientoRepository para saber si el producto ya tiene movimientos
     * @param auditoriaService     registro de cambios
     */
    public ProductoService(ProductoRepository productoRepository, CategoriaProductoRepository categoriaRepository,
            UnidadMedidaRepository unidadRepository, StockProductoBodegaRepository stockRepository,
            MovimientoInventarioRepository movimientoRepository, AuditoriaService auditoriaService) {
        this(productoRepository, categoriaRepository, unidadRepository, stockRepository, movimientoRepository,
                auditoriaService, null);
    }

    /**
     * @param productoRepository   acceso a productos
     * @param categoriaRepository  acceso a categorías
     * @param unidadRepository     acceso a unidades
     * @param stockRepository      totales de stock (solo lectura)
     * @param movimientoRepository para saber si el producto ya tiene movimientos
     * @param auditoriaService     registro de cambios
     * @param tarifaRepository     impuesto de venta por defecto (IVA 19 %) de los productos nuevos
     */
    public ProductoService(ProductoRepository productoRepository, CategoriaProductoRepository categoriaRepository,
            UnidadMedidaRepository unidadRepository, StockProductoBodegaRepository stockRepository,
            MovimientoInventarioRepository movimientoRepository, AuditoriaService auditoriaService,
            com.proyecto.supply_core.venta.repository.TarifaImpuestoRepository tarifaRepository) {
        this(productoRepository, categoriaRepository, unidadRepository, stockRepository, movimientoRepository,
                auditoriaService, tarifaRepository, null);
    }

    /**
     * @param productoRepository   acceso a productos
     * @param categoriaRepository  acceso a categorías
     * @param unidadRepository     acceso a unidades
     * @param stockRepository      totales de stock (solo lectura)
     * @param movimientoRepository para saber si el producto ya tiene movimientos
     * @param auditoriaService     registro de cambios
     * @param tarifaRepository     impuestos de venta de la empresa
     * @param proveedorRepository  proveedor del costo de referencia (spec 026)
     */
    public ProductoService(ProductoRepository productoRepository, CategoriaProductoRepository categoriaRepository,
            UnidadMedidaRepository unidadRepository, StockProductoBodegaRepository stockRepository,
            MovimientoInventarioRepository movimientoRepository, AuditoriaService auditoriaService,
            com.proyecto.supply_core.venta.repository.TarifaImpuestoRepository tarifaRepository,
            com.proyecto.supply_core.proveedor.repository.ProveedorRepository proveedorRepository) {
        this(productoRepository, categoriaRepository, unidadRepository, stockRepository, movimientoRepository,
                auditoriaService, tarifaRepository, proveedorRepository, null, null);
    }

    /**
     * @param productoRepository   acceso a productos
     * @param categoriaRepository  acceso a categorías
     * @param unidadRepository     acceso a unidades
     * @param stockRepository      totales de stock (solo lectura)
     * @param movimientoRepository para saber si el producto ya tiene movimientos
     * @param auditoriaService     registro de cambios
     * @param tarifaRepository     impuestos de venta de la empresa
     * @param proveedorRepository  proveedor del costo de referencia (spec 026)
     * @param documentosAbiertos   documentos en curso que impiden eliminar un producto (spec 046)
     * @param usuarioRepository    quién elimina o restaura (spec 046)
     */
    public ProductoService(ProductoRepository productoRepository, CategoriaProductoRepository categoriaRepository,
            UnidadMedidaRepository unidadRepository, StockProductoBodegaRepository stockRepository,
            MovimientoInventarioRepository movimientoRepository, AuditoriaService auditoriaService,
            com.proyecto.supply_core.venta.repository.TarifaImpuestoRepository tarifaRepository,
            com.proyecto.supply_core.proveedor.repository.ProveedorRepository proveedorRepository,
            DocumentosAbiertosService documentosAbiertos, UsuarioRepository usuarioRepository) {
        this(productoRepository, categoriaRepository, unidadRepository, stockRepository, movimientoRepository,
                auditoriaService, tarifaRepository, proveedorRepository, documentosAbiertos, usuarioRepository, null);
    }

    /**
     * @param productoRepository   acceso a productos
     * @param categoriaRepository  acceso a categorías
     * @param unidadRepository     acceso a unidades
     * @param stockRepository      totales de stock (solo lectura)
     * @param movimientoRepository para saber si el producto ya tiene movimientos
     * @param auditoriaService     registro de cambios
     * @param tarifaRepository     impuestos de venta de la empresa
     * @param proveedorRepository  proveedor del costo de referencia (spec 026)
     * @param documentosAbiertos   documentos en curso que impiden eliminar un producto (spec 046)
     * @param usuarioRepository    quién elimina o restaura (spec 046)
     * @param presentacionRepository presentaciones, para revisar su código de barras al restaurar (spec 045)
     */
    @org.springframework.beans.factory.annotation.Autowired
    public ProductoService(ProductoRepository productoRepository, CategoriaProductoRepository categoriaRepository,
            UnidadMedidaRepository unidadRepository, StockProductoBodegaRepository stockRepository,
            MovimientoInventarioRepository movimientoRepository, AuditoriaService auditoriaService,
            com.proyecto.supply_core.venta.repository.TarifaImpuestoRepository tarifaRepository,
            com.proyecto.supply_core.proveedor.repository.ProveedorRepository proveedorRepository,
            DocumentosAbiertosService documentosAbiertos, UsuarioRepository usuarioRepository,
            ProductoPresentacionRepository presentacionRepository) {
        this.presentacionRepository = presentacionRepository;
        this.documentosAbiertos = documentosAbiertos;
        this.usuarioRepository = usuarioRepository;
        this.tarifaRepository = tarifaRepository;
        this.proveedorRepository = proveedorRepository;
        this.productoRepository = productoRepository;
        this.categoriaRepository = categoriaRepository;
        this.unidadRepository = unidadRepository;
        this.stockRepository = stockRepository;
        this.movimientoRepository = movimientoRepository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * Lista productos con filtros opcionales y su stock total.
     *
     * @param texto       coincidencia en código, nombre o código de barras
     * @param categoriaId categoría
     * @param activo      estado
     * @param pageable    página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de productos
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<ProductoResponse> buscar(String texto, Long categoriaId, Boolean activo, Pageable pageable) {
        return buscar(texto, categoriaId, activo, null, pageable);
    }

    /**
     * Lista productos con filtros opcionales y su stock total.
     *
     * @param texto       coincidencia en código, nombre o código de barras
     * @param categoriaId categoría
     * @param activo      estado
     * @param agrupadores {@code false} deja fuera los productos generales con variantes (selectores, spec 028)
     * @param pageable    página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de productos
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<ProductoResponse> buscar(String texto, Long categoriaId, Boolean activo, Boolean agrupadores,
            Pageable pageable) {
        return buscar(texto, categoriaId, activo, agrupadores, null, pageable);
    }

    /**
     * Lista productos con filtros opcionales y su stock total (spec 043: también solo los que están bajo el mínimo).
     *
     * @param texto       coincidencia en código, nombre o código de barras
     * @param categoriaId categoría
     * @param activo      estado
     * @param agrupadores {@code false} deja fuera los productos generales con variantes (selectores, spec 028)
     * @param bajoMinimo  {@code true} deja solo los activos bajo su stock mínimo
     * @param pageable    página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de productos
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<ProductoResponse> buscar(String texto, Long categoriaId, Boolean activo, Boolean agrupadores,
            Boolean bajoMinimo, Pageable pageable) {
        return buscar(texto, categoriaId, activo, agrupadores, bajoMinimo, false, pageable);
    }

    /**
     * Lista productos con filtros opcionales y su stock total; los eliminados (spec 046) quedan fuera, salvo que se
     * pida el panel de eliminados.
     *
     * @param texto       coincidencia en código, nombre o código de barras
     * @param categoriaId categoría
     * @param activo      estado
     * @param agrupadores {@code false} deja fuera los productos generales con variantes (selectores, spec 028)
     * @param bajoMinimo  {@code true} deja solo los activos bajo su stock mínimo
     * @param eliminados  {@code true} lista solo los eliminados; {@code false} o vacío, solo los vigentes
     * @param pageable    página y orden (solo campos de {@link #CAMPOS_ORDENABLES})
     * @return página de productos
     * @throws ParametroInvalidoException si se pide ordenar por un campo no permitido
     */
    @Transactional(readOnly = true)
    public PageResponse<ProductoResponse> buscar(String texto, Long categoriaId, Boolean activo, Boolean agrupadores,
            Boolean bajoMinimo, Boolean eliminados, Pageable pageable) {
        String filtro = (texto == null || texto.isBlank()) ? null : texto.trim();
        Page<Producto> pagina = productoRepository.buscar(filtro, categoriaId, activo, agrupadores, bajoMinimo,
                Boolean.TRUE.equals(eliminados), Ordenamiento.validar(pageable, CAMPOS_ORDENABLES));
        Map<Long, BigDecimal> totales = totales(pagina.getContent());
        return PageResponse.of(pagina, p -> ProductoResponse.of(p, totales.getOrDefault(p.getId(), cero())));
    }

    /**
     * Detalle de un producto con su stock total.
     *
     * @param id id
     * @return producto
     * @throws NoEncontradoException si no existe
     */
    @Transactional(readOnly = true)
    public ProductoResponse obtener(Long id) {
        Producto p = buscarEntidad(id);
        return ProductoResponse.of(p, total(p));
    }

    /**
     * Productos activos por debajo de su stock mínimo (alertas de reposición, paso 1 del flujo).
     *
     * @return productos con su stock total
     */
    @Transactional(readOnly = true)
    public List<ProductoResponse> alertasStockMinimo() {
        List<Producto> productos = productoRepository.bajoStockMinimo();
        Map<Long, BigDecimal> totales = totales(productos);
        return productos.stream().map(p -> ProductoResponse.of(p, totales.getOrDefault(p.getId(), cero()))).toList();
    }

    /**
     * Crea un producto (el request ya validó código único y categoría/unidad activas).
     *
     * @param req datos validados
     * @return producto creado (stock 0)
     */
    @Transactional
    public ProductoResponse crear(ProductoRequest req) {
        Producto p = new Producto();
        CategoriaProducto categoriaNueva = categoria(req.categoriaId());
        // spec 043 (D26): sin código, el sistema lo arma con el prefijo de la categoría y un consecutivo por empresa
        p.setCodigo(req.codigo() == null || req.codigo().isBlank() ? generarCodigo(categoriaNueva)
                : normalizarCodigo(req.codigo()));
        if (req.tarifaImpuestoId() != null) {
            p.setTarifaImpuesto(tarifa(req.tarifaImpuestoId()));
        } else if (tarifaRepository != null) {
            // como en la migración V29: sin elegir, los productos nuevos arrancan con IVA 19 %
            tarifaRepository.findByCodigo("IVA19").ifPresent(p::setTarifaImpuesto);
        }
        aplicar(p, req.nombre(), req.descripcion(), categoriaNueva, unidad(req.unidadMedidaId()),
                req.stockMinimo(), req.stockMaximo(), req.costoReferencia());
        if (req.proveedorReferenciaId() != null) {
            p.setProveedorReferencia(proveedor(req.proveedorReferenciaId()));
        }
        p.setSinSustituto(Boolean.TRUE.equals(req.sinSustituto()));
        // spec 026: el costo de referencia lleva su fecha; si no se escribe, es la de hoy
        p.setCostoReferenciaFecha(req.costoReferenciaFecha() != null ? req.costoReferenciaFecha()
                : req.costoReferencia() != null ? java.time.LocalDate.now() : null);
        Producto guardado = productoRepository.save(p);
        auditoriaService.exito(AccionAuditoria.PRODUCTO_CREAR, EntidadAuditada.PRODUCTO, guardado.getId(),
                "codigo=" + guardado.getCodigo() + ", unidad=" + guardado.getUnidadMedida().getCodigo()
                        + (guardado.getTarifaImpuesto() == null ? "" : ", impuesto=" + guardado.getTarifaImpuesto().getCodigo())
                        + (guardado.getProveedorReferencia() == null ? ""
                                : ", proveedorReferencia=" + guardado.getProveedorReferencia().getId()));
        return ProductoResponse.of(guardado, cero());
    }

    /**
     * Productos activos con stock máximo y un total por encima de él (spec 026, D17: no bloquea, solo avisa).
     *
     * @return productos sobre el máximo con su stock total
     */
    @Transactional(readOnly = true)
    public List<ProductoResponse> sobreStockMaximo() {
        List<Producto> productos = productoRepository.sobreStockMaximo();
        Map<Long, BigDecimal> totales = totales(productos);
        return productos.stream().map(p -> ProductoResponse.of(p, totales.getOrDefault(p.getId(), cero()))).toList();
    }

    /**
     * Edita un producto.
     *
     * @param id  producto
     * @param req datos validados
     * @return producto actualizado
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      si el código lo usa otro producto o se cambia la unidad con movimientos
     */
    @Transactional
    public ProductoResponse actualizar(Long id, ProductoUpdateRequest req) {
        Producto p = buscarEntidad(id);
        exigirNoEliminado(p);
        String codigo = normalizarCodigo(req.codigo());
        if (productoRepository.existsByCodigoIgnoreCaseAndIdNot(codigo, id)) {
            throw new NegocioException("CODIGO_DUPLICADO", "Ya existe un producto con el código " + codigo);
        }
        Producto general = p.getAgrupador();
        if (general != null) {
            exigirHerencia(general, req);
        }
        boolean cambiaUnidad = !p.getUnidadMedida().getId().equals(req.unidadMedidaId());
        if (cambiaUnidad && (movimientoRepository.existsByProductoId(id)
                || p.isEsAgrupador() && movimientoRepository.existsByProductoAgrupadorId(id))) {
            throw new NegocioException("UNIDAD_EN_USO",
                    "No se puede cambiar la unidad de un producto que ya tiene movimientos de inventario"
                            + (p.isEsAgrupador() ? " (en alguna de sus variantes)" : ""));
        }
        String antes = describir(p);
        p.setCodigo(codigo);
        aplicar(p, req.nombre(), req.descripcion(), categoriaParaEditar(p, req.categoriaId()),
                cambiaUnidad ? unidadActiva(req.unidadMedidaId()) : p.getUnidadMedida(),
                req.stockMinimo(), req.stockMaximo(), req.costoReferencia());
        // spec 026: impuesto, proveedor y fecha del costo; lo que no se envía no cambia
        if (req.tarifaImpuestoId() != null) {
            p.setTarifaImpuesto(tarifa(req.tarifaImpuestoId()));
        }
        if (req.proveedorReferenciaId() != null) {
            p.setProveedorReferencia(proveedor(req.proveedorReferenciaId()));
        }
        if (req.costoReferenciaFecha() != null) {
            p.setCostoReferenciaFecha(req.costoReferenciaFecha());
        }
        // spec 058: la marca de sin sustituto (suma 10 puntos al riesgo); lo que no se envía no cambia
        if (req.sinSustituto() != null) {
            p.setSinSustituto(req.sinSustituto());
        }
        if (general != null) {
            // spec 028: el nombre de la variante lo arma el sistema con el del producto general y sus valores
            p.setNombre(nombreVariante(general.getNombre(), p));
        }
        if (p.isEsAgrupador()) {
            propagar(p, cambiaUnidad);
        }
        auditoriaService.exito(AccionAuditoria.PRODUCTO_EDITAR, EntidadAuditada.PRODUCTO, id,
                "antes: " + antes + " | después: " + describir(p));
        return ProductoResponse.of(p, total(p));
    }

    /**
     * Cambia el plazo de reabastecimiento propio del producto. Un valor {@code null} vuelve al de la empresa.
     *
     * @param id  producto
     * @param req días hábiles de entrega y de seguridad
     * @return producto actualizado
     * @throws NoEncontradoException si no existe
     */
    @Transactional
    public ProductoResponse cambiarPlazo(Long id, ProductoPlazoRequest req) {
        Producto p = buscarEntidad(id);
        exigirNoEliminado(p);
        String antes = "plazoEntregaDias=" + p.getPlazoEntregaDias() + ", diasSeguridad=" + p.getDiasSeguridad();
        p.setPlazoEntregaDias(req.plazoEntregaDias());
        p.setDiasSeguridad(req.diasSeguridad());
        auditoriaService.exito(AccionAuditoria.PRODUCTO_EDITAR, EntidadAuditada.PRODUCTO, id, "codigo=" + p.getCodigo()
                + "; antes: " + antes + " | después: plazoEntregaDias=" + p.getPlazoEntregaDias() + ", diasSeguridad="
                + p.getDiasSeguridad());
        return ProductoResponse.of(p, total(p));
    }

    /**
     * Activa o desactiva un producto (desactivar impide nuevos movimientos; el stock se conserva).
     *
     * @param id     producto
     * @param activo nuevo estado
     * @return producto actualizado
     * @throws NoEncontradoException si no existe
     * @throws NegocioException      {@code PRODUCTO_ELIMINADO} si está eliminado (se usa restaurar)
     */
    @Transactional
    public ProductoResponse cambiarEstado(Long id, boolean activo) {
        Producto p = buscarEntidad(id);
        exigirNoEliminado(p);
        p.setActivo(activo);
        int variantes = 0;
        if (p.isEsAgrupador() && !activo) {
            // spec 028: desactivar el producto general desactiva sus variantes (activarlo no las reactiva solas)
            for (Producto v : productoRepository.findByAgrupadorIdOrderByCodigo(id)) {
                if (v.isActivo()) {
                    v.setActivo(false);
                    variantes++;
                }
            }
        }
        auditoriaService.exito(AccionAuditoria.PRODUCTO_CAMBIAR_ESTADO, EntidadAuditada.PRODUCTO, id,
                "codigo=" + p.getCodigo() + ", activo=" + activo
                        + (variantes > 0 ? ", variantesDesactivadas=" + variantes : ""));
        return ProductoResponse.of(p, total(p));
    }

    // ----------------------------------------------------------------- eliminar y restaurar (spec 046)

    /**
     * Elimina un producto de forma lógica (D28): queda marcado, inactivo y fuera de listas, búsquedas, punto de venta y
     * formularios, pero su historial lo sigue mostrando. Un producto general se elimina con todas sus variantes. Nada
     * se elimina si una regla falla.
     *
     * @param id producto (o producto general)
     * @return producto eliminado
     * @throws NoEncontradoException si no existe en la empresa
     * @throws NegocioException      {@code PRODUCTO_YA_ELIMINADO}, {@code PRODUCTO_DEL_SISTEMA} (el envío de
     *                               domicilios), {@code PRODUCTO_CON_STOCK} o
     *                               {@code PRODUCTO_CON_DOCUMENTOS_ABIERTOS}
     */
    @Transactional
    public ProductoResponse eliminar(Long id) {
        Producto p = buscarEntidad(id);
        if (p.estaEliminado()) {
            throw new NegocioException("PRODUCTO_YA_ELIMINADO", "El producto " + p.getCodigo() + " ya está eliminado");
        }
        if (com.proyecto.supply_core.domicilio.service.DomicilioService.CODIGO_ENVIO.equalsIgnoreCase(p.getCodigo())) {
            throw new NegocioException("PRODUCTO_DEL_SISTEMA", "El producto " + p.getCodigo()
                    + " es del sistema (envío de domicilios) y no se puede eliminar");
        }
        List<Producto> afectados = new java.util.ArrayList<>();
        afectados.add(p);
        if (p.isEsAgrupador()) {
            afectados.addAll(productoRepository.findByAgrupadorIdOrderByCodigo(id));
        }
        for (Producto a : afectados) {
            if (a.isEsAgrupador() || a.isEsServicio()) {
                continue;
            }
            BigDecimal stock = stockRepository.totalDeProducto(a.getId());
            if (stock != null && stock.signum() > 0) {
                throw new NegocioException("PRODUCTO_CON_STOCK", "No se puede eliminar el producto " + a.getCodigo()
                        + ": tiene " + stock.stripTrailingZeros().toPlainString()
                        + " en inventario. Ajusta el inventario primero");
            }
        }
        List<String> abiertos = documentosAbiertos.deProductos(afectados.stream().map(Producto::getId).toList());
        if (!abiertos.isEmpty()) {
            throw new NegocioException("PRODUCTO_CON_DOCUMENTOS_ABIERTOS", "No se puede eliminar el producto "
                    + p.getCodigo() + ": está en documentos abiertos (" + DocumentosAbiertosService.resumir(abiertos)
                    + ")");
        }
        java.time.LocalDateTime ahora = java.time.LocalDateTime.now().withNano(0);
        var quien = usuarioRepository.getReferenceById(SesionActual.usuario().id());
        for (Producto a : afectados) {
            a.setEliminadoEn(ahora);
            a.setEliminadoPor(quien);
            a.setActivo(false);
        }
        auditoriaService.exito(AccionAuditoria.PRODUCTO_ELIMINAR, EntidadAuditada.PRODUCTO, id,
                "codigo=" + p.getCodigo() + ", nombre=" + p.getNombre() + (afectados.size() > 1
                        ? ", variantes=" + afectados.stream().skip(1).map(Producto::getCodigo)
                                .collect(Collectors.joining("/")) : ""));
        return ProductoResponse.of(p, cero());
    }

    /**
     * Restaura un producto eliminado: limpia la marca y vuelve a estar activo. Un producto general restaura también
     * las variantes que se eliminaron con él.
     *
     * @param id producto eliminado
     * @return producto restaurado
     * @throws NoEncontradoException si no existe en la empresa
     * @throws NegocioException      {@code PRODUCTO_NO_ELIMINADO}, {@code PRODUCTO_AGRUPADOR_ELIMINADO} (una variante
     *                               se restaura con su producto general) o {@code CODIGO_EN_USO} si otro producto
     *                               vigente ya tomó su código o su código de barras, o {@code COMBINACION_EN_USO}
     *                               si una variante repite la combinación de otra vigente
     */
    @Transactional
    public ProductoResponse restaurar(Long id) {
        Producto p = buscarEntidad(id);
        if (!p.estaEliminado()) {
            throw new NegocioException("PRODUCTO_NO_ELIMINADO", "El producto " + p.getCodigo() + " no está eliminado");
        }
        if (p.getAgrupador() != null && p.getAgrupador().estaEliminado()) {
            throw new NegocioException("PRODUCTO_AGRUPADOR_ELIMINADO", "El producto " + p.getCodigo()
                    + " es variante de " + p.getAgrupador().getCodigo() + ", que está eliminado: restaura primero ese");
        }
        List<Producto> afectados = new java.util.ArrayList<>();
        afectados.add(p);
        if (p.isEsAgrupador()) {
            // solo las variantes que se eliminaron junto con él (misma marca de tiempo)
            productoRepository.findEliminadasByAgrupadorId(id).stream()
                    .filter(v -> p.getEliminadoEn().equals(v.getEliminadoEn())).forEach(afectados::add);
        }
        for (Producto a : afectados) {
            if (productoRepository.existsByCodigoIgnoreCaseAndIdNot(a.getCodigo(), a.getId())) {
                throw new NegocioException("CODIGO_EN_USO", "No se puede restaurar: otro producto ya usa el código "
                        + a.getCodigo());
            }
            if (a.getCodigoBarras() != null && productoRepository.existsByCodigoBarrasAndIdNot(a.getCodigoBarras(),
                    a.getId())) {
                throw new NegocioException("CODIGO_EN_USO", "No se puede restaurar: otro producto ya usa el código de "
                        + "barras " + a.getCodigoBarras() + " del producto " + a.getCodigo());
            }
            exigirBarrasLibresDePresentaciones(a);
        }
        exigirCombinacionLibre(afectados);
        for (Producto a : afectados) {
            a.setEliminadoEn(null);
            a.setEliminadoPor(null);
            a.setActivo(true);
        }
        auditoriaService.exito(AccionAuditoria.PRODUCTO_RESTAURAR, EntidadAuditada.PRODUCTO, id,
                "codigo=" + p.getCodigo() + ", nombre=" + p.getNombre() + (afectados.size() > 1
                        ? ", variantes=" + afectados.stream().skip(1).map(Producto::getCodigo)
                                .collect(Collectors.joining("/")) : ""));
        return ProductoResponse.of(p, total(p));
    }

    /**
     * El código de barras del producto que se restaura no puede ser el de una presentación vigente, ni las
     * presentaciones del producto pueden traer un código que ya use un producto vigente (spec 045).
     *
     * @param a producto que se va a restaurar
     * @throws NegocioException {@code CODIGO_EN_USO} si hay choque de códigos de barras
     */
    private void exigirBarrasLibresDePresentaciones(Producto a) {
        if (presentacionRepository == null) {
            return;
        }
        if (a.getCodigoBarras() != null && presentacionRepository.codigoBarrasEnUsoPorPresentacion(a.getCodigoBarras())) {
            throw new NegocioException("CODIGO_EN_USO", "No se puede restaurar: una presentación ya usa el código de "
                    + "barras " + a.getCodigoBarras() + " del producto " + a.getCodigo());
        }
        for (var p : presentacionRepository.findByProductoIdOrderByCantidadAscIdAsc(a.getId())) {
            if (p.getCodigoBarras() != null && productoRepository.existsByCodigoBarras(p.getCodigoBarras())) {
                throw new NegocioException("CODIGO_EN_USO", "No se puede restaurar: otro producto ya usa el código de "
                        + "barras " + p.getCodigoBarras() + " de la presentación " + p.getNombre() + " de "
                        + a.getCodigo());
            }
        }
    }

    /**
     * Ninguna variante a restaurar puede repetir la combinación de una variante vigente del mismo producto general
     * (pudo crearse otra igual al cambiar los valores de los atributos). Se revisa antes de restaurar nada.
     *
     * @param afectados productos que se van a restaurar
     * @throws NegocioException {@code COMBINACION_EN_USO} si la combinación ya la tiene una variante vigente
     */
    private void exigirCombinacionLibre(List<Producto> afectados) {
        for (Producto a : afectados) {
            if (a.getAgrupador() == null || a.getCombinacion() == null) {
                continue;
            }
            String clave = VariantesJson.clave(VariantesJson.combinacion(a.getCombinacion()));
            for (Producto vigente : productoRepository.findByAgrupadorIdOrderByCodigo(a.getAgrupador().getId())) {
                if (!vigente.getId().equals(a.getId()) && vigente.getCombinacion() != null && clave
                        .equals(VariantesJson.clave(VariantesJson.combinacion(vigente.getCombinacion())))) {
                    throw new NegocioException("COMBINACION_EN_USO", "No se puede restaurar la variante "
                            + a.getCodigo() + ": otra variante vigente (" + vigente.getCodigo()
                            + ") ya tiene la misma combinación");
                }
            }
        }
    }

    /**
     * Un producto eliminado no se edita ni se activa o desactiva: se restaura.
     *
     * @param p producto
     * @throws NegocioException {@code PRODUCTO_ELIMINADO} si está eliminado
     */
    private static void exigirNoEliminado(Producto p) {
        if (p.estaEliminado()) {
            throw new NegocioException("PRODUCTO_ELIMINADO", "El producto " + p.getCodigo()
                    + " está eliminado: restáuralo para volver a usarlo");
        }
    }

    // ----------------------------------------------------------------- variantes (spec 028)

    /**
     * Una variante hereda categoría, unidad e impuesto de su producto general.
     *
     * @param general producto general
     * @param req     edición pedida para la variante
     * @throws NegocioException {@code VARIANTE_HEREDA} si pide otra categoría, unidad o impuesto
     */
    private static void exigirHerencia(Producto general, ProductoUpdateRequest req) {
        boolean otraTarifa = req.tarifaImpuestoId() != null && (general.getTarifaImpuesto() == null
                || !general.getTarifaImpuesto().getId().equals(req.tarifaImpuestoId()));
        if (!general.getCategoria().getId().equals(req.categoriaId())
                || !general.getUnidadMedida().getId().equals(req.unidadMedidaId()) || otraTarifa) {
            throw new NegocioException("VARIANTE_HEREDA", "La categoría, la unidad y el impuesto de una variante son los "
                    + "de su producto general (" + general.getCodigo() + "): cámbielos allí");
        }
    }

    /**
     * Copia a las variantes lo que heredan del producto general y deja al general sin stock ni costo propios.
     *
     * @param general      producto general ya editado
     * @param cambiaUnidad si cambió la unidad (ya se verificó que ninguna variante tiene movimientos)
     */
    private void propagar(Producto general, boolean cambiaUnidad) {
        general.setStockMinimo(BigDecimal.ZERO);
        general.setStockMaximo(null);
        general.setCostoReferencia(null);
        for (Producto v : productoRepository.findByAgrupadorIdOrderByCodigo(general.getId())) {
            v.setCategoria(general.getCategoria());
            if (cambiaUnidad) {
                v.setUnidadMedida(general.getUnidadMedida());
            }
            v.setTarifaImpuesto(general.getTarifaImpuesto());
            v.setNombre(nombreVariante(general.getNombre(), v));
        }
    }

    /**
     * @param nombreGeneral nombre del producto general
     * @param variante      variante con su combinación
     * @return nombre completo de la variante
     * @throws ParametroInvalidoException si pasa de 200 caracteres
     */
    static String nombreVariante(String nombreGeneral, Producto variante) {
        String nombre = VariantesJson.nombre(nombreGeneral, VariantesJson.combinacion(variante.getCombinacion()));
        if (nombre.length() > 200) {
            throw new ParametroInvalidoException("El nombre de la variante " + variante.getCodigo()
                    + " pasaría de 200 caracteres; acorte el nombre del producto general");
        }
        return nombre;
    }

    // ----------------------------------------------------------------- apoyo

    /**
     * Copia los datos editables a la entidad, normalizando textos y montos.
     *
     * @param p               producto destino
     * @param nombre          nombre
     * @param descripcion     descripción
     * @param categoria       categoría
     * @param unidad          unidad
     * @param stockMinimo     mínimo
     * @param stockMaximo     máximo o {@code null}
     * @param costoReferencia costo o {@code null}
     */
    private static void aplicar(Producto p, String nombre, String descripcion, CategoriaProducto categoria,
            UnidadMedida unidad, BigDecimal stockMinimo, BigDecimal stockMaximo, BigDecimal costoReferencia) {
        p.setNombre(nombre.trim());
        p.setDescripcion(descripcion == null || descripcion.isBlank() ? null : descripcion.trim());
        p.setCategoria(categoria);
        p.setUnidadMedida(unidad);
        p.setStockMinimo(stockMinimo);
        p.setStockMaximo(stockMaximo);
        p.setCostoReferencia(costoReferencia);
    }

    /**
     * Totales de stock de varios productos en una consulta.
     *
     * @param productos productos
     * @return total por id de producto
     */
    private Map<Long, BigDecimal> totales(List<Producto> productos) {
        if (productos.isEmpty()) {
            return Map.of();
        }
        Map<Long, BigDecimal> totales = new java.util.HashMap<>(stockRepository
                .totalesDe(productos.stream().map(Producto::getId).toList()).stream()
                .collect(Collectors.toMap(TotalPorProducto::getProductoId, TotalPorProducto::getTotal)));
        // spec 028: el producto general muestra la suma de sus variantes (solo informativo)
        List<Long> agrupadores = productos.stream().filter(Producto::isEsAgrupador).map(Producto::getId).toList();
        if (!agrupadores.isEmpty()) {
            stockRepository.totalesDeAgrupadores(agrupadores)
                    .forEach(t -> totales.put(t.getProductoId(), t.getTotal()));
        }
        return totales;
    }

    /**
     * @param p producto
     * @return su stock total; el de un producto general es la suma de sus variantes (spec 028)
     */
    private BigDecimal total(Producto p) {
        if (!p.isEsAgrupador()) {
            return stockRepository.totalDeProducto(p.getId());
        }
        return stockRepository.totalesDeAgrupadores(List.of(p.getId())).stream().findFirst()
                .map(TotalPorProducto::getTotal).orElse(cero());
    }

    /**
     * Busca el producto con categoría y unidad.
     *
     * @param id id
     * @return entidad
     * @throws NoEncontradoException si no existe
     */
    private Producto buscarEntidad(Long id) {
        return productoRepository.findWithRelacionesById(id).orElseThrow(() -> new NoEncontradoException("Producto", id));
    }

    /**
     * Carga la categoría ({@code @CategoriaActiva} ya validó que existe y está activa).
     *
     * @param id id de la categoría
     * @return categoría
     * @throws NoEncontradoException si no existe (solo si se llamó al Service sin {@code @Valid})
     */
    private CategoriaProducto categoria(Long id) {
        return categoriaRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Categoría", id));
    }

    /**
     * Carga la unidad ({@code @UnidadMedidaActiva} ya validó que existe y está activa).
     *
     * @param id id de la unidad
     * @return unidad
     * @throws NoEncontradoException si no existe (solo si se llamó al Service sin {@code @Valid})
     */
    private UnidadMedida unidad(Long id) {
        return unidadRepository.findById(id).orElseThrow(() -> new NoEncontradoException("Unidad de medida", id));
    }

    /**
     * Categoría que queda al editar: la del producto si no cambia (aunque se haya desactivado después, para no
     * impedir corregir el nombre u otros datos) o una categoría activa si cambia.
     *
     * @param p  producto que se edita
     * @param id categoría pedida
     * @return categoría que se asigna
     * @throws ParametroInvalidoException si cambia a una categoría que no existe o está inactiva
     */
    private CategoriaProducto categoriaParaEditar(Producto p, Long id) {
        if (p.getCategoria().getId().equals(id)) {
            return p.getCategoria();
        }
        return categoriaRepository.findById(id).filter(CategoriaProducto::isActivo)
                .orElseThrow(() -> new ParametroInvalidoException("categoriaId: no existe o está inactiva"));
    }

    /**
     * Unidad nueva al editar (solo se pide si cambia).
     *
     * @param id unidad pedida
     * @return unidad activa
     * @throws ParametroInvalidoException si no existe o está inactiva
     */
    private UnidadMedida unidadActiva(Long id) {
        return unidadRepository.findById(id).filter(UnidadMedida::isActivo)
                .orElseThrow(() -> new ParametroInvalidoException("unidadMedidaId: no existe o está inactiva"));
    }

    /**
     * Arma el código de un producto sin código (spec 043, D26): las tres primeras letras de la categoría y el
     * siguiente consecutivo libre de cuatro cifras en la empresa (por ejemplo {@code CON-0001}). Si el candidato ya
     * existe, toma el siguiente.
     *
     * @param categoria categoría del producto
     * @return código libre en la empresa
     */
    private String generarCodigo(CategoriaProducto categoria) {
        String prefijo = prefijoCategoria(categoria.getNombre());
        java.util.regex.Pattern forma = java.util.regex.Pattern.compile("^" + prefijo + "-(\\d+)$");
        long mayor = 0;
        for (String existente : productoRepository.codigosConPrefijo(prefijo)) {
            java.util.regex.Matcher m = forma.matcher(existente.toUpperCase(Locale.ROOT));
            if (m.matches() && m.group(1).length() <= 15) {
                mayor = Math.max(mayor, Long.parseLong(m.group(1)));
            }
        }
        String candidato;
        do {
            mayor++;
            candidato = String.format("%s-%04d", prefijo, mayor);
        } while (productoRepository.existsByCodigoIgnoreCase(candidato));
        return candidato;
    }

    /**
     * Prefijo de tres letras de una categoría: mayúsculas, sin tildes, espacios ni símbolos; si quedan menos de tres
     * letras se completa con {@code X}.
     *
     * @param nombre nombre de la categoría
     * @return prefijo de exactamente tres letras A-Z
     */
    static String prefijoCategoria(String nombre) {
        String letras = java.text.Normalizer.normalize(nombre == null ? "" : nombre, java.text.Normalizer.Form.NFD)
                .replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
        return (letras + "XXX").substring(0, 3);
    }

    /**
     * @param id impuesto de venta
     * @return la tarifa activa de la empresa ({@code @TenantId} deja fuera las de otras)
     * @throws NegocioException {@code TARIFA_INVALIDA} si no es de la empresa o está inactiva
     */
    private com.proyecto.supply_core.venta.entity.TarifaImpuesto tarifa(Long id) {
        return (tarifaRepository == null ? java.util.Optional.<com.proyecto.supply_core.venta.entity.TarifaImpuesto>empty()
                : tarifaRepository.findById(id)).filter(com.proyecto.supply_core.venta.entity.TarifaImpuesto::isActivo)
                .orElseThrow(() -> new NegocioException("TARIFA_INVALIDA", "Elija un impuesto activo de la empresa"));
    }

    /**
     * @param id proveedor
     * @return el proveedor de la empresa ({@code @TenantId} deja fuera los de otras)
     * @throws NegocioException {@code PROVEEDOR_INVALIDO} si no es de la empresa
     */
    private com.proyecto.supply_core.proveedor.entity.Proveedor proveedor(Long id) {
        return (proveedorRepository == null ? java.util.Optional.<com.proyecto.supply_core.proveedor.entity.Proveedor>empty()
                : proveedorRepository.findById(id))
                .orElseThrow(() -> new NegocioException("PROVEEDOR_INVALIDO", "El proveedor no es de la empresa"));
    }

    /**
     * Resumen para la auditoría.
     *
     * @param p producto
     * @return texto con código, nombre, categoría, unidad y mínimo
     */
    private static String describir(Producto p) {
        return "codigo=" + p.getCodigo() + ", nombre=" + p.getNombre() + ", categoria=" + p.getCategoria().getId()
                + ", unidad=" + p.getUnidadMedida().getCodigo() + ", minimo=" + p.getStockMinimo().toPlainString()
                + ", sinSustituto=" + p.isSinSustituto();
    }

    /**
     * Normaliza el código para guardarlo y compararlo siempre igual.
     *
     * @param codigo código recibido
     * @return código sin espacios y en mayúsculas
     */
    private static String normalizarCodigo(String codigo) {
        return codigo.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Cero con la escala de las cantidades.
     *
     * @return 0.0000
     */
    private static BigDecimal cero() {
        return BigDecimal.ZERO.setScale(4);
    }
}
