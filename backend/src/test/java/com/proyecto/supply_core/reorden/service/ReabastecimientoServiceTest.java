package com.proyecto.supply_core.reorden.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.compra.clasificacion.dto.ClaseAbcXyz;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.service.ClasificacionService;
import com.proyecto.supply_core.compra.solicitud.service.SolicitudService;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.contrato.entity.Contrato;
import com.proyecto.supply_core.contrato.repository.ContratoRepository;
import com.proyecto.supply_core.empresa.dto.EmpresaResponse;
import com.proyecto.supply_core.empresa.service.EmpresaService;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.inventario.repository.ProductoSedeRepository;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.reorden.dto.ReabastecimientoItem;
import com.proyecto.supply_core.reorden.enums.EstadoReabastecimiento;
import com.proyecto.supply_core.reorden.repository.ReordenRepository;
import com.proyecto.supply_core.reporte.dto.ClaseRotacion;
import com.proyecto.supply_core.reporte.dto.RotacionItem;
import com.proyecto.supply_core.reporte.dto.RotacionResponse;
import com.proyecto.supply_core.reporte.service.RotacionService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Plan de reabastecimiento con la clasificación ABC-XYZ (spec 058-B), con mocks y un reloj fijo: hoy es el miércoles
 * 18 de noviembre de 2026; la empresa tiene plazo de 6 días hábiles, seguridad de 3 y cobertura de 30.
 */
class ReabastecimientoServiceTest {

    static final LocalDate HOY = LocalDate.of(2026, 11, 18);
    static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-18T15:00:00Z"), ZoneOffset.UTC);

    final RotacionService rotacion = mock(RotacionService.class);
    final ProductoRepository productos = mock(ProductoRepository.class);
    final ReordenService reordenService = mock(ReordenService.class);
    final ReordenRepository reordenRepository = mock(ReordenRepository.class);
    final EmpresaService empresaService = mock(EmpresaService.class);
    final SolicitudService solicitudService = mock(SolicitudService.class);
    final AuditoriaService auditoria = mock(AuditoriaService.class);
    final ProductoSedeRepository sedes = mock(ProductoSedeRepository.class);
    final ClasificacionService clasificacion = mock(ClasificacionService.class);
    final ContratoRepository contratos = mock(ContratoRepository.class);
    final ReabastecimientoService servicio = new ReabastecimientoService(rotacion, productos, reordenService,
            reordenRepository, empresaService, solicitudService, auditoria, sedes, clasificacion, contratos, RELOJ);

    @BeforeEach
    void preparar() {
        when(empresaService.obtener()).thenReturn(new EmpresaResponse(1L, "Demo", "900", null, "COP", null, null, null,
                24, null, "demo", 6, 3, 30, false, null, "Demo", null, null, null, null, false));
        when(reordenService.porRecibir(any(), any())).thenReturn(Map.of());
        when(reordenService.enSolicitudes(any())).thenReturn(Map.of());
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    /** Pone una sesión con el rol dado (los permisos salen de los roles, como en las migraciones). */
    static void sesion(String rol) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO, new UsuarioAutenticado(9L, "u@x.com", "U", Set.of(rol), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    /** Producto con consumo de 1 por día (90 en 90 días), stock 100 y sobre su mínimo. */
    static RotacionItem fila(long id, String stock, String salidas) {
        return new RotacionItem(id, "P-" + id, "Producto " + id, "Cat", "UND", new BigDecimal(stock), BigDecimal.ZERO,
                new BigDecimal(salidas), BigDecimal.ZERO, BigDecimal.ONE, null, null, null, null, null,
                ClaseRotacion.MEDIA, false);
    }

    static Producto producto(long id, Integer diasSeguridad) {
        Producto p = new Producto();
        p.setId(id);
        p.setDiasSeguridad(diasSeguridad);
        return p;
    }

    private void datos(List<RotacionItem> filas, Producto... ps) {
        when(rotacion.rotacion(any(), any(), any(), any())).thenReturn(new RotacionResponse(HOY.minusDays(89), HOY, 90,
                null, filas));
        when(productos.findAllById(any())).thenReturn(List.of(ps));
    }

    private ReabastecimientoItem item(long id) {
        return servicio.plan().items().stream().filter(i -> i.productoId() == id).findFirst().orElseThrow();
    }

    @Test
    void laSeguridadPorClaseSeAplicaYLosDiasPropiosDelProductoNoCambianAunqueSeaAZ() {
        sesion("COMPRADOR");
        datos(List.of(fila(1, "100", "90"), fila(2, "100", "90")), producto(1, null), producto(2, 1));
        when(clasificacion.clasesDe(any())).thenReturn(Map.of(1L, new ClaseAbcXyz("A", "Z"), 2L, new ClaseAbcXyz("A", "Z")));
        when(clasificacion.cuadrantesDe(any())).thenReturn(Map.of());

        assertEquals(6, item(1).diasSeguridad());   // defecto 3 x 2 por ser AZ
        assertEquals(1, item(2).diasSeguridad());   // días propios: mandan
    }

    @Test
    void sinClasificacionVigenteSaleIgualQueHoy() {
        sesion("COMPRADOR");
        datos(List.of(fila(1, "100", "90")), producto(1, null));
        when(clasificacion.clasesDe(any())).thenReturn(Map.of());
        when(clasificacion.cuadrantesDe(any())).thenReturn(Map.of());

        ReabastecimientoItem i = item(1);

        assertEquals(3, i.diasSeguridad());
        assertFalse(i.bajoPedido());
        assertNull(i.claseAbc());
        assertNull(i.claseXyz());
        assertNull(i.cuadrante());
        assertEquals(EstadoReabastecimiento.OK, i.estado());
    }

    @Test
    void conKraljicVerLasEtiquetasLlegan() {
        sesion("COMPRADOR");
        datos(List.of(fila(1, "100", "90")), producto(1, null));
        when(clasificacion.clasesDe(any())).thenReturn(Map.of(1L, new ClaseAbcXyz("A", "X")));
        when(clasificacion.cuadrantesDe(any())).thenReturn(Map.of(1L, Cuadrante.ESTRATEGICO));

        ReabastecimientoItem i = item(1);

        assertEquals("A", i.claseAbc());
        assertEquals("X", i.claseXyz());
        assertEquals("Estratégico", i.cuadrante());
    }

    @Test
    void sinKraljicVerLasEtiquetasVanNulasPeroLaSeguridadYElBajoPedidoSiSeAplican() {
        sesion("ALMACENISTA");   // tiene REABASTECIMIENTO_VER y no KRALJIC_VER
        datos(List.of(fila(1, "100", "90"), fila(2, "4", "90")), producto(1, null), producto(2, null));
        when(clasificacion.clasesDe(any())).thenReturn(Map.of(1L, new ClaseAbcXyz("A", "Z"), 2L, new ClaseAbcXyz("C", "Z")));

        ReabastecimientoItem az = item(1);
        ReabastecimientoItem cz = item(2);

        assertNull(az.claseAbc());
        assertNull(az.cuadrante());
        assertEquals(6, az.diasSeguridad());
        assertNull(cz.claseAbc());
        assertTrue(cz.bajoPedido());
        verify(clasificacion, never()).cuadrantesDe(any());
    }

    @Test
    void sinSesionComoEnLaTareaDelAvisoDiarioNoHayEtiquetasPeroSiCalculo() {
        // sin sesión: ninguna petición web en el hilo
        datos(List.of(fila(1, "100", "90")), producto(1, null));
        when(clasificacion.clasesDe(any())).thenReturn(Map.of(1L, new ClaseAbcXyz("A", "Y")));

        ReabastecimientoItem i = item(1);

        assertNull(i.claseAbc());
        assertEquals(5, i.diasSeguridad());   // AY: 3 x 1,5 hacia arriba
        verify(clasificacion, never()).cuadrantesDe(any());
    }

    @Test
    void unCzSeCompraBajoPedidoAunqueTengaDiasDeSeguridadPropios() {
        sesion("COMPRADOR");
        datos(List.of(fila(1, "5", "90")), producto(1, 4));
        when(clasificacion.clasesDe(any())).thenReturn(Map.of(1L, new ClaseAbcXyz("C", "Z")));
        when(clasificacion.cuadrantesDe(any())).thenReturn(Map.of());

        ReabastecimientoItem i = item(1);

        assertTrue(i.bajoPedido());
        assertEquals(4, i.diasSeguridad());
        // sin mínimo y sobre él: se pide solo cuando haya un pedido del cliente
        assertEquals(EstadoReabastecimiento.OK, i.estado());
        assertEquals(0, BigDecimal.ZERO.compareTo(i.cantidadSugerida()));
    }

    // ----------------------------------------------------------------- cronograma

    /** Fila con mínimo propio. */
    private static RotacionItem filaConMinimo(long id, String stock, String minimo, String salidas) {
        return new RotacionItem(id, "P-" + id, "Producto " + id, "Cat", "UND", new BigDecimal(stock),
                new BigDecimal(minimo), new BigDecimal(salidas), BigDecimal.ZERO, BigDecimal.ONE, null, null, null, null,
                null, ClaseRotacion.MEDIA, false);
    }

    private static Producto conCosto(long id, String promedio, String referencia) {
        Producto p = producto(id, null);
        p.setCostoPromedio(promedio == null ? null : new BigDecimal(promedio));
        p.setCostoReferencia(referencia == null ? null : new BigDecimal(referencia));
        return p;
    }

    /** Seguridad de 2 días hábiles: con 1 unidad por día el punto de pedido es 12 y el objetivo 42 (ver ReabastecimientoCalculoTest). */
    private void empresaConSeguridad2() {
        when(empresaService.obtener()).thenReturn(new EmpresaResponse(1L, "Demo", "900", null, "COP", null, null, null,
                24, null, "demo", 6, 2, 30, false, null, "Demo", null, null, null, null, false));
        when(clasificacion.clasesDe(any())).thenReturn(Map.of(5L, new ClaseAbcXyz("C", "Z")));
    }

    private static Contrato contrato(long id, String numero, LocalDate hasta) {
        Proveedor proveedor = new Proveedor();
        proveedor.setRazonSocial("Tech SAS");
        Contrato c = new Contrato();
        c.setId(id);
        c.setNumero(numero);
        c.setProveedor(proveedor);
        c.setVigenteHasta(hasta);
        return c;
    }

    @Test
    void elCronogramaReparteLasComprasPorMesCalculaElTotalYMarcaLoQueNoTieneCosto() {
        sesion("COMPRADOR");
        empresaConSeguridad2();
        datos(List.of(fila(1, "5", "90"),                 // URGENTE: se pide hoy, 42 - 5 = 37
                        fila(2, "50", "90"),              // OK: se pide en diciembre, 42 - 12 = 30
                        fila(3, "300", "90"),             // le alcanza hasta 2027: cae fuera de la ventana
                        fila(4, "50", "90"),              // igual que el 2 pero sin costo
                        filaConMinimo(5, "4", "10", "90")),    // CZ bajo el mínimo: faltan 6, hoy
                conCosto(1, "10", null), conCosto(2, null, "4.50"), conCosto(3, "1", null), conCosto(4, null, null),
                conCosto(5, "2", null));
        when(contratos.activosQueVencenEntre(HOY, LocalDate.of(2027, 1, 31)))
                .thenReturn(List.of(contrato(7L, "CT-7", LocalDate.of(2026, 12, 8))));

        var cronograma = servicio.cronograma(3);

        assertEquals(HOY, cronograma.hoy());
        assertEquals(List.of("2026-11", "2026-12", "2027-01"), cronograma.meses().stream().map(m -> m.mes()).toList());
        var noviembre = cronograma.meses().get(0);
        assertEquals(List.of(1L, 5L), noviembre.compras().stream().map(c -> c.productoId()).toList());   // por fecha y nombre
        assertEquals(EstadoReabastecimiento.URGENTE, noviembre.compras().get(0).estado());
        assertEquals(HOY, noviembre.compras().get(0).fecha());
        assertEquals(0, new BigDecimal("37").compareTo(noviembre.compras().get(0).cantidad()));
        assertEquals(new BigDecimal("370.00"), noviembre.compras().get(0).valorEstimado());   // 37 x 10
        assertTrue(noviembre.compras().get(1).bajoPedido());
        assertEquals(new BigDecimal("12.00"), noviembre.compras().get(1).valorEstimado());    // 6 x 2
        assertEquals(new BigDecimal("382.00"), noviembre.totalEstimado());
        assertEquals(0, noviembre.comprasSinCosto());
        assertTrue(noviembre.contratos().isEmpty());

        var diciembre = cronograma.meses().get(1);
        assertEquals(List.of(2L, 4L), diciembre.compras().stream().map(c -> c.productoId()).toList());
        assertEquals(EstadoReabastecimiento.OK, diciembre.compras().get(0).estado());
        assertEquals("2026-12", diciembre.compras().get(0).fecha().toString().substring(0, 7));
        assertEquals(0, new BigDecimal("30").compareTo(diciembre.compras().get(0).cantidad()));
        assertEquals(new BigDecimal("135.00"), diciembre.compras().get(0).valorEstimado());   // 30 x 4,50
        assertNull(diciembre.compras().get(1).costoUnitario());
        assertNull(diciembre.compras().get(1).valorEstimado());
        assertEquals(new BigDecimal("135.00"), diciembre.totalEstimado());                    // el sin costo no suma
        assertEquals(1, diciembre.comprasSinCosto());
        assertEquals(1, diciembre.contratos().size());
        assertEquals("CT-7", diciembre.contratos().get(0).numero());
        assertEquals("Tech SAS", diciembre.contratos().get(0).proveedor());
        assertEquals(20L, diciembre.contratos().get(0).diasRestantes());

        var enero = cronograma.meses().get(2);   // sin nada: sale igual, con total 0,00
        assertTrue(enero.compras().isEmpty());
        assertTrue(enero.contratos().isEmpty());
        assertEquals(new BigDecimal("0.00"), enero.totalEstimado());
    }

    @Test
    void conUnSoloMesLoDeDiciembreNoEntra() {
        sesion("COMPRADOR");
        empresaConSeguridad2();
        datos(List.of(fila(1, "5", "90"), fila(2, "50", "90")), conCosto(1, "10", null), conCosto(2, "4", null));
        when(contratos.activosQueVencenEntre(HOY, LocalDate.of(2026, 11, 30))).thenReturn(List.of());

        var cronograma = servicio.cronograma(1);

        assertEquals(1, cronograma.meses().size());
        assertEquals(List.of(1L), cronograma.meses().get(0).compras().stream().map(c -> c.productoId()).toList());
    }

    @Test
    void losMesesFueraDeUnoASeisSeRechazan() {
        for (int meses : new int[] { 0, 7, -1 }) {
            var e = org.junit.jupiter.api.Assertions.assertThrows(ParametroInvalidoException.class,
                    () -> servicio.cronograma(meses));
            assertEquals("MESES_INVALIDO", e.getCodigo());
        }
        verify(contratos, never()).activosQueVencenEntre(any(), any());
    }
}
