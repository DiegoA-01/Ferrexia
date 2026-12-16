package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.AnularPago;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.CambioEstadoPago;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.PagoNuevo;
import com.proyecto.supply_core.plataforma.entity.PagoSuscripcion;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.MetodoPagoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.PagoSuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.PagoSuscripcionRepository.TotalPorEstado;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.UsuarioPlataformaRepository;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;

class PagoSuscripcionServiceTest {

    private static final LocalDate HOY = LocalDate.of(2027, 1, 20);

    private final PagoSuscripcionRepository pagos = mock(PagoSuscripcionRepository.class);
    private final SuscripcionRepository suscripciones = mock(SuscripcionRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final UsuarioPlataformaRepository usuarios = mock(UsuarioPlataformaRepository.class);
    private final AccesoEmpresaService acceso = mock(AccesoEmpresaService.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final PagoSuscripcionService service = new PagoSuscripcionService(pagos, suscripciones, empresas, usuarios,
            acceso, auditoria, Clock.fixed(Instant.parse("2027-01-20T15:00:00Z"), ZoneId.of("America/Bogota")));

    private Suscripcion suscripcion;

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(PlataformaActual.ATRIBUTO, new PlataformaAutenticada(3L, "dueno@x.com", "Dueño"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        Empresa e = new Empresa();
        e.setId(8L);
        e.setNombreComercial("El Tornillo");
        suscripcion = new Suscripcion();
        suscripcion.setEmpresaId(8L);
        suscripcion.setEstado(EstadoSuscripcion.ACTIVA);
        suscripcion.setVenceEn(LocalDate.of(2027, 1, 10));
        when(empresas.findById(8L)).thenReturn(Optional.of(e));
        when(empresas.findAllById(any())).thenReturn(List.of(e));
        when(suscripciones.bloquearPorEmpresa(8L)).thenReturn(Optional.of(suscripcion));
        when(suscripciones.findByEmpresaId(8L)).thenReturn(Optional.of(suscripcion));
        when(suscripciones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(pagos.saveAndFlush(any())).thenAnswer(i -> {
            PagoSuscripcion p = i.getArgument(0);
            if (p.getId() == null) {
                p.setId(100L);
            }
            return p;
        });
        when(usuarios.findAllById(any())).thenReturn(List.of());
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static PagoNuevo nuevo(EstadoPagoSuscripcion estado, int meses, MetodoPagoSuscripcion metodo, String ref) {
        return new PagoNuevo(8L, new BigDecimal("150000.50"), metodo, ref, estado, meses, HOY, null);
    }

    private PagoSuscripcion existente(Long id, EstadoPagoSuscripcion estado) {
        PagoSuscripcion p = new PagoSuscripcion();
        p.setId(id);
        p.setEmpresaId(8L);
        p.setValor(new BigDecimal("100000.00"));
        p.setMetodo(MetodoPagoSuscripcion.TRANSFERENCIA);
        p.setEstado(estado);
        p.setMeses(1);
        p.setFechaPago(HOY);
        when(pagos.findById(id)).thenReturn(Optional.of(p));
        when(pagos.empresaDe(id)).thenReturn(Optional.of(8L));
        return p;
    }

    @Test
    void cambiarEstadoYAnularBloqueanLaSuscripcionAntesDeCargarElPago() {
        existente(5L, EstadoPagoSuscripcion.PENDIENTE);
        service.cambiarEstado(5L, new CambioEstadoPago(EstadoPagoSuscripcion.EN_PROCESO));
        var orden = org.mockito.Mockito.inOrder(pagos, suscripciones);
        orden.verify(pagos).empresaDe(5L);
        orden.verify(suscripciones).bloquearPorEmpresa(8L);
        orden.verify(pagos).findById(5L);

        existente(6L, EstadoPagoSuscripcion.PENDIENTE);
        service.anular(6L, new AnularPago("x"));
        var orden2 = org.mockito.Mockito.inOrder(pagos, suscripciones);
        orden2.verify(pagos).empresaDe(6L);
        orden2.verify(suscripciones, org.mockito.Mockito.atLeastOnce()).bloquearPorEmpresa(8L);
        orden2.verify(pagos).findById(6L);
    }

    @Test
    void unSegundoRecibirDelMismoPagoNoLoAplicaDosVeces() {
        existente(5L, EstadoPagoSuscripcion.PENDIENTE);
        service.cambiarEstado(5L, new CambioEstadoPago(EstadoPagoSuscripcion.RECIBIDO));
        LocalDate vence = suscripcion.getVenceEn();

        var e = assertThrows(NegocioException.class,
                () -> service.cambiarEstado(5L, new CambioEstadoPago(EstadoPagoSuscripcion.RECIBIDO)));
        assertEquals("TRANSICION_INVALIDA", e.getCodigo());
        assertEquals(vence, suscripcion.getVenceEn());
    }

    @Test
    void reciboDeTresMesesExtiendeElVencimiento() {
        var r = service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 3, MetodoPagoSuscripcion.TRANSFERENCIA, "T-1"));

        assertEquals(LocalDate.of(2027, 4, 10), suscripcion.getVenceEn());
        assertEquals(LocalDate.of(2027, 1, 10), r.periodoDesde());
        assertEquals(LocalDate.of(2027, 4, 10), r.periodoHasta());
        assertEquals(EstadoPagoSuscripcion.RECIBIDO, r.estado());
        verify(acceso).invalidar(8L);
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.PAGO_REGISTRAR), eq(8L), eq(true), anyString());
    }

    @Test
    void guardaElVencimientoAnteriorDelPago() {
        service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 3, MetodoPagoSuscripcion.TRANSFERENCIA, "T-1"));

        var captor = org.mockito.ArgumentCaptor.forClass(PagoSuscripcion.class);
        verify(pagos).saveAndFlush(captor.capture());
        assertEquals(LocalDate.of(2027, 1, 10), captor.getValue().getVenceAnterior());
    }

    @Test
    void pendienteNoCambiaElVencimientoYRecibidoDespuesSi() {
        service.registrar(nuevo(EstadoPagoSuscripcion.PENDIENTE, 1, MetodoPagoSuscripcion.TRANSFERENCIA, "T-2"));
        assertEquals(LocalDate.of(2027, 1, 10), suscripcion.getVenceEn());
        verify(acceso, never()).invalidar(anyLong());

        PagoSuscripcion p = existente(5L, EstadoPagoSuscripcion.PENDIENTE);
        var r = service.cambiarEstado(5L, new CambioEstadoPago(EstadoPagoSuscripcion.RECIBIDO));

        assertEquals(EstadoPagoSuscripcion.RECIBIDO, p.getEstado());
        assertEquals(LocalDate.of(2027, 2, 10), suscripcion.getVenceEn());
        assertEquals(LocalDate.of(2027, 2, 10), r.periodoHasta());
    }

    @Test
    void pendienteSePuedeAnular() {
        PagoSuscripcion p = existente(5L, EstadoPagoSuscripcion.PENDIENTE);

        service.anular(5L, new AnularPago("Error de digitación"));

        assertEquals(EstadoPagoSuscripcion.ANULADO, p.getEstado());
        assertEquals("Error de digitación", p.getMotivoAnulacion());
        assertEquals(LocalDate.of(2027, 1, 10), suscripcion.getVenceEn());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.PAGO_ANULAR), eq(8L), eq(true), anyString());
    }

    @Test
    void recibidoNoPuedePasarAEnProceso() {
        existente(5L, EstadoPagoSuscripcion.RECIBIDO);

        var e = assertThrows(NegocioException.class,
                () -> service.cambiarEstado(5L, new CambioEstadoPago(EstadoPagoSuscripcion.EN_PROCESO)));
        assertEquals("TRANSICION_INVALIDA", e.getCodigo());
    }

    @Test
    void pruebaQuePagaPasaAActiva() {
        suscripcion.setEstado(EstadoSuscripcion.PRUEBA);
        suscripcion.setMotivoEstado("x");

        service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 1, MetodoPagoSuscripcion.TRANSFERENCIA, "T"));

        assertEquals(EstadoSuscripcion.ACTIVA, suscripcion.getEstado());
        assertNull(suscripcion.getMotivoEstado());
        assertEquals(LocalDate.of(2027, 2, 10), suscripcion.getVenceEn());
    }

    @Test
    void morosaQuePagaPasaAActiva() {
        suscripcion.setEstado(EstadoSuscripcion.MOROSA);

        service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 1, MetodoPagoSuscripcion.EFECTIVO, null));

        assertEquals(EstadoSuscripcion.ACTIVA, suscripcion.getEstado());
    }

    @Test
    void suspendidaPorFaltaDePagoSeReactivaDesdeElDiaDelPago() {
        suscripcion.setEstado(EstadoSuscripcion.SUSPENDIDA);
        suscripcion.setSuspensionAutomatica(true);

        service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 1, MetodoPagoSuscripcion.TRANSFERENCIA, "T"));

        assertEquals(EstadoSuscripcion.ACTIVA, suscripcion.getEstado());
        assertFalse(suscripcion.isSuspensionAutomatica());
        assertEquals(LocalDate.of(2027, 2, 20), suscripcion.getVenceEn());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.SUSCRIPCION_REACTIVAR_AUTO), eq(8L), eq(true),
                anyString());
    }

    @Test
    void suspendidaAManoNoSeReactivaYExtiendeDesdeElVencimiento() {
        suscripcion.setEstado(EstadoSuscripcion.SUSPENDIDA);

        service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 1, MetodoPagoSuscripcion.TRANSFERENCIA, "T"));

        assertEquals(EstadoSuscripcion.SUSPENDIDA, suscripcion.getEstado());
        assertEquals(LocalDate.of(2027, 2, 10), suscripcion.getVenceEn());
        verify(auditoria, never()).registrar(any(), eq(AccionPlataforma.SUSCRIPCION_REACTIVAR_AUTO), any(),
                anyBoolean(), any());
    }

    @Test
    void canceladaNoRecibePagos() {
        suscripcion.setEstado(EstadoSuscripcion.CANCELADA);

        var e = assertThrows(NegocioException.class,
                () -> service.registrar(nuevo(EstadoPagoSuscripcion.PENDIENTE, 1, MetodoPagoSuscripcion.EFECTIVO, null)));
        assertEquals("SUSCRIPCION_CANCELADA", e.getCodigo());
    }

    @Test
    void transferenciaSinReferenciaSeRechazaYEfectivoNo() {
        var e = assertThrows(ParametroInvalidoException.class, () -> service
                .registrar(nuevo(EstadoPagoSuscripcion.PENDIENTE, 1, MetodoPagoSuscripcion.TRANSFERENCIA, "  ")));
        assertEquals("REFERENCIA_OBLIGATORIA", e.getCodigo());

        service.registrar(nuevo(EstadoPagoSuscripcion.PENDIENTE, 1, MetodoPagoSuscripcion.EFECTIVO, null));
    }

    @Test
    void noSeRegistraUnPagoAnulado() {
        assertThrows(ParametroInvalidoException.class,
                () -> service.registrar(nuevo(EstadoPagoSuscripcion.ANULADO, 1, MetodoPagoSuscripcion.EFECTIVO, null)));
    }

    @Test
    void anularElUltimoRecibidoDevuelveElVencimientoAnterior() {
        PagoSuscripcion p = existente(5L, EstadoPagoSuscripcion.RECIBIDO);
        p.setVenceAnterior(LocalDate.of(2027, 1, 10));
        p.setPeriodoDesde(LocalDate.of(2027, 1, 10));
        p.setPeriodoHasta(LocalDate.of(2027, 2, 10));
        suscripcion.setVenceEn(LocalDate.of(2027, 2, 10));
        when(pagos.findTopByEmpresaIdAndEstadoOrderByRecibidoEnDescIdDesc(8L, EstadoPagoSuscripcion.RECIBIDO))
                .thenReturn(Optional.of(p));

        service.anular(5L, new AnularPago("Se devolvió"));

        assertEquals(LocalDate.of(2027, 1, 10), suscripcion.getVenceEn());
        assertEquals(EstadoPagoSuscripcion.ANULADO, p.getEstado());
    }

    @Test
    void anularUnoQueNoEsElUltimoResponde409() {
        PagoSuscripcion p = existente(5L, EstadoPagoSuscripcion.RECIBIDO);
        p.setPeriodoHasta(LocalDate.of(2027, 2, 10));
        PagoSuscripcion otro = new PagoSuscripcion();
        otro.setId(6L);
        suscripcion.setVenceEn(LocalDate.of(2027, 3, 10));
        when(pagos.findTopByEmpresaIdAndEstadoOrderByRecibidoEnDescIdDesc(8L, EstadoPagoSuscripcion.RECIBIDO))
                .thenReturn(Optional.of(otro));

        var e = assertThrows(NegocioException.class, () -> service.anular(5L, new AnularPago("x")));
        assertEquals("PAGO_NO_ES_EL_ULTIMO", e.getCodigo());
        assertEquals(LocalDate.of(2027, 3, 10), suscripcion.getVenceEn());
    }

    @Test
    void laVistaPreviaCoincideConLoQueGuardaElPago() {
        suscripcion.setEstado(EstadoSuscripcion.SUSPENDIDA);
        suscripcion.setSuspensionAutomatica(true);

        var previa = service.vistaPrevia(8L, 2);
        var guardado = service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 2, MetodoPagoSuscripcion.EFECTIVO, null));

        assertEquals(previa.periodoDesde(), guardado.periodoDesde());
        assertEquals(previa.periodoHasta(), guardado.periodoHasta());
        assertTrue(previa.reactiva());
    }

    @Test
    void pagoAdelantadoDe24MesesCalculaElPeriodoYElVencimiento() {
        var r = service.registrar(nuevo(EstadoPagoSuscripcion.RECIBIDO, 24, MetodoPagoSuscripcion.TRANSFERENCIA, "T-24"));

        assertEquals(LocalDate.of(2027, 1, 10), r.periodoDesde());
        assertEquals(LocalDate.of(2029, 1, 10), r.periodoHasta());
        assertEquals(LocalDate.of(2029, 1, 10), suscripcion.getVenceEn());
    }

    @Test
    void laVistaPreviaAcepta120MesesYRechaza121() {
        assertEquals(LocalDate.of(2037, 1, 10), service.vistaPrevia(8L, 120).periodoHasta());
        var e = assertThrows(ParametroInvalidoException.class, () -> service.vistaPrevia(8L, 121));
        assertTrue(e.getMessage().contains("120"));
        assertThrows(ParametroInvalidoException.class, () -> service.vistaPrevia(8L, 0));
    }

    @Test
    void elDtoAcepta120MesesYRechaza121() {
        try (var fabrica = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            var hoy = LocalDate.now(); // la fecha del pago no puede ser futura (HOY del resto de pruebas es 2027)
            assertTrue(validador.validate(new PagoNuevo(8L, new BigDecimal("150000.50"), MetodoPagoSuscripcion.EFECTIVO, null,
                    EstadoPagoSuscripcion.RECIBIDO, 120, hoy, null)).isEmpty());
            var errores = validador.validate(new PagoNuevo(8L, new BigDecimal("150000.50"), MetodoPagoSuscripcion.EFECTIVO, null,
                    EstadoPagoSuscripcion.RECIBIDO, 121, hoy, null));
            assertEquals(1, errores.size());
            assertEquals("máximo 120 meses (10 años)", errores.iterator().next().getMessage());
        }
    }

    @Test
    void laVistaPreviaNoCambiaNada() {
        var previa = service.vistaPrevia(8L, 3);

        assertEquals(LocalDate.of(2027, 4, 10), previa.periodoHasta());
        assertFalse(previa.reactiva());
        assertEquals(LocalDate.of(2027, 1, 10), suscripcion.getVenceEn());
        verify(suscripciones, never()).save(any());
    }

    @Test
    void elResumenSumaEnBigDecimal() {
        when(pagos.sumarPorEstado(null, null, null, null)).thenReturn(List.of(
                new TotalPorEstado(EstadoPagoSuscripcion.RECIBIDO, 3, new BigDecimal("451501.50")),
                new TotalPorEstado(EstadoPagoSuscripcion.PENDIENTE, 1, new BigDecimal("10.00"))));

        var r = service.resumen(null, null, null, null);

        assertEquals(new BigDecimal("451501.50"), r.totalRecibido());
        assertEquals(2, r.totales().size());
    }
}
