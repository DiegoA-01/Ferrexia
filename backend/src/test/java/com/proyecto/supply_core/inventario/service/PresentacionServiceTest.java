package com.proyecto.supply_core.inventario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.entity.UnidadMedida;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.inventario.dto.PresentacionRequest;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.entity.ProductoPresentacion;
import com.proyecto.supply_core.inventario.repository.ProductoPresentacionRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.venta.entity.ListaPrecio;
import com.proyecto.supply_core.venta.entity.PrecioProducto;
import com.proyecto.supply_core.venta.repository.ListaPrecioRepository;
import com.proyecto.supply_core.venta.repository.PrecioProductoRepository;

/** Spec 045: presentaciones por producto y su valor por unidad. */
class PresentacionServiceTest {

    private final ProductoPresentacionRepository presentaciones = mock(ProductoPresentacionRepository.class);
    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final PrecioProductoRepository precios = mock(PrecioProductoRepository.class);
    private final ListaPrecioRepository listas = mock(ListaPrecioRepository.class);
    private final PresentacionService service = new PresentacionService(presentaciones, productos, precios, listas,
            mock(AuditoriaService.class));

    private MockHttpServletRequest request;
    private Producto tornillo;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        sesion("ADMIN_SISTEMA"); // el Dueño tiene el permiso de precios (D25)
        UnidadMedida und = new UnidadMedida();
        und.setId(1L);
        und.setCodigo("UND");
        tornillo = new Producto();
        tornillo.setId(10L);
        tornillo.setCodigo("TOR-1");
        tornillo.setNombre("Tornillo 1 pulgada");
        tornillo.setUnidadMedida(und);
        tornillo.setCostoReferencia(new BigDecimal("120"));
        when(productos.findWithRelacionesById(10L)).thenReturn(Optional.of(tornillo));
        ListaPrecio general = new ListaPrecio();
        general.setId(3L);
        general.setEsGeneral(true);
        when(listas.findAllByOrderByEsGeneralDescNombreAsc()).thenReturn(List.of(general));
        PrecioProducto unidad = new PrecioProducto();
        unidad.setUnidadMedidaId(1L);
        unidad.setPrecio(new BigDecimal("250.00"));
        when(precios.vigentesDeProducto(3L, 10L)).thenReturn(List.of(unidad));
        when(presentaciones.save(any())).thenAnswer(i -> {
            ProductoPresentacion x = i.getArgument(0);
            x.setId(70L);
            return x;
        });
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void sinPrecioPropioCobraLaUnidadPorLoQueTraeYCalculaElValorPorUnidad() {
        var r = service.crear(10L, new PresentacionRequest(" Caja  de 50 ", new BigDecimal("50"), "7701", null));

        assertEquals("Caja de 50", r.nombre());
        assertEquals(new BigDecimal("12500.00"), r.precioSugerido());   // 50 x $250
        assertEquals(new BigDecimal("12500.00"), r.precioEfectivo());
        assertEquals(new BigDecimal("250.00"), r.valorPorUnidad());
        assertEquals(new BigDecimal("6000.00"), r.costoPresentacion()); // 50 x $120
        assertNull(r.precioVenta());
    }

    @Test
    void conPrecioPropioElValorPorUnidadSaleDeEse() {
        var r = service.crear(10L, new PresentacionRequest("Caja de 50", new BigDecimal("50"), null, new BigDecimal("11000")));

        assertEquals(new BigDecimal("11000.00"), r.precioEfectivo());
        assertEquals(new BigDecimal("220.00"), r.valorPorUnidad());     // $11.000 / 50
        assertEquals(new BigDecimal("12500.00"), r.precioSugerido());
    }

    @Test
    void nombreOCodigoDeBarrasRepetidosSeRechazan() {
        when(presentaciones.existsByProductoIdAndNombreIgnoreCaseAndIdNot(eq(10L), eq("Caja de 50"), anyLong())).thenReturn(true);
        assertEquals("PRESENTACION_DUPLICADA", assertThrows(NegocioException.class, () -> service.crear(10L,
                new PresentacionRequest("Caja de 50", BigDecimal.TEN, null, null))).getCodigo());

        when(productos.existsByCodigoBarras("7700")).thenReturn(true); // ya es el código de un producto
        assertEquals("CODIGO_BARRAS_DUPLICADO", assertThrows(NegocioException.class, () -> service.crear(10L,
                new PresentacionRequest("Bolsa de 10", BigDecimal.TEN, "7700", null))).getCodigo());
    }

    @Test
    void unProductoEliminadoNoRecibePresentacionesNuevas() {
        tornillo.setEliminadoEn(java.time.LocalDateTime.now()); // spec 046
        assertEquals("PRODUCTO_ELIMINADO", assertThrows(NegocioException.class, () -> service.crear(10L,
                new PresentacionRequest("Caja de 50", new BigDecimal("50"), null, null))).getCodigo());
    }

    @Test
    void fijarElPrecioDeUnaPresentacionPideElPermisoDePrecios() {
        sesion("ALMACENISTA");
        when(presentaciones.existsByCodigoBarrasAndIdNot(anyString(), anyLong())).thenReturn(false);

        assertThrows(AccesoDenegadoException.class, () -> service.crear(10L,
                new PresentacionRequest("Caja de 50", new BigDecimal("50"), null, new BigDecimal("11000"))));
        // sin precio propio sí puede (el precio sale de la unidad)
        assertEquals("Caja de 50", service.crear(10L,
                new PresentacionRequest("Caja de 50", new BigDecimal("50"), null, null)).nombre());
    }

    @Test
    void elPrecioDeUnaPresentacionEnUnaVenta() {
        ProductoPresentacion x = new ProductoPresentacion();
        x.setCantidad(new BigDecimal("12"));
        assertEquals(new BigDecimal("51600.00"), PresentacionService.precioDe(x, new BigDecimal("4300")));
        assertNull(PresentacionService.precioDe(x, null));
        x.setPrecioVenta(new BigDecimal("50000.00"));
        assertEquals(new BigDecimal("50000.00"), PresentacionService.precioDe(x, null));
    }

    private void sesion(String rol) {
        request.setAttribute(SesionActual.ATRIBUTO, new UsuarioAutenticado(1L, "u@x.com", "Usuario", Set.of(rol), null, 1L));
    }
}
