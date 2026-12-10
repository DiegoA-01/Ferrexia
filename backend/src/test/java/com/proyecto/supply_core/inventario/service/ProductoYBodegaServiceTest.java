package com.proyecto.supply_core.inventario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.catalogo.entity.UnidadMedida;
import com.proyecto.supply_core.catalogo.enums.Magnitud;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.catalogo.repository.UnidadMedidaRepository;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.empresa.repository.SedeRepository;
import com.proyecto.supply_core.inventario.dto.ProductoRequest;
import com.proyecto.supply_core.inventario.dto.ProductoUpdateRequest;
import com.proyecto.supply_core.inventario.entity.Bodega;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.BodegaRepository;
import com.proyecto.supply_core.inventario.repository.MovimientoInventarioRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository;

class ProductoYBodegaServiceTest {

    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final CategoriaProductoRepository categorias = mock(CategoriaProductoRepository.class);
    private final UnidadMedidaRepository unidades = mock(UnidadMedidaRepository.class);
    private final StockProductoBodegaRepository stock = mock(StockProductoBodegaRepository.class);
    private final MovimientoInventarioRepository movimientos = mock(MovimientoInventarioRepository.class);
    private final BodegaRepository bodegas = mock(BodegaRepository.class);
    private final SedeRepository sedes = mock(SedeRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final ProductoService productoService =
            new ProductoService(productos, categorias, unidades, stock, movimientos, auditoria);
    private final BodegaService bodegaService = new BodegaService(bodegas, sedes, stock, auditoria);

    private Producto producto;
    private UnidadMedida und;
    private UnidadMedida doc;

    @BeforeEach
    void setUp() {
        CategoriaProducto cat = new CategoriaProducto();
        cat.setId(1L);
        cat.setNombre("Papelería");
        und = unidad(1L, "UND");
        doc = unidad(2L, "DOC");
        when(categorias.findById(1L)).thenReturn(Optional.of(cat));
        when(unidades.findById(1L)).thenReturn(Optional.of(und));
        when(unidades.findById(2L)).thenReturn(Optional.of(doc));

        producto = new Producto();
        producto.setId(10L);
        producto.setCodigo("PAP-001");
        producto.setNombre("Resma");
        producto.setCategoria(cat);
        producto.setUnidadMedida(und);
        when(productos.findWithRelacionesById(10L)).thenReturn(Optional.of(producto));
        when(stock.totalDeProducto(10L)).thenReturn(new BigDecimal("3.0000"));
    }

    @Test
    void creaProductoConCodigoEnMayusculasYStockCero() {
        when(productos.save(any())).thenAnswer(inv -> {
            Producto p = inv.getArgument(0);
            p.setId(11L);
            return p;
        });
        var r = productoService.crear(new ProductoRequest(" pap-002 ", "Lapicero", null, 1L, 1L,
                new BigDecimal("10"), null, null));
        assertEquals("PAP-002", r.codigo());
        assertEquals(new BigDecimal("0.0000"), r.stockTotal());
        assertTrue(r.bajoStockMinimo()); // 0 < 10
    }

    @Test
    void noCambiaLaUnidadSiYaTieneMovimientos() {
        when(movimientos.existsByProductoId(10L)).thenReturn(true);
        var ex = assertThrows(NegocioException.class, () -> productoService.actualizar(10L,
                new ProductoUpdateRequest("PAP-001", "Resma", null, 1L, 2L, BigDecimal.ZERO, null, null)));
        assertEquals("UNIDAD_EN_USO", ex.getCodigo());

        // misma unidad: sí deja editar
        var r = productoService.actualizar(10L,
                new ProductoUpdateRequest("PAP-001", "Resma carta", null, 1L, 1L, new BigDecimal("2"), null, null));
        assertEquals("Resma carta", r.nombre());
        assertEquals(new BigDecimal("3.0000"), r.stockTotal());
    }

    @Test
    void sinMovimientosSiPuedeCambiarLaUnidad() {
        when(movimientos.existsByProductoId(10L)).thenReturn(false);
        var r = productoService.actualizar(10L,
                new ProductoUpdateRequest("PAP-001", "Resma", null, 1L, 2L, BigDecimal.ZERO, null, null));
        assertEquals("DOC", r.unidadMedida().codigo());
    }

    @Test
    void codigoDeOtroProductoSeRechazaAlEditar() {
        when(productos.existsByCodigoIgnoreCaseAndIdNot("PAP-009", 10L)).thenReturn(true);
        assertEquals("CODIGO_DUPLICADO", assertThrows(NegocioException.class, () -> productoService.actualizar(10L,
                new ProductoUpdateRequest("pap-009", "Resma", null, 1L, 1L, BigDecimal.ZERO, null, null))).getCodigo());
        verifyNoInteractions(auditoria);
    }

    @Test
    void listadoUsaUnaSolaConsultaDeTotales() {
        when(productos.bajoStockMinimo()).thenReturn(List.of(producto));
        when(stock.totalesDe(anyCollection())).thenReturn(List.of(total(10L, "3.0000")));
        assertEquals(new BigDecimal("3.0000"), productoService.alertasStockMinimo().get(0).stockTotal());
    }

    @Test
    void bodegaConStockNoSeDesactiva() {
        Bodega b = new Bodega();
        b.setId(1L);
        b.setNombre("Principal");
        when(bodegas.findWithSedeById(1L)).thenReturn(Optional.of(b));
        when(stock.existsByBodegaIdAndCantidadGreaterThan(1L, BigDecimal.ZERO)).thenReturn(true);

        assertEquals("BODEGA_CON_STOCK", assertThrows(NegocioException.class,
                () -> bodegaService.cambiarEstado(1L, false)).getCodigo());
        assertTrue(bodegaService.cambiarEstado(1L, true).activo()); // activar siempre se puede
    }

    @Test
    void laListaDeBodegasTraeElConteoDeProductosConExistencia() {
        Bodega a = new Bodega();
        a.setId(1L);
        a.setNombre("Principal");
        Bodega b = new Bodega();
        b.setId(2L);
        b.setNombre("Norte");
        when(bodegas.findByEmpresaIdOrderByNombreAsc(7L)).thenReturn(List.of(a, b));
        when(stock.productosConExistenciaPorBodega()).thenReturn(java.util.Collections.singletonList(new Object[] { 1L, 3L }));

        var lista = com.proyecto.supply_core.common.tenant.EmpresaContexto.como(7L, () -> bodegaService.listar(null));

        assertEquals(3L, lista.get(0).productosConExistencia());
        assertEquals(0L, lista.get(1).productosConExistencia()); // sin existencia no aparece en la consulta
    }

    @Test
    void elDetalleDeBodegaCuentaSusProductosConExistencia() {
        Bodega a = new Bodega();
        a.setId(1L);
        a.setNombre("Principal");
        when(bodegas.findWithSedeById(1L)).thenReturn(Optional.of(a));
        when(stock.productosConExistencia(1L)).thenReturn(5L);
        assertEquals(5L, bodegaService.obtener(1L).productosConExistencia());
    }

    private static UnidadMedida unidad(Long id, String codigo) {
        UnidadMedida u = new UnidadMedida();
        u.setId(id);
        u.setCodigo(codigo);
        u.setNombre(codigo);
        u.setMagnitud(Magnitud.CANTIDAD);
        u.setFactorConversionBase(BigDecimal.ONE);
        return u;
    }

    private static StockProductoBodegaRepository.TotalPorProducto total(Long id, String valor) {
        return new StockProductoBodegaRepository.TotalPorProducto() {
            @Override
            public Long getProductoId() {
                return id;
            }

            @Override
            public BigDecimal getTotal() {
                return new BigDecimal(valor);
            }
        };
    }

    // ------------------------------------------------------------- spec 043: código generado y edición

    @Test
    void sinCodigoArmaPrefijoDeLaCategoriaYElSiguienteConsecutivoLibre() {
        CategoriaProducto con = new CategoriaProducto();
        con.setId(5L);
        con.setNombre("Conexión eléctrica");
        when(categorias.findById(5L)).thenReturn(Optional.of(con));
        when(productos.codigosConPrefijo("CON")).thenReturn(List.of("CON-0001", "con-0007", "CON-ABC", "CON-0003-B"));
        // el 8 ya existe por otra vía: se toma el 9
        when(productos.existsByCodigoIgnoreCase("CON-0008")).thenReturn(true);
        when(productos.save(any())).thenAnswer(inv -> {
            Producto p = inv.getArgument(0);
            p.setId(12L);
            return p;
        });
        var r = productoService.crear(new ProductoRequest(null, "Conector", null, 5L, 1L, BigDecimal.ONE, null, null));
        assertEquals("CON-0009", r.codigo());
        // un código en blanco se trata como ausente
        var otra = productoService.crear(new ProductoRequest("  ", "Conector 2", null, 5L, 1L, BigDecimal.ONE, null, null));
        assertEquals("CON-0009", otra.codigo());
    }

    @Test
    void laPrimeraVezEmpiezaEnCeroCeroCeroUno() {
        when(productos.codigosConPrefijo("PAP")).thenReturn(List.of());
        when(productos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertEquals("PAP-0001", productoService.crear(new ProductoRequest(null, "Resma", null, 1L, 1L,
                BigDecimal.ONE, null, null)).codigo());
    }

    @Test
    void elPrefijoQuitaTildesEspaciosYSimbolosYCompletaConX() {
        assertEquals("ELE", ProductoService.prefijoCategoria("Eléctricos"));
        assertEquals("CON", ProductoService.prefijoCategoria("  conexión"));
        assertEquals("AIR", ProductoService.prefijoCategoria("1-A i r e"));
        assertEquals("ABX", ProductoService.prefijoCategoria("A/B"));
        assertEquals("XXX", ProductoService.prefijoCategoria("123"));
        assertEquals("NIN", ProductoService.prefijoCategoria("Niñez"));
        // el código armado cumple el patrón de ProductoRequest
        assertTrue("CON-0001".matches("^[A-Za-z0-9._-]{1,50}$"));
    }

    @Test
    void conCodigoEscritoSeRespetaYNoSeConsultaElConsecutivo() {
        when(productos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertEquals("MI-COD", productoService.crear(new ProductoRequest("mi-cod", "Resma", null, 1L, 1L,
                BigDecimal.ONE, null, null)).codigo());
        org.mockito.Mockito.verify(productos, org.mockito.Mockito.never()).codigosConPrefijo(any());
    }

    @Test
    void editarConservaLaCategoriaYLaUnidadAunqueEstenInactivasPeroNoDejaCambiarAUnaInactiva() {
        producto.getCategoria().setActivo(false);
        und.setActivo(false);
        // mismas categoría y unidad (ahora inactivas): se puede corregir el nombre
        var r = productoService.actualizar(10L,
                new ProductoUpdateRequest("PAP-001", "Resma carta", null, 1L, 1L, BigDecimal.ONE, null, null));
        assertEquals("Resma carta", r.nombre());
        // pasar a otra categoría inactiva se rechaza
        CategoriaProducto inactiva = new CategoriaProducto();
        inactiva.setId(3L);
        inactiva.setActivo(false);
        when(categorias.findById(3L)).thenReturn(Optional.of(inactiva));
        assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class, () -> productoService
                .actualizar(10L, new ProductoUpdateRequest("PAP-001", "Resma", null, 3L, 1L, BigDecimal.ONE, null, null)));
    }

    @Test
    void editarUnProductoGeneralPropagaYUnaVarianteNoPuedeCambiarLoHeredado() {
        CategoriaProducto otra = new CategoriaProducto();
        otra.setId(2L);
        otra.setNombre("Otra");
        when(categorias.findById(2L)).thenReturn(Optional.of(otra));
        // variante: hereda categoría y unidad de su producto general
        Producto general = new Producto();
        general.setId(20L);
        general.setCodigo("GEN-1");
        general.setNombre("General");
        general.setCategoria(producto.getCategoria());
        general.setUnidadMedida(und);
        general.setEsAgrupador(true);
        Producto variante = new Producto();
        variante.setId(21L);
        variante.setCodigo("GEN-1-R");
        variante.setNombre("General · Rojo");
        variante.setCategoria(producto.getCategoria());
        variante.setUnidadMedida(und);
        variante.setAgrupador(general);
        variante.setCombinacion("{\"Color\":\"Rojo\"}");
        when(productos.findWithRelacionesById(21L)).thenReturn(Optional.of(variante));
        when(stock.totalDeProducto(21L)).thenReturn(BigDecimal.ZERO);
        var ok = productoService.actualizar(21L,
                new ProductoUpdateRequest("GEN-1-R", "ignorado", null, 1L, 1L, new BigDecimal("3"), null, null));
        assertEquals("GEN-1-R", ok.codigo());
        assertEquals("VARIANTE_HEREDA", assertThrows(NegocioException.class, () -> productoService.actualizar(21L,
                new ProductoUpdateRequest("GEN-1-R", "x", null, 2L, 1L, BigDecimal.ONE, null, null))).getCodigo());
        // producto general: cambia su nombre y no queda con stock propio
        when(productos.findWithRelacionesById(20L)).thenReturn(Optional.of(general));
        when(stock.totalesDeAgrupadores(any())).thenReturn(List.of());
        when(productos.findByAgrupadorIdOrderByCodigo(20L)).thenReturn(List.of(variante));
        var g = productoService.actualizar(20L,
                new ProductoUpdateRequest("GEN-1", "General nuevo", null, 1L, 1L, new BigDecimal("9"), null, null));
        assertEquals("General nuevo", g.nombre());
        assertEquals(0, BigDecimal.ZERO.compareTo(g.stockMinimo()));
    }
}
