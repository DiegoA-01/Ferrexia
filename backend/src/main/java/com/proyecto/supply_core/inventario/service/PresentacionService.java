package com.proyecto.supply_core.inventario.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.inventario.dto.PresentacionRequest;
import com.proyecto.supply_core.inventario.dto.PresentacionResponse;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.entity.ProductoPresentacion;
import com.proyecto.supply_core.inventario.repository.ProductoPresentacionRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.service.PermisosService;
import com.proyecto.supply_core.venta.entity.ListaPrecio;
import com.proyecto.supply_core.venta.entity.PrecioProducto;
import com.proyecto.supply_core.venta.repository.ListaPrecioRepository;
import com.proyecto.supply_core.venta.repository.PrecioProductoRepository;

/**
 * Presentaciones por producto (spec 045, D27): caja, bolsa, paquete o rollo con la cantidad que trae, código de barras
 * propio y precio propio opcional. El servidor calcula el valor por unidad y el precio sugerido (dinero en Java).
 */
@Service
public class PresentacionService {

    private final ProductoPresentacionRepository presentacionRepository;
    private final ProductoRepository productoRepository;
    private final PrecioProductoRepository precioRepository;
    private final ListaPrecioRepository listaRepository;
    private final AuditoriaService auditoriaService;

    /**
     * @param presentacionRepository presentaciones
     * @param productoRepository     productos (y sus códigos de barras, para no repetirlos)
     * @param precioRepository       precio vigente de la unidad
     * @param listaRepository        lista General
     * @param auditoriaService       auditoría
     */
    public PresentacionService(ProductoPresentacionRepository presentacionRepository,
            ProductoRepository productoRepository, PrecioProductoRepository precioRepository,
            ListaPrecioRepository listaRepository, AuditoriaService auditoriaService) {
        this.presentacionRepository = presentacionRepository;
        this.productoRepository = productoRepository;
        this.precioRepository = precioRepository;
        this.listaRepository = listaRepository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * @param productoId producto
     * @return sus presentaciones con los valores calculados
     * @throws NoEncontradoException si el producto no existe en la empresa
     */
    @Transactional(readOnly = true)
    public List<PresentacionResponse> listar(Long productoId) {
        Producto p = producto(productoId);
        BigDecimal unidad = precioUnidad(p);
        return presentacionRepository.findByProductoIdOrderByCantidadAscIdAsc(productoId).stream()
                .map(x -> respuesta(x, p, unidad)).toList();
    }

    /**
     * @param productoId producto
     * @param req        datos validados
     * @return presentación creada
     * @throws NegocioException si el producto es general con variantes, el nombre o el código de barras se repiten
     */
    @Transactional
    public PresentacionResponse crear(Long productoId, PresentacionRequest req) {
        Producto p = productoVigente(productoId);
        p.exigirNoAgrupador();
        ProductoPresentacion x = new ProductoPresentacion();
        x.setProductoId(productoId);
        aplicar(x, p, req, -1L);
        ProductoPresentacion guardada = presentacionRepository.save(x);
        auditoriaService.exito(AccionAuditoria.PRODUCTO_EDITAR, EntidadAuditada.PRODUCTO, productoId,
                p.getCodigo() + "; presentación nueva " + guardada.getNombre() + " x " + guardada.getCantidad().toPlainString());
        return respuesta(guardada, p, precioUnidad(p));
    }

    /**
     * @param productoId producto
     * @param id         presentación
     * @param req        datos validados
     * @return presentación actualizada
     */
    @Transactional
    public PresentacionResponse actualizar(Long productoId, Long id, PresentacionRequest req) {
        Producto p = productoVigente(productoId);
        ProductoPresentacion x = presentacion(productoId, id);
        String antes = x.getNombre() + " x " + x.getCantidad().toPlainString();
        aplicar(x, p, req, id);
        auditoriaService.exito(AccionAuditoria.PRODUCTO_EDITAR, EntidadAuditada.PRODUCTO, productoId,
                p.getCodigo() + "; presentación " + antes + " -> " + x.getNombre() + " x " + x.getCantidad().toPlainString());
        return respuesta(x, p, precioUnidad(p));
    }

    /**
     * @param productoId producto
     * @param id         presentación
     * @param activo     {@code false} deja de ofrecerse (las ventas hechas la conservan)
     * @return presentación con su estado nuevo
     */
    @Transactional
    public PresentacionResponse cambiarEstado(Long productoId, Long id, boolean activo) {
        Producto p = productoVigente(productoId);
        ProductoPresentacion x = presentacion(productoId, id);
        x.setActivo(activo);
        auditoriaService.exito(AccionAuditoria.PRODUCTO_EDITAR, EntidadAuditada.PRODUCTO, productoId,
                p.getCodigo() + "; presentación " + x.getNombre() + (activo ? " activada" : " desactivada"));
        return respuesta(x, p, precioUnidad(p));
    }

    // ----------------------------------------------------------------- cálculo (lo usan también las ventas)

    /**
     * Precio de una presentación en una venta: el propio si tiene; si no, el de la unidad × la cantidad que trae.
     *
     * @param x            presentación
     * @param precioUnidad precio de una unidad del producto en la lista de la venta ({@code null} si no tiene)
     * @return precio de una presentación, a 2 decimales; {@code null} si no hay con qué calcularlo
     */
    public static BigDecimal precioDe(ProductoPresentacion x, BigDecimal precioUnidad) {
        if (x.getPrecioVenta() != null) {
            return x.getPrecioVenta();
        }
        return precioUnidad == null ? null : precioUnidad.multiply(x.getCantidad()).setScale(2, RoundingMode.HALF_UP);
    }

    // ----------------------------------------------------------------- apoyo

    private void aplicar(ProductoPresentacion x, Producto p, PresentacionRequest req, Long id) {
        String nombre = req.nombre().trim().replaceAll("\\s+", " ");
        if (presentacionRepository.existsByProductoIdAndNombreIgnoreCaseAndIdNot(p.getId(), nombre, id)) {
            throw new NegocioException("PRESENTACION_DUPLICADA", p.getNombre() + " ya tiene una presentación llamada " + nombre);
        }
        String codigo = req.codigoBarras() == null || req.codigoBarras().isBlank() ? null : req.codigoBarras().trim();
        if (codigo != null && (presentacionRepository.existsByCodigoBarrasAndIdNot(codigo, id)
                || productoRepository.existsByCodigoBarras(codigo))) {
            throw new NegocioException("CODIGO_BARRAS_DUPLICADO", "El código de barras " + codigo
                    + " ya lo usa otro producto o presentación");
        }
        boolean cambiaPrecio = req.precioVenta() == null ? x.getPrecioVenta() != null
                : x.getPrecioVenta() == null || req.precioVenta().compareTo(x.getPrecioVenta()) != 0;
        if (cambiaPrecio && !PermisosService.sesionTiene(Permisos.PRECIO_GESTIONAR)) {
            throw new AccesoDenegadoException("Fijar el precio de una presentación requiere el permiso de precios");
        }
        x.setNombre(nombre);
        x.setCantidad(req.cantidad().setScale(4, RoundingMode.HALF_UP));
        x.setCodigoBarras(codigo);
        x.setPrecioVenta(req.precioVenta() == null ? null : req.precioVenta().setScale(2, RoundingMode.HALF_UP));
    }

    private PresentacionResponse respuesta(ProductoPresentacion x, Producto p, BigDecimal precioUnidad) {
        BigDecimal sugerido = precioUnidad == null ? null
                : precioUnidad.multiply(x.getCantidad()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal efectivo = precioDe(x, precioUnidad);
        BigDecimal porUnidad = efectivo == null ? null : efectivo.divide(x.getCantidad(), 2, RoundingMode.HALF_UP);
        BigDecimal costo = p.getCostoReferencia() == null ? null
                : p.getCostoReferencia().multiply(x.getCantidad()).setScale(2, RoundingMode.HALF_UP);
        return new PresentacionResponse(x.getId(), x.getProductoId(), x.getNombre(), x.getCantidad(), x.getCodigoBarras(),
                x.getPrecioVenta(), precioUnidad, sugerido, efectivo, porUnidad, costo, x.isActivo());
    }

    private BigDecimal precioUnidad(Producto p) {
        Long unidad = p.getUnidadMedida().getId();
        return listaRepository.findAllByOrderByEsGeneralDescNombreAsc().stream().filter(ListaPrecio::isEsGeneral)
                .findFirst()
                .flatMap(l -> precioRepository.vigentesDeProducto(l.getId(), p.getId()).stream()
                        .filter(x -> x.getUnidadMedidaId().equals(unidad)).map(PrecioProducto::getPrecio).findFirst())
                .orElse(null);
    }

    private Producto producto(Long id) {
        return productoRepository.findWithRelacionesById(id).orElseThrow(() -> new NoEncontradoException("Producto", id));
    }

    /**
     * Producto para crear o cambiar sus presentaciones: no admite uno eliminado (spec 046).
     *
     * @param id producto
     * @return el producto vigente
     * @throws NegocioException {@code PRODUCTO_ELIMINADO} si está eliminado
     */
    private Producto productoVigente(Long id) {
        Producto p = producto(id);
        if (p.estaEliminado()) {
            throw new NegocioException("PRODUCTO_ELIMINADO", "El producto " + p.getCodigo()
                    + " está eliminado: restáuralo para volver a usarlo");
        }
        return p;
    }

    private ProductoPresentacion presentacion(Long productoId, Long id) {
        return presentacionRepository.findById(id).filter(x -> x.getProductoId().equals(productoId))
                .orElseThrow(() -> new NoEncontradoException("Presentación", id));
    }
}
