package com.proyecto.supply_core.compra.clasificacion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.compra.clasificacion.dto.ClasificacionFila;
import com.proyecto.supply_core.compra.clasificacion.dto.RecalculoResponse;
import com.proyecto.supply_core.compra.clasificacion.dto.UmbralesRequest;
import com.proyecto.supply_core.compra.clasificacion.entity.ClasificacionProducto;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.compra.clasificacion.enums.TipoUnidad;
import com.proyecto.supply_core.compra.clasificacion.repository.ClasificacionProductoRepository;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository.GastoFila;
import com.proyecto.supply_core.compra.clasificacion.repository.DatosClasificacionRepository.UnidadFila;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.inventario.entity.Producto;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

import jakarta.persistence.EntityManager;

/** Reglas del servicio de clasificación (spec 058) con los repositorios simulados. */
class ClasificacionServiceTest {

    private final ClasificacionProductoRepository repository = mock(ClasificacionProductoRepository.class);
    private final DatosClasificacionRepository datos = mock(DatosClasificacionRepository.class);
    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final EntityManager em = mock(EntityManager.class);
    private final Clock reloj = Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("UTC"));
    private final ClasificacionService service = new ClasificacionService(repository, datos, productos, empresas,
            auditoria, notificaciones, em, reloj);

    private Empresa empresa;

    @BeforeEach
    void preparar() {
        EmpresaContexto.fijar(1L);
        empresa = new Empresa();
        empresa.setId(1L);
        when(empresas.findById(1L)).thenReturn(Optional.of(empresa));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(5L, "compras@x.com", "Compras", Set.of("ADMIN_COMPRAS"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(repository.save(any(ClasificacionProducto.class))).thenAnswer(i -> {
            ClasificacionProducto c = i.getArgument(0);
            c.setId(99L);
            return c;
        });
    }

    @AfterEach
    void limpiar() {
        EmpresaContexto.limpiar();
        RequestContextHolder.resetRequestAttributes();
    }

    private static Producto producto(long id, String codigo, String nombre) {
        Producto p = new Producto();
        p.setId(id);
        p.setCodigo(codigo);
        p.setNombre(nombre);
        return p;
    }

    private static ClasificacionProducto vigente(long productoId, Cuadrante calculado, Integer proveedores) {
        ClasificacionProducto c = new ClasificacionProducto();
        c.setId(productoId * 10);
        c.setProductoId(productoId);
        c.setTipoUnidad(TipoUnidad.SIMPLE);
        c.setCuadranteCalculado(calculado);
        c.setProveedoresActivos(proveedores);
        c.setVigente(true);
        c.setCalculadoEn(LocalDateTime.of(2026, 11, 1, 2, 30));
        return c;
    }

    private static UnidadFila simple(long id, long categoria) {
        return new UnidadFila(id, categoria, false, null, null, false);
    }

    private static GastoFila gasto(long productoId, String consecutivo, String subtotal) {
        return new GastoFila(productoId, null, consecutivo, new BigDecimal(subtotal));
    }

    @SuppressWarnings("unchecked")
    private List<ClasificacionProducto> guardadas() {
        ArgumentCaptor<List<ClasificacionProducto>> c = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(c.capture());
        return c.getValue();
    }

    // ------------------------------------------------------------------------------------------ recálculo

    @Test
    void elRecalculoArrastraLaCorreccionManualALaVersionNueva() {
        when(datos.unidades()).thenReturn(List.of(simple(1L, 10L)));
        ClasificacionProducto anterior = vigente(1L, Cuadrante.APALANCADO, 2);
        anterior.setCuadranteManual(Cuadrante.ESTRATEGICO);
        anterior.setJustificacionManual("Es la pieza que para la línea");
        anterior.setManualUsuarioId(7L);
        anterior.setManualEn(LocalDateTime.of(2026, 10, 1, 9, 0));
        when(repository.vigentes()).thenReturn(List.of(anterior));

        service.recalcular(null);

        ClasificacionProducto nueva = guardadas().get(0);
        assertEquals(Cuadrante.ESTRATEGICO, nueva.getCuadranteManual());
        assertEquals("Es la pieza que para la línea", nueva.getJustificacionManual());
        assertEquals(7L, nueva.getManualUsuarioId());
        assertEquals(LocalDateTime.of(2026, 10, 1, 9, 0), nueva.getManualEn());
        // lo calculado se recalcula: sin compras es rutinario provisional
        assertEquals(Cuadrante.RUTINARIO, nueva.getCuadranteCalculado());
        assertTrue(nueva.isProvisional());
        assertEquals(Cuadrante.ESTRATEGICO, nueva.cuadranteEfectivo());
        assertTrue(nueva.isVigente());
        // se cierra la vigente antes de insertar
        InOrder orden = inOrder(repository);
        orden.verify(repository).cerrarVigentes();
        orden.verify(repository).saveAll(any());
    }

    @Test
    void elRecalculoBloqueaLaEmpresaYUsaLaVentanaDe52Semanas() {
        when(datos.unidades()).thenReturn(List.of());

        service.recalcular(null);

        verify(datos).bloquearEmpresa(1L);
        verify(datos).gastoYCompras(java.time.LocalDate.of(2026, 12, 4).minusDays(363),
                java.time.LocalDate.of(2026, 12, 5));
    }

    @Test
    void elAvisoDeFuenteUnicaSoloSaleParaLasQuePasanAserlo() {
        // dos productos de 50 % del gasto cada uno, 3 compras, sin proveedores y plazo 5: riesgo 40 + 6 + 10 = 56
        when(datos.unidades()).thenReturn(List.of(simple(1L, 10L), simple(2L, 11L)));
        when(datos.gastoYCompras(any(), any())).thenReturn(List.of(
                gasto(1L, "OC-1", "40"), gasto(1L, "OC-2", "30"), gasto(1L, "OC-3", "30"),
                gasto(2L, "OC-4", "40"), gasto(2L, "OC-5", "30"), gasto(2L, "OC-6", "30")));
        // el 1 ya era fuente única; el 2 no lo era
        when(repository.vigentes()).thenReturn(List.of(
                vigente(1L, Cuadrante.ESTRATEGICO, 0), vigente(2L, Cuadrante.RUTINARIO, 3)));
        when(productos.findAllById(any())).thenReturn(List.of(producto(2L, "P2", "Tubo dos")));

        RecalculoResponse r = service.recalcular(null);

        assertEquals(2, r.fuentesUnicas());
        assertEquals(1, r.nuevasFuentes());
        assertEquals(2, r.porCuadrante().get("ESTRATEGICO"));
        ArgumentCaptor<String> mensaje = ArgumentCaptor.forClass(String.class);
        verify(notificaciones, times(1)).notificarRoles(anyCollection(), eq(EventoNotificacion.FUENTE_UNICA),
                mensaje.capture());
        assertTrue(mensaje.getValue().contains("P2 Tubo dos"));
        assertFalse(mensaje.getValue().contains("P1"));
    }

    @Test
    void sinNuevasFuentesUnicasNoSeAvisa() {
        when(datos.unidades()).thenReturn(List.of(simple(1L, 10L)));
        when(datos.gastoYCompras(any(), any())).thenReturn(List.of(
                gasto(1L, "OC-1", "40"), gasto(1L, "OC-2", "30"), gasto(1L, "OC-3", "30")));
        when(repository.vigentes()).thenReturn(List.of(vigente(1L, Cuadrante.ESTRATEGICO, 0)));

        RecalculoResponse r = service.recalcular(null);

        assertEquals(1, r.fuentesUnicas());
        assertEquals(0, r.nuevasFuentes());
        verifyNoInteractions(notificaciones);
    }

    @Test
    void elRecalculoManualQuedaAuditadoYElProgramadoNo() {
        when(datos.unidades()).thenReturn(List.of(simple(1L, 10L)));

        service.recalcular(5L);
        verify(auditoria).exitoDe(eq(5L), eq(AccionAuditoria.CLASIFICACION_RECALCULAR),
                eq(EntidadAuditada.CLASIFICACION_PRODUCTO), any(), anyString());

        service.recalcular(null);
        verify(auditoria, times(1)).exitoDe(any(), any(), any(), any(), anyString());
    }

    @Test
    void laVarianteSoloTieneAbcXyzYSuAgrupadorSumaElGastoDeSusVariantes() {
        // agrupador 9 con las variantes 1 y 2; el gasto de las dos (y el de una variante eliminada) es del agrupador
        when(datos.unidades()).thenReturn(List.of(
                new UnidadFila(9L, 10L, true, null, null, false),
                new UnidadFila(1L, 10L, false, 9L, null, false),
                new UnidadFila(2L, 10L, false, 9L, null, false)));
        when(datos.gastoYCompras(any(), any())).thenReturn(List.of(
                new GastoFila(1L, 9L, "OC-1", new BigDecimal("10")), new GastoFila(2L, 9L, "OC-1", new BigDecimal("5")),
                new GastoFila(77L, 9L, "OC-2", new BigDecimal("20")), new GastoFila(1L, 9L, "OC-3", new BigDecimal("5"))));

        service.recalcular(null);

        List<ClasificacionProducto> filas = guardadas();
        ClasificacionProducto agrupador = filas.stream().filter(f -> f.getProductoId() == 9L).findFirst().orElseThrow();
        assertEquals(TipoUnidad.AGRUPADOR, agrupador.getTipoUnidad());
        assertEquals(new BigDecimal("40.00"), agrupador.getGasto12m());
        assertEquals(3, agrupador.getCompras12m());
        assertNull(agrupador.getClaseAbc());
        for (long id : new long[] { 1L, 2L }) {
            ClasificacionProducto v = filas.stream().filter(f -> f.getProductoId() == id).findFirst().orElseThrow();
            assertEquals(TipoUnidad.VARIANTE, v.getTipoUnidad());
            assertNull(v.getCuadranteCalculado());
            assertNotNull(v.getClaseAbc());
        }
    }

    // ------------------------------------------------------------------------------------------ corrección

    @Test
    void corregirCierraLaVigenteGuardaLaVersionManualYAudita() {
        when(productos.findById(1L)).thenReturn(Optional.of(producto(1L, "P1", "Tubo")));
        ClasificacionProducto actual = vigente(1L, Cuadrante.RUTINARIO, 3);
        when(repository.vigenteDe(1L)).thenReturn(Optional.of(actual));

        ClasificacionFila fila = service.corregir(1L, Cuadrante.CUELLO_BOTELLA, "  Solo lo trae un proveedor  ");

        verify(datos).bloquearEmpresa(1L);
        assertEquals(Cuadrante.CUELLO_BOTELLA, fila.cuadrante());
        assertEquals(Cuadrante.RUTINARIO, fila.cuadranteCalculado());
        ArgumentCaptor<ClasificacionProducto> c = ArgumentCaptor.forClass(ClasificacionProducto.class);
        InOrder orden = inOrder(repository);
        orden.verify(repository).cerrarVigenteDe(1L);
        orden.verify(repository).save(c.capture());
        assertEquals(Cuadrante.CUELLO_BOTELLA, c.getValue().getCuadranteManual());
        assertEquals("Solo lo trae un proveedor", c.getValue().getJustificacionManual());
        assertEquals(5L, c.getValue().getManualUsuarioId());
        assertEquals(5L, c.getValue().getUsuarioId());
        assertTrue(c.getValue().isVigente());
        verify(auditoria).exito(eq(AccionAuditoria.CLASIFICACION_CORREGIR), eq(EntidadAuditada.CLASIFICACION_PRODUCTO),
                eq(99L), anyString());
    }

    @Test
    void corregirUnProductoSinClasificacionCreaUnaFilaProvisionalConLaCorreccion() {
        when(productos.findById(1L)).thenReturn(Optional.of(producto(1L, "P1", "Tubo")));
        when(repository.vigenteDe(1L)).thenReturn(Optional.empty());

        service.corregir(1L, Cuadrante.APALANCADO, "Producto nuevo de la línea principal");

        ArgumentCaptor<ClasificacionProducto> c = ArgumentCaptor.forClass(ClasificacionProducto.class);
        verify(repository).save(c.capture());
        assertTrue(c.getValue().isProvisional());
        assertNull(c.getValue().getCuadranteCalculado());
        assertNull(c.getValue().getGasto12m());
        assertEquals(Cuadrante.APALANCADO, c.getValue().cuadranteEfectivo());
        assertEquals(TipoUnidad.SIMPLE, c.getValue().getTipoUnidad());
    }

    @Test
    void corregirUnaVarianteEsConflictoYSeCorrigeElAgrupador() {
        Producto variante = producto(1L, "P1", "Tubo 1/2");
        variante.setAgrupador(producto(9L, "G", "Tubo"));
        when(productos.findById(1L)).thenReturn(Optional.of(variante));

        NegocioException e = assertThrows(NegocioException.class,
                () -> service.corregir(1L, Cuadrante.APALANCADO, "Quiero cambiarle el cuadrante"));

        assertEquals("CLASIFICAR_AGRUPADOR", e.getCodigo());
        verify(repository, never()).save(any());
        verify(auditoria, never()).exito(any(), any(), any(), anyString());
    }

    @Test
    void corregirConJustificacionCortaOLargaEsPeticionInvalida() {
        ParametroInvalidoException corta = assertThrows(ParametroInvalidoException.class,
                () -> service.corregir(1L, Cuadrante.APALANCADO, "  corto  "));
        assertEquals("JUSTIFICACION_INVALIDA", corta.getCodigo());
        assertThrows(ParametroInvalidoException.class,
                () -> service.corregir(1L, Cuadrante.APALANCADO, "x".repeat(501)));
        assertThrows(ParametroInvalidoException.class, () -> service.corregir(1L, Cuadrante.APALANCADO, null));
        assertThrows(ParametroInvalidoException.class, () -> service.corregir(1L, null, "Una justificación larga"));
        verify(repository, never()).save(any());
    }

    @Test
    void corregirUnProductoDeOtraEmpresaEsNoEncontrado() {
        when(productos.findById(8L)).thenReturn(Optional.empty());

        assertThrows(NoEncontradoException.class,
                () -> service.corregir(8L, Cuadrante.APALANCADO, "Una justificación larga"));
        verify(repository, never()).save(any());
    }

    @Test
    void quitarLaCorreccionVuelveAlCalculadoYAudita() {
        when(productos.findById(1L)).thenReturn(Optional.of(producto(1L, "P1", "Tubo")));
        ClasificacionProducto actual = vigente(1L, Cuadrante.RUTINARIO, 3);
        actual.setCuadranteManual(Cuadrante.ESTRATEGICO);
        actual.setJustificacionManual("Era crítico para la obra");
        actual.setManualUsuarioId(7L);
        actual.setManualEn(LocalDateTime.of(2026, 10, 1, 9, 0));
        when(repository.vigenteDe(1L)).thenReturn(Optional.of(actual));

        ClasificacionFila fila = service.quitarCorreccion(1L);

        verify(datos).bloquearEmpresa(1L);
        assertEquals(Cuadrante.RUTINARIO, fila.cuadrante());
        ArgumentCaptor<ClasificacionProducto> c = ArgumentCaptor.forClass(ClasificacionProducto.class);
        verify(repository).cerrarVigenteDe(1L);
        verify(repository).save(c.capture());
        assertNull(c.getValue().getCuadranteManual());
        assertNull(c.getValue().getJustificacionManual());
        assertNull(c.getValue().getManualUsuarioId());
        assertEquals(Cuadrante.RUTINARIO, c.getValue().getCuadranteCalculado());
        verify(auditoria).exito(eq(AccionAuditoria.CLASIFICACION_QUITAR_CORRECCION),
                eq(EntidadAuditada.CLASIFICACION_PRODUCTO), eq(99L), anyString());
    }

    @Test
    void quitarLaCorreccionDeUnProductoSinCorreccionEsConflicto() {
        when(productos.findById(1L)).thenReturn(Optional.of(producto(1L, "P1", "Tubo")));
        when(repository.vigenteDe(1L)).thenReturn(Optional.of(vigente(1L, Cuadrante.RUTINARIO, 3)));

        NegocioException e = assertThrows(NegocioException.class, () -> service.quitarCorreccion(1L));

        assertEquals("SIN_CORRECCION", e.getCodigo());
        verify(repository, never()).save(any());
    }

    // ------------------------------------------------------------------------------------------ umbrales

    @Test
    void cambiarLosUmbralesGuardaAudita_YNoRecalcula() {
        var r = service.cambiarUmbrales(new UmbralesRequest(new BigDecimal("90"), new BigDecimal("60"),
                new BigDecimal("0.4"), new BigDecimal("1.5"), 3, 4, 3, 2));

        assertEquals(new BigDecimal("90.00"), empresa.getKraljicUmbralImpacto());
        assertEquals(new BigDecimal("0.40"), empresa.getXyzUmbralX());
        assertEquals(3, empresa.getMinProvEstrategico());
        assertEquals(2, empresa.getMinProvRutinario());
        assertTrue(r.nota().contains("próximo recálculo"));
        verify(empresas).save(empresa);
        verify(auditoria).exito(eq(AccionAuditoria.CLASIFICACION_UMBRALES), eq(EntidadAuditada.EMPRESA), eq(1L),
                anyString());
        verifyNoInteractions(datos);
        verify(repository, never()).cerrarVigentes();
    }

    @Test
    void losUmbralesFueraDeRangoSeRechazanComoLosCheckDeLaBase() {
        BigDecimal ok = new BigDecimal("1");
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("49"), new BigDecimal("50"), new BigDecimal("0.5"), ok, 2, 3, 2, 1));
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("96"), new BigDecimal("50"), new BigDecimal("0.5"), ok, 2, 3, 2, 1));
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("0"), new BigDecimal("0.5"), ok, 2, 3, 2, 1));
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("100"), new BigDecimal("0.5"), ok, 2, 3, 2, 1));
        // X debe ser menor que Z
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("50"), new BigDecimal("1"), ok, 2, 3, 2, 1));
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("50"), new BigDecimal("0"), ok, 2, 3, 2, 1));
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("50"), new BigDecimal("0.5"), new BigDecimal("5.01"), 2, 3, 2, 1));
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("50"), new BigDecimal("0.5"), ok, 0, 3, 2, 1));
        assertUmbralInvalido(new UmbralesRequest(new BigDecimal("80"), new BigDecimal("50"), new BigDecimal("0.5"), ok, 2, 3, 2, 11));
        verify(empresas, never()).save(any());
    }

    @Test
    void elUmbralDeImpacto95ConUnSoloProveedorEsValido() {
        var r = service.cambiarUmbrales(new UmbralesRequest(new BigDecimal("95"), new BigDecimal("50"),
                new BigDecimal("0.5"), new BigDecimal("1"), 1, 1, 1, 1));
        assertEquals(new BigDecimal("95.00"), r.impacto());
    }

    private void assertUmbralInvalido(UmbralesRequest r) {
        ParametroInvalidoException e = assertThrows(ParametroInvalidoException.class, () -> service.cambiarUmbrales(r));
        assertEquals("UMBRAL_INVALIDO", e.getCodigo());
    }

    // ------------------------------------------------------------------------------------------ etiquetas

    @Test
    void pedirMasDe200EtiquetasEsPeticionInvalida() {
        List<Long> ids = new java.util.ArrayList<>();
        for (long i = 1; i <= 201; i++) {
            ids.add(i);
        }
        assertThrows(ParametroInvalidoException.class, () -> service.etiquetas(ids));
        assertTrue(service.etiquetas(List.of()).isEmpty());
        verifyNoInteractions(repository);
    }
}
