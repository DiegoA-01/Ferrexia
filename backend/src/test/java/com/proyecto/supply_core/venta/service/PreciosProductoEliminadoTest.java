package com.proyecto.supply_core.venta.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.repository.UnidadMedidaRepository;
import com.proyecto.supply_core.catalogo.service.UnidadMedidaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.empresa.service.EmpresaService;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoPresentacionRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;
import com.proyecto.supply_core.venta.dto.ProductoVentaRequest;
import com.proyecto.supply_core.venta.repository.ListaPrecioRepository;
import com.proyecto.supply_core.venta.repository.PrecioProductoRepository;
import com.proyecto.supply_core.venta.repository.TarifaImpuestoRepository;

/** Spec 046: los datos de venta no se editan en un producto eliminado. */
class PreciosProductoEliminadoTest {

    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final ProductoPresentacionRepository presentaciones = mock(ProductoPresentacionRepository.class);
    private final PreciosService servicio = new PreciosService(mock(TarifaImpuestoRepository.class),
            mock(ListaPrecioRepository.class), mock(PrecioProductoRepository.class), productos,
            mock(StockProductoBodegaRepository.class), mock(UsuarioRepository.class), mock(EmpresaService.class),
            mock(AuditoriaService.class), mock(UnidadMedidaService.class), mock(UnidadMedidaRepository.class),
            presentaciones);

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(3L, "dueno@x.com", "Dueño", Set.of("ADMIN_SISTEMA"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void configurarUnProductoEliminadoDaConflicto() {
        Producto p = new Producto();
        p.setId(5L);
        p.setCodigo("TOR");
        p.setEliminadoEn(LocalDateTime.now());
        when(productos.findById(5L)).thenReturn(Optional.of(p));

        NegocioException ex = assertThrows(NegocioException.class,
                () -> servicio.configurarProducto(5L, new ProductoVentaRequest(null, true, false, null)));

        assertEquals("PRODUCTO_ELIMINADO", ex.getCodigo());
    }

    @Test
    void elCodigoDeBarrasDeUnaPresentacionNoSePuedePonerAUnProducto() {
        Producto p = new Producto();
        p.setId(5L);
        p.setCodigo("TOR");
        when(productos.findById(5L)).thenReturn(Optional.of(p));
        when(presentaciones.codigoBarrasEnUsoPorPresentacion("880456")).thenReturn(true);

        NegocioException ex = assertThrows(NegocioException.class,
                () -> servicio.configurarProducto(5L, new ProductoVentaRequest(null, true, false, "880456")));

        assertEquals("CODIGO_BARRAS_DUPLICADO", ex.getCodigo());
        assertEquals("Una presentación ya usa el código de barras 880456", ex.getMessage());
    }
}
