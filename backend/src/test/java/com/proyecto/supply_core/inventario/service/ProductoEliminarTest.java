package com.proyecto.supply_core.inventario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.entity.CategoriaProducto;
import com.proyecto.supply_core.catalogo.entity.UnidadMedida;
import com.proyecto.supply_core.catalogo.repository.CategoriaProductoRepository;
import com.proyecto.supply_core.catalogo.repository.UnidadMedidaRepository;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.service.DocumentosAbiertosService;
import com.proyecto.supply_core.inventario.dto.ProductoResponse;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.entity.ProductoPresentacion;
import com.proyecto.supply_core.inventario.repository.MovimientoInventarioRepository;
import com.proyecto.supply_core.inventario.repository.ProductoPresentacionRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.StockProductoBodegaRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.entity.Usuario;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/** Spec 046: eliminar y restaurar productos (borrado lógico) con sus reglas, todo o nada. */
class ProductoEliminarTest {

    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final StockProductoBodegaRepository stock = mock(StockProductoBodegaRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final DocumentosAbiertosService documentos = mock(DocumentosAbiertosService.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final ProductoPresentacionRepository presentaciones = mock(ProductoPresentacionRepository.class);
    private final ProductoService servicio = new ProductoService(productos, mock(CategoriaProductoRepository.class),
            mock(UnidadMedidaRepository.class), stock, mock(MovimientoInventarioRepository.class), auditoria, null,
            null, documentos, usuarios, presentaciones);

    private Usuario yo;

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(3L, "dueno@x.com", "Dueño", Set.of("ADMIN_SISTEMA"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        yo = new Usuario();
        yo.setId(3L);
        yo.setNombreCompleto("Dueño");
        when(usuarios.getReferenceById(3L)).thenReturn(yo);
        when(stock.totalDeProducto(anyLong())).thenReturn(BigDecimal.ZERO);
        when(documentos.deProductos(any())).thenReturn(List.of());
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private Producto producto(Long id, String codigo) {
        CategoriaProducto cat = new CategoriaProducto();
        cat.setId(1L);
        cat.setNombre("Eléctrico");
        UnidadMedida und = new UnidadMedida();
        und.setId(1L);
        und.setCodigo("UND");
        und.setNombre("Unidad");
        und.setMagnitud(com.proyecto.supply_core.catalogo.enums.Magnitud.CANTIDAD);
        und.setFactorConversionBase(BigDecimal.ONE);
        Producto p = new Producto();
        p.setId(id);
        p.setCodigo(codigo);
        p.setNombre("Producto " + codigo);
        p.setCategoria(cat);
        p.setUnidadMedida(und);
        when(productos.findWithRelacionesById(id)).thenReturn(Optional.of(p));
        return p;
    }

    private String codigoDe(Runnable accion) {
        return assertThrows(NegocioException.class, accion::run).getCodigo();
    }

    @Test
    void eliminaElProductoLoDesactivaYGuardaQuienYCuando() {
        Producto p = producto(10L, "CAB-1");

        ProductoResponse r = servicio.eliminar(10L);

        assertNotNull(p.getEliminadoEn());
        assertEquals(yo, p.getEliminadoPor());
        assertFalse(p.isActivo());
        assertNotNull(r.eliminadoEn());
        assertEquals("Dueño", r.eliminadoPor());
        verify(auditoria).exito(eq(AccionAuditoria.PRODUCTO_ELIMINAR), eq(EntidadAuditada.PRODUCTO), eq(10L),
                org.mockito.ArgumentMatchers.contains("CAB-1"));
    }

    @Test
    void conStockNoSeElimina() {
        Producto p = producto(10L, "CAB-1");
        when(stock.totalDeProducto(10L)).thenReturn(new BigDecimal("2.5000"));

        assertEquals("PRODUCTO_CON_STOCK", codigoDe(() -> servicio.eliminar(10L)));

        assertNull(p.getEliminadoEn());
        assertTrue(p.isActivo());
        verify(auditoria, never()).exito(any(), any(), any(), anyString());
    }

    @Test
    void conDocumentosAbiertosNoSeEliminaYElMensajeNombraElDocumento() {
        Producto p = producto(10L, "CAB-1");
        when(documentos.deProductos(List.of(10L))).thenReturn(List.of("Orden OC-0007", "Solicitud SC-0003"));

        NegocioException ex = assertThrows(NegocioException.class, () -> servicio.eliminar(10L));

        assertEquals("PRODUCTO_CON_DOCUMENTOS_ABIERTOS", ex.getCodigo());
        assertTrue(ex.getMessage().contains("Orden OC-0007") && ex.getMessage().contains("Solicitud SC-0003"));
        assertNull(p.getEliminadoEn());
    }

    @Test
    void elProductoDeEnvioDeDomiciliosEsDelSistema() {
        Producto p = producto(10L, "ENVIO");

        assertEquals("PRODUCTO_DEL_SISTEMA", codigoDe(() -> servicio.eliminar(10L)));

        assertNull(p.getEliminadoEn());
    }

    @Test
    void unProductoYaEliminadoNoSeEliminaDeNuevo() {
        Producto p = producto(10L, "CAB-1");
        p.setEliminadoEn(LocalDateTime.now());

        assertEquals("PRODUCTO_YA_ELIMINADO", codigoDe(() -> servicio.eliminar(10L)));
    }

    @Test
    void unProductoDeOtraEmpresaNoSeEncuentra() {
        when(productos.findWithRelacionesById(99L)).thenReturn(Optional.empty());

        assertThrows(NoEncontradoException.class, () -> servicio.eliminar(99L));
        assertThrows(NoEncontradoException.class, () -> servicio.restaurar(99L));
    }

    @Test
    void elAgrupadorSeEliminaConSusVariantes() {
        Producto general = producto(10L, "TOR");
        general.setEsAgrupador(true);
        Producto v1 = producto(11L, "TOR-1");
        Producto v2 = producto(12L, "TOR-2");
        v1.setAgrupador(general);
        v2.setAgrupador(general);
        when(productos.findByAgrupadorIdOrderByCodigo(10L)).thenReturn(List.of(v1, v2));

        servicio.eliminar(10L);

        for (Producto p : List.of(general, v1, v2)) {
            assertNotNull(p.getEliminadoEn(), p.getCodigo());
            assertFalse(p.isActivo());
        }
        assertEquals(general.getEliminadoEn(), v1.getEliminadoEn());
        verify(documentos).deProductos(List.of(10L, 11L, 12L));
    }

    @Test
    void siUnaVarianteTieneStockNoSeEliminaNingunaDeLasDemas() {
        Producto general = producto(10L, "TOR");
        general.setEsAgrupador(true);
        Producto v1 = producto(11L, "TOR-1");
        Producto v2 = producto(12L, "TOR-2");
        when(productos.findByAgrupadorIdOrderByCodigo(10L)).thenReturn(List.of(v1, v2));
        when(stock.totalDeProducto(12L)).thenReturn(BigDecimal.ONE);

        assertEquals("PRODUCTO_CON_STOCK", codigoDe(() -> servicio.eliminar(10L)));

        for (Producto p : List.of(general, v1, v2)) {
            assertNull(p.getEliminadoEn(), p.getCodigo());
            assertTrue(p.isActivo() || p == general);
        }
    }

    @Test
    void siUnaVarianteEstaEnUnDocumentoAbiertoNoSeEliminaNada() {
        Producto general = producto(10L, "TOR");
        general.setEsAgrupador(true);
        Producto v1 = producto(11L, "TOR-1");
        when(productos.findByAgrupadorIdOrderByCodigo(10L)).thenReturn(List.of(v1));
        when(documentos.deProductos(List.of(10L, 11L))).thenReturn(List.of("Despacho DE-0001"));

        assertEquals("PRODUCTO_CON_DOCUMENTOS_ABIERTOS", codigoDe(() -> servicio.eliminar(10L)));

        assertNull(general.getEliminadoEn());
        assertNull(v1.getEliminadoEn());
    }

    @Test
    void unaVarianteSolaSePuedeEliminar() {
        Producto general = producto(10L, "TOR");
        general.setEsAgrupador(true);
        Producto v1 = producto(11L, "TOR-1");
        v1.setAgrupador(general);

        servicio.eliminar(11L);

        assertNotNull(v1.getEliminadoEn());
        assertNull(general.getEliminadoEn());
    }

    @Test
    void activarOEditarUnProductoEliminadoDaConflicto() {
        Producto p = producto(10L, "CAB-1");
        p.setEliminadoEn(LocalDateTime.now());
        p.setActivo(false);

        assertEquals("PRODUCTO_ELIMINADO", codigoDe(() -> servicio.cambiarEstado(10L, true)));
        assertEquals("PRODUCTO_ELIMINADO", codigoDe(() -> servicio.cambiarEstado(10L, false)));
        assertFalse(p.isActivo());
    }

    @Test
    void restauraLimpiaLaMarcaYLoActiva() {
        Producto p = producto(10L, "CAB-1");
        p.setEliminadoEn(LocalDateTime.now());
        p.setEliminadoPor(yo);
        p.setActivo(false);

        ProductoResponse r = servicio.restaurar(10L);

        assertNull(p.getEliminadoEn());
        assertNull(p.getEliminadoPor());
        assertTrue(p.isActivo());
        assertNull(r.eliminadoEn());
        verify(auditoria).exito(eq(AccionAuditoria.PRODUCTO_RESTAURAR), eq(EntidadAuditada.PRODUCTO), eq(10L),
                org.mockito.ArgumentMatchers.contains("CAB-1"));
    }

    @Test
    void restaurarUnoQueNoEstaEliminadoDaConflicto() {
        producto(10L, "CAB-1");

        assertEquals("PRODUCTO_NO_ELIMINADO", codigoDe(() -> servicio.restaurar(10L)));
    }

    @Test
    void siOtroProductoVigenteTomoElCodigoNoSeRestaura() {
        Producto p = producto(10L, "CAB-1");
        p.setEliminadoEn(LocalDateTime.now());
        p.setActivo(false);
        when(productos.existsByCodigoIgnoreCaseAndIdNot("CAB-1", 10L)).thenReturn(true);

        assertEquals("CODIGO_EN_USO", codigoDe(() -> servicio.restaurar(10L)));

        assertNotNull(p.getEliminadoEn());
        assertFalse(p.isActivo());
    }

    @Test
    void siUnaPresentacionTomoElCodigoDeBarrasDelProductoNoSeRestaura() {
        Producto p = producto(10L, "CAB-1");
        p.setEliminadoEn(LocalDateTime.now());
        p.setCodigoBarras("770123");
        when(presentaciones.codigoBarrasEnUsoPorPresentacion("770123")).thenReturn(true);

        assertEquals("CODIGO_EN_USO", codigoDe(() -> servicio.restaurar(10L)));

        assertNotNull(p.getEliminadoEn());
    }

    @Test
    void siUnProductoVigenteTomoElCodigoDeUnaPresentacionDelRestauradoNoSeRestaura() {
        Producto p = producto(10L, "CAB-1");
        p.setEliminadoEn(LocalDateTime.now());
        var caja = new ProductoPresentacion();
        caja.setNombre("Caja de 12");
        caja.setCodigoBarras("880456");
        when(presentaciones.findByProductoIdOrderByCantidadAscIdAsc(10L)).thenReturn(List.of(caja));
        when(productos.existsByCodigoBarras("880456")).thenReturn(true);

        assertEquals("CODIGO_EN_USO", codigoDe(() -> servicio.restaurar(10L)));

        assertNotNull(p.getEliminadoEn());
    }

    @Test
    void siOtroProductoVigenteTomoElCodigoDeBarrasNoSeRestaura() {
        Producto p = producto(10L, "CAB-1");
        p.setEliminadoEn(LocalDateTime.now());
        p.setCodigoBarras("770123");
        when(productos.existsByCodigoBarrasAndIdNot("770123", 10L)).thenReturn(true);

        assertEquals("CODIGO_EN_USO", codigoDe(() -> servicio.restaurar(10L)));
    }

    @Test
    void elAgrupadorRestauraSoloLasVariantesQueSeEliminaronConEl() {
        LocalDateTime junto = LocalDateTime.of(2026, 12, 2, 10, 0);
        Producto general = producto(10L, "TOR");
        general.setEsAgrupador(true);
        general.setEliminadoEn(junto);
        general.setActivo(false);
        Producto conEl = producto(11L, "TOR-1");
        conEl.setEliminadoEn(junto);
        conEl.setActivo(false);
        Producto antes = producto(12L, "TOR-2");
        antes.setEliminadoEn(junto.minusDays(5));
        antes.setActivo(false);
        when(productos.findEliminadasByAgrupadorId(10L)).thenReturn(List.of(conEl, antes));

        servicio.restaurar(10L);

        assertNull(general.getEliminadoEn());
        assertNull(conEl.getEliminadoEn());
        assertTrue(conEl.isActivo());
        assertNotNull(antes.getEliminadoEn());
    }


    @Test
    void siUnaVarianteRepiteLaCombinacionDeUnaVigenteNoSeRestauraNada() {
        LocalDateTime junto = LocalDateTime.of(2026, 12, 2, 10, 0);
        Producto general = producto(10L, "TOR");
        general.setEsAgrupador(true);
        Producto eliminada = producto(11L, "TOR-1");
        eliminada.setAgrupador(general);
        eliminada.setCombinacion("{\"Medida\":\"1/2\"}");
        eliminada.setEliminadoEn(junto);
        eliminada.setActivo(false);
        Producto vigente = producto(12L, "TOR-9");
        vigente.setAgrupador(general);
        vigente.setCombinacion("{\"Medida\":\"1/2\"}");
        when(productos.findByAgrupadorIdOrderByCodigo(10L)).thenReturn(List.of(vigente));

        NegocioException ex = assertThrows(NegocioException.class, () -> servicio.restaurar(11L));

        assertEquals("COMBINACION_EN_USO", ex.getCodigo());
        assertTrue(ex.getMessage().contains("TOR-9"));
        assertNotNull(eliminada.getEliminadoEn());
        assertFalse(eliminada.isActivo());
        verify(auditoria, never()).exito(any(), any(), any(), anyString());
    }

    @Test
    void unaVarianteConCombinacionLibreSiSeRestaura() {
        Producto general = producto(10L, "TOR");
        Producto eliminada = producto(11L, "TOR-1");
        eliminada.setAgrupador(general);
        eliminada.setCombinacion("{\"Medida\":\"1/2\"}");
        eliminada.setEliminadoEn(LocalDateTime.now());
        Producto vigente = producto(12L, "TOR-9");
        vigente.setAgrupador(general);
        vigente.setCombinacion("{\"Medida\":\"3/4\"}");
        when(productos.findByAgrupadorIdOrderByCodigo(10L)).thenReturn(List.of(vigente));

        servicio.restaurar(11L);

        assertNull(eliminada.getEliminadoEn());
    }
    @Test
    void unaVarianteNoSeRestauraSiSuProductoGeneralSigueEliminado() {
        Producto general = producto(10L, "TOR");
        general.setEliminadoEn(LocalDateTime.now());
        Producto v1 = producto(11L, "TOR-1");
        v1.setAgrupador(general);
        v1.setEliminadoEn(LocalDateTime.now());

        assertEquals("PRODUCTO_AGRUPADOR_ELIMINADO", codigoDe(() -> servicio.restaurar(11L)));
    }

    @Test
    void elListadoNormalNoPideEliminadosYElPanelSi() {
        when(productos.buscar(any(), any(), any(), any(), any(), eq(false), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        when(productos.buscar(any(), any(), any(), any(), any(), eq(true), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        var pagina = org.springframework.data.domain.PageRequest.of(0, 20);

        servicio.buscar(null, null, null, null, null, pagina);
        servicio.buscar(null, null, null, null, null, true, pagina);

        verify(productos).buscar(any(), any(), any(), any(), any(), eq(false), any());
        verify(productos).buscar(any(), any(), any(), any(), any(), eq(true), any());
    }
}
