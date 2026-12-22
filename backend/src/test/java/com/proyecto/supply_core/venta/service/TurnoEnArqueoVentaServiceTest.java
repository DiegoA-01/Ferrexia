package com.proyecto.supply_core.venta.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import com.proyecto.supply_core.caja.entity.Caja;
import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.repository.MovimientoCajaRepository;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.caja.service.AutorizacionService;
import com.proyecto.supply_core.cartera.service.CarteraService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.inventario.service.MovimientoInventarioService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.venta.dto.AnularOtroTurnoRequest;
import com.proyecto.supply_core.venta.dto.AnularVentaRequest;
import com.proyecto.supply_core.venta.dto.CambiarPagoRequest;
import com.proyecto.supply_core.venta.dto.PagoVentaRequest;
import com.proyecto.supply_core.venta.entity.Venta;
import com.proyecto.supply_core.venta.entity.VentaPago;
import com.proyecto.supply_core.venta.enums.MedioPagoVenta;
import com.proyecto.supply_core.venta.repository.DevolucionVentaRepository;
import com.proyecto.supply_core.venta.repository.VentaPagoCambioRepository;
import com.proyecto.supply_core.venta.repository.VentaRepository;

/**
 * Las ventas de un turno en arqueo quedan congeladas hasta el arqueo final (spec 066, P5): no se anulan, ni desde el
 * mismo turno ni desde otro, y no se les cambia el medio de pago.
 */
class TurnoEnArqueoVentaServiceTest {

    private final VentaRepository ventas = mock(VentaRepository.class);
    private final TurnoCajaRepository turnos = mock(TurnoCajaRepository.class);
    private final DevolucionVentaRepository devoluciones = mock(DevolucionVentaRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final MovimientoCajaRepository movimientos = mock(MovimientoCajaRepository.class);
    private final AutorizacionService autorizacion = mock(AutorizacionService.class);
    private AnulacionVentaService anulacion;
    private CambioPagoVentaService cambioPago;
    private Venta venta;
    private TurnoCaja turno;

    /** Arma los dos servicios con dependencias simuladas, una venta confirmada y su turno en arqueo. */
    @BeforeEach
    void crear() {
        anulacion = new AnulacionVentaService(ventas, turnos, movimientos, devoluciones,
                mock(MovimientoInventarioService.class), autorizacion, auditoria, mock(VentaService.class),
                mock(CarteraService.class), mock(AlertaCajeroService.class));
        cambioPago = new CambioPagoVentaService(ventas, turnos, movimientos, devoluciones,
                mock(VentaPagoCambioRepository.class), autorizacion, auditoria, mock(VentaService.class));
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO, new UsuarioAutenticado(7L, "p@x.com", "Persona", Set.of("CAJERO"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        venta = new Venta();
        venta.setId(9L);
        venta.setConsecutivo("C1-000001");
        venta.setTurnoId(5L);
        venta.setTotal(new BigDecimal("1000"));
        VentaPago pago = new VentaPago();
        pago.setMedio(MedioPagoVenta.EFECTIVO);
        pago.setMonto(new BigDecimal("1000"));
        venta.setPagos(new java.util.ArrayList<>(List.of(pago)));
        when(ventas.bloquear(9L)).thenReturn(Optional.of(venta));
        Caja caja = new Caja();
        caja.setId(3L);
        turno = new TurnoCaja();
        turno.setId(5L);
        turno.setCaja(caja);
        turno.setCajeroUsuarioId(7L);
        turno.setEstado(EstadoTurno.EN_ARQUEO);
        when(turnos.bloquear(5L)).thenReturn(Optional.of(turno));
        when(turnos.findById(5L)).thenReturn(Optional.of(turno));
    }

    /** Limpia la sesión del hilo. */
    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    /** Anular dentro del mismo turno en arqueo responde TURNO_EN_ARQUEO. */
    @Test
    void noSeAnulaUnaVentaDelTurnoEnArqueo() {
        NegocioException e = catchThrowableOfType(NegocioException.class,
                () -> anulacion.anular(9L, new AnularVentaRequest("Cliente se arrepintió", null)));

        assertThat(e.getCodigo()).isEqualTo("TURNO_EN_ARQUEO");
        verify(auditoria, never()).exito(any(), any(), any(), any());
    }

    /** Anular desde otro turno la venta de uno en arqueo también se rechaza. */
    @Test
    void noSeAnulaDesdeOtroTurnoUnaVentaDeUnTurnoEnArqueo() {
        NegocioException e = catchThrowableOfType(NegocioException.class,
                () -> anulacion.anularDeOtroTurno(9L, new AnularOtroTurnoRequest("Error de digitación")));

        assertThat(e.getCodigo()).isEqualTo("TURNO_EN_ARQUEO");
    }

    /** El cambio de medio de pago de una venta de un turno en arqueo se rechaza, incluso con el permiso. */
    @Test
    void noSeCambiaElPagoDeUnaVentaDeUnTurnoEnArqueo() {
        CambiarPagoRequest req = new CambiarPagoRequest(
                List.of(new PagoVentaRequest(MedioPagoVenta.TARJETA_DEBITO, new BigDecimal("1000"), null, null)),
                "El cliente pagó con tarjeta", null);

        NegocioException e = catchThrowableOfType(NegocioException.class, () -> cambioPago.cambiar(9L, req));

        assertThat(e.getCodigo()).isEqualTo("TURNO_EN_ARQUEO");
        verify(movimientos, never()).save(any());
    }
}
