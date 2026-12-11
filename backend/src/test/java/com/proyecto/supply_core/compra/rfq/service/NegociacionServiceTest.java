package com.proyecto.supply_core.compra.rfq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.catalogo.entity.UnidadMedida;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService;
import com.proyecto.supply_core.compra.cotizacion.entity.Cotizacion;
import com.proyecto.supply_core.compra.cotizacion.entity.CotizacionLinea;
import com.proyecto.supply_core.compra.cotizacion.enums.EstadoCotizacion;
import com.proyecto.supply_core.compra.cotizacion.repository.CotizacionRepository;
import com.proyecto.supply_core.compra.rfq.dto.PrecioLineaRequest;
import com.proyecto.supply_core.compra.rfq.entity.Rfq;
import com.proyecto.supply_core.compra.rfq.entity.RfqChecklist;
import com.proyecto.supply_core.compra.rfq.entity.RfqLinea;
import com.proyecto.supply_core.compra.rfq.enums.EstadoRfq;
import com.proyecto.supply_core.compra.rfq.repository.RfqChecklistRepository;
import com.proyecto.supply_core.compra.rfq.repository.RfqRepository;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/** Precios internos, ofertas sobre el máximo y checklist de negociación (spec 059, parte D). */
class NegociacionServiceTest {

    private final RfqRepository rfqs = mock(RfqRepository.class);
    private final RfqChecklistRepository checklists = mock(RfqChecklistRepository.class);
    private final CotizacionRepository cotizaciones = mock(CotizacionRepository.class);
    private final ClasificacionService clasificacion = mock(ClasificacionService.class);
    private final ChecklistNegociacionService plantilla = mock(ChecklistNegociacionService.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final NegociacionService service = new NegociacionService(rfqs, checklists, cotizaciones, clasificacion,
            plantilla, auditoria);

    private Rfq rfq;
    private RfqLinea linea;

    @BeforeEach
    void preparar() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(30L, "c@x.com", "Comprador", Set.of("COMPRADOR"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        Producto producto = new Producto();
        producto.setId(100L);
        producto.setCodigo("CEM-01");
        producto.setNombre("Cemento");
        UnidadMedida und = new UnidadMedida();
        und.setId(1L);
        und.setCodigo("UND");
        linea = new RfqLinea();
        linea.setId(11L);
        linea.setProducto(producto);
        linea.setUnidadMedida(und);
        linea.setCantidad(new BigDecimal("10"));
        rfq = new Rfq();
        rfq.setId(9L);
        rfq.setConsecutivo("RFQ-000009");
        rfq.setEstado(EstadoRfq.BORRADOR);
        rfq.agregarLinea(linea);
        when(rfqs.bloquear(9L)).thenReturn(Optional.of(rfq));
        when(rfqs.findWithDetalleById(9L)).thenReturn(Optional.of(rfq));
        when(rfqs.findById(9L)).thenReturn(Optional.of(rfq));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static BigDecimal n(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    @Test
    void fijaYBorraPreciosEnBorradorYAbiertaYLosAudita() {
        var r = service.fijarPrecios(9L, List.of(new PrecioLineaRequest(11L, n("90"), n("100"))));

        assertEquals(n("90"), r.lineas().get(0).precioObjetivo());
        assertEquals(n("100"), r.lineas().get(0).precioMaximo());
        assertTrue(r.editable());
        verify(auditoria).exito(eq(AccionAuditoria.RFQ_PRECIOS_INTERNOS), any(), eq(9L), any());

        rfq.setEstado(EstadoRfq.ABIERTA);
        var borrado = service.fijarPrecios(9L, List.of(new PrecioLineaRequest(11L, null, null)));
        assertNull(borrado.lineas().get(0).precioMaximo());
    }

    @Test
    void conLaRfqCerradaLosPreciosNoCambian() {
        for (EstadoRfq estado : List.of(EstadoRfq.CERRADA, EstadoRfq.ADJUDICADA, EstadoRfq.CANCELADA)) {
            rfq.setEstado(estado);
            var ex = assertThrows(NegocioException.class,
                    () -> service.fijarPrecios(9L, List.of(new PrecioLineaRequest(11L, n("90"), n("100")))));
            assertEquals("RFQ_PRECIOS_CERRADOS", ex.getCodigo());
        }
        assertNull(linea.getPrecioMaximo());
    }

    @Test
    void elObjetivoNoPuedePasarElMaximo() {
        var ex = assertThrows(NegocioException.class,
                () -> service.fijarPrecios(9L, List.of(new PrecioLineaRequest(11L, n("101"), n("100")))));
        assertEquals("PRECIO_OBJETIVO_SOBRE_MAXIMO", ex.getCodigo());
        // objetivo igual al máximo sí se permite
        service.fijarPrecios(9L, List.of(new PrecioLineaRequest(11L, n("100"), n("100"))));
    }

    @Test
    void precioCeroONegativoOConMasDeCuatroDecimalesSeRechaza() {
        assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.fijarPrecios(9L, List.of(new PrecioLineaRequest(11L, n("0"), null))));
        assertThrows(com.proyecto.supply_core.common.exception.ParametroInvalidoException.class,
                () -> service.fijarPrecios(9L, List.of(new PrecioLineaRequest(11L, null, n("10.00001")))));
    }

    @Test
    void unaLineaDeOtraRfqEs404() {
        assertThrows(NoEncontradoException.class,
                () -> service.fijarPrecios(9L, List.of(new PrecioLineaRequest(999L, n("90"), n("100")))));
        verify(auditoria, never()).exito(any(), any(), any(), any());
    }

    private Cotizacion cotizacion(Long proveedorId, String nombre, String normalizado) {
        Proveedor p = new Proveedor();
        p.setId(proveedorId);
        p.setRazonSocial(nombre);
        Cotizacion c = new Cotizacion();
        c.setProveedor(p);
        c.setEstado(EstadoCotizacion.ENVIADA);
        CotizacionLinea cl = new CotizacionLinea();
        cl.setRfqLinea(linea);
        cl.setPrecioUnitarioNormalizado(n(normalizado));
        c.getLineas().add(cl);
        return c;
    }

    @Test
    void lasOfertasSobreElMaximoSoloSeCalculanConLaRfqCerradaYConLaDiferenciaCorrecta() {
        linea.setPrecioMaximo(n("100"));
        when(cotizaciones.findByRfq_IdAndEstadoNotOrderByEnviadoEnAsc(9L, EstadoCotizacion.BORRADOR))
                .thenReturn(List.of(cotizacion(1L, "Barato SAS", "99.9999"), cotizacion(2L, "Justo SAS", "100"),
                        cotizacion(3L, "Caro SAS", "112.5"), cotizacion(4L, "Carísimo SAS", "130.3333")));

        // abierta: el sobre sigue cerrado, no se calcula nada
        rfq.setEstado(EstadoRfq.ABIERTA);
        assertTrue(service.obtener(9L).lineas().get(0).ofertasSobreMaximo().isEmpty());
        verify(cotizaciones, never()).findByRfq_IdAndEstadoNotOrderByEnviadoEnAsc(any(), any());

        rfq.setEstado(EstadoRfq.CERRADA);
        var ofertas = service.obtener(9L).lineas().get(0).ofertasSobreMaximo();

        assertEquals(2, ofertas.size());
        assertEquals("Carísimo SAS", ofertas.get(0).proveedor()); // la más cara primero
        assertEquals(n("30.33"), ofertas.get(0).diferenciaPct()); // (130,3333 − 100) / 100 × 100
        assertEquals("Caro SAS", ofertas.get(1).proveedor());
        assertEquals(n("12.50"), ofertas.get(1).diferenciaPct());
        assertFalse(service.obtener(9L).editable());
    }

    @Test
    void sinPrecioMaximoNoHayOfertasSobreElMaximo() {
        when(cotizaciones.findByRfq_IdAndEstadoNotOrderByEnviadoEnAsc(9L, EstadoCotizacion.BORRADOR))
                .thenReturn(List.of(cotizacion(3L, "Caro SAS", "500")));
        rfq.setEstado(EstadoRfq.ADJUDICADA);

        assertTrue(service.obtener(9L).lineas().get(0).ofertasSobreMaximo().isEmpty());
    }

    @Test
    void crearChecklistCopiaGeneralesYLosDelCuadranteMasCritico() {
        when(clasificacion.cuadrantesDe(any())).thenReturn(Map.of(100L, Cuadrante.RUTINARIO, 101L, Cuadrante.ESTRATEGICO));
        when(plantilla.itemsPara(Optional.of(Cuadrante.ESTRATEGICO))).thenReturn(List.of("General A", "General B",
                "Del estratégico"));

        service.crearChecklist(rfq);

        ArgumentCaptor<RfqChecklist> items = ArgumentCaptor.forClass(RfqChecklist.class);
        verify(checklists, org.mockito.Mockito.times(3)).save(items.capture());
        assertEquals(List.of("General A", "General B", "Del estratégico"),
                items.getAllValues().stream().map(RfqChecklist::getItem).toList());
        assertEquals(List.of(1, 2, 3), items.getAllValues().stream().map(RfqChecklist::getOrden).toList());
        assertEquals(9L, items.getAllValues().get(0).getRfqId());
    }

    @Test
    void sinProductosClasificadosSoloLosGenerales() {
        when(clasificacion.cuadrantesDe(any())).thenReturn(Map.of());
        when(plantilla.itemsPara(Optional.empty())).thenReturn(List.of("General A", "General B"));

        service.crearChecklist(rfq);

        verify(checklists, org.mockito.Mockito.times(2)).save(any());
        verify(plantilla).itemsPara(Optional.empty());
    }

    @Test
    void siYaTieneChecklistNoLoCopiaDeNuevo() {
        when(checklists.existsByRfqId(9L)).thenReturn(true);

        service.crearChecklist(rfq);

        verify(checklists, never()).save(any());
    }

    @Test
    void marcarGuardaQuienYCuandoYAlDesmarcarLoLimpia() {
        RfqChecklist item = new RfqChecklist(9L, "Fijar el precio objetivo", 1);
        when(checklists.findByIdAndRfqId(5L, 9L)).thenReturn(Optional.of(item));

        var marcado = service.marcar(9L, 5L, true);
        assertTrue(marcado.cumplido());
        assertEquals(30L, marcado.usuarioId());
        assertTrue(marcado.marcadoEn() != null);

        var desmarcado = service.marcar(9L, 5L, false);
        assertFalse(desmarcado.cumplido());
        assertNull(desmarcado.usuarioId());
        assertNull(desmarcado.marcadoEn());
    }

    @Test
    void unItemDeOtraRfqEs404YUnaRfqCanceladaNoSeMarca() {
        when(checklists.findByIdAndRfqId(5L, 9L)).thenReturn(Optional.empty());
        assertThrows(NoEncontradoException.class, () -> service.marcar(9L, 5L, true));

        rfq.setEstado(EstadoRfq.CANCELADA);
        assertEquals("RFQ_CANCELADA", assertThrows(NegocioException.class, () -> service.marcar(9L, 5L, true)).getCodigo());
    }
}
