package com.proyecto.supply_core.pedido.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.util.ConsecutivoGenerator;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudRequest;
import com.proyecto.supply_core.compra.solicitud.dto.SolicitudResponse;
import com.proyecto.supply_core.compra.solicitud.repository.SolicitudCompraRepository;
import com.proyecto.supply_core.compra.solicitud.service.SolicitudService;
import com.proyecto.supply_core.empresa.repository.SedeRepository;
import com.proyecto.supply_core.inventario.repository.ProductoRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.pedido.entity.PedidoInterno;
import com.proyecto.supply_core.pedido.entity.PedidoInternoLinea;
import com.proyecto.supply_core.pedido.enums.EstadoPedidoInterno;
import com.proyecto.supply_core.pedido.repository.PedidoInternoRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/** Spec 038: crear la solicitud desde un pedido, cierre por recepción y vuelta a pendiente. */
class PedidoSolicitudServiceTest {

    private final PedidoInternoRepository pedidos = mock(PedidoInternoRepository.class);
    private final SolicitudService solicitudService = mock(SolicitudService.class);
    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final PedidoSolicitudService crear = new PedidoSolicitudService(pedidos, solicitudService, notificaciones,
            auditoria);
    private final PedidoInternoService interno = new PedidoInternoService(pedidos, mock(ProductoRepository.class),
            mock(SedeRepository.class), mock(UsuarioRepository.class), mock(ConsecutivoGenerator.class), notificaciones,
            auditoria, mock(SolicitudCompraRepository.class));

    private PedidoInterno pedido;
    private SolicitudResponse solicitud;
    private final SolicitudRequest request = mock(SolicitudRequest.class);

    @BeforeEach
    void setUp() {
        sesion(new UsuarioAutenticado(20L, "compras@x.com", "Compras", Set.of("COMPRADOR"), null, 1L));
        pedido = new PedidoInterno();
        pedido.setId(5L);
        pedido.setConsecutivo("PED-000005");
        pedido.setUsuarioId(10L);
        PedidoInternoLinea linea = new PedidoInternoLinea();
        linea.setDescripcion("Cable especial");
        linea.setCantidad(new BigDecimal("3"));
        pedido.getLineas().add(linea);
        when(pedidos.findById(5L)).thenReturn(Optional.of(pedido));
        solicitud = mock(SolicitudResponse.class);
        when(solicitud.id()).thenReturn(30L);
        when(solicitud.consecutivo()).thenReturn("SOL-000030");
        when(solicitudService.crear(request)).thenReturn(solicitud);
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void creaLaSolicitudLigaElPedidoLoPasaAEnGestionYAvisaAQuienPidio() {
        SolicitudResponse r = crear.crearSolicitud(5L, request);

        assertEquals("SOL-000030", r.consecutivo());
        assertEquals(30L, pedido.getSolicitudCompraId());
        assertEquals(EstadoPedidoInterno.EN_GESTION, pedido.getEstado());
        assertEquals(20L, pedido.getAtendidoPorUsuarioId());
        verify(notificaciones).notificar(eq(10L), eq(EventoNotificacion.PEDIDO_INTERNO_RESPONDIDO),
                org.mockito.ArgumentMatchers.contains("SOL-000030"));
        verify(auditoria).exito(eq(AccionAuditoria.PEDIDO_INTERNO_SOLICITUD), eq(EntidadAuditada.PEDIDO_INTERNO),
                eq(5L), anyString());
    }

    @Test
    void siQuienPulsaEsQuienPidioNoSeAvisa() {
        pedido.setUsuarioId(20L);

        crear.crearSolicitud(5L, request);

        verify(notificaciones, never()).notificar(any(), any(), anyString());
    }

    @Test
    void unPedidoYaEnGestionSigueEnGestion() {
        pedido.setEstado(EstadoPedidoInterno.EN_GESTION);

        crear.crearSolicitud(5L, request);

        assertEquals(EstadoPedidoInterno.EN_GESTION, pedido.getEstado());
        assertEquals(30L, pedido.getSolicitudCompraId());
    }

    @Test
    void unPedidoCerradoSeRechazaConPedidoCerrado() {
        pedido.setEstado(EstadoPedidoInterno.ATENDIDO);

        assertEquals("PEDIDO_CERRADO",
                assertThrows(NegocioException.class, () -> crear.crearSolicitud(5L, request)).getCodigo());
        verify(solicitudService, never()).crear(any());
    }

    @Test
    void unPedidoYaLigadoSeRechazaConPedidoConSolicitud() {
        pedido.setSolicitudCompraId(99L);

        assertEquals("PEDIDO_CON_SOLICITUD",
                assertThrows(NegocioException.class, () -> crear.crearSolicitud(5L, request)).getCodigo());
        verify(solicitudService, never()).crear(any());
    }

    @Test
    void unPedidoQueNoEsDeLaEmpresaEsNoEncontrado() {
        when(pedidos.findById(6L)).thenReturn(Optional.empty());

        assertThrows(NoEncontradoException.class, () -> crear.crearSolicitud(6L, request));
        verify(solicitudService, never()).crear(any());
    }

    @Test
    void siLaSolicitudFallaElPedidoNoCambia() {
        when(solicitudService.crear(request)).thenThrow(new NegocioException("SIN_CENTRO_COSTO", "sin centro"));

        assertThrows(NegocioException.class, () -> crear.crearSolicitud(5L, request));

        assertNull(pedido.getSolicitudCompraId());
        assertEquals(EstadoPedidoInterno.PENDIENTE, pedido.getEstado());
    }

    @Test
    void laRecepcionTotalCierraSoloLosPedidosEnGestionYAvisa() {
        pedido.setEstado(EstadoPedidoInterno.EN_GESTION);
        pedido.setSolicitudCompraId(30L);
        when(pedidos.findBySolicitudCompraIdAndEstadoIn(30L, List.of(EstadoPedidoInterno.EN_GESTION)))
                .thenReturn(List.of(pedido));

        interno.cerrarPorRecepcion(30L, "OC-000050");

        assertEquals(EstadoPedidoInterno.ATENDIDO, pedido.getEstado());
        assertEquals("Llegó con la recepción de la orden OC-000050", pedido.getRespuesta());
        assertEquals(20L, pedido.getAtendidoPorUsuarioId());
        verify(notificaciones).notificar(eq(10L), eq(EventoNotificacion.PEDIDO_INTERNO_RESPONDIDO), anyString());
        verify(auditoria).exito(eq(AccionAuditoria.PEDIDO_INTERNO_SOLICITUD), eq(EntidadAuditada.PEDIDO_INTERNO),
                eq(5L), anyString());
    }

    @Test
    void alRechazarOCancelarElPedidoVuelveAPendienteDesligadoConLaRazon() {
        pedido.setEstado(EstadoPedidoInterno.EN_GESTION);
        pedido.setSolicitudCompraId(30L);
        when(pedidos.findBySolicitudCompraIdAndEstadoIn(eq(30L), any())).thenReturn(List.of(pedido));

        interno.liberarPorSolicitud(30L, "SOL-000030", "rechazada", "Sin presupuesto");

        assertEquals(EstadoPedidoInterno.PENDIENTE, pedido.getEstado());
        assertNull(pedido.getSolicitudCompraId());
        assertEquals("La solicitud SOL-000030 fue rechazada: Sin presupuesto", pedido.getRespuesta());
        verify(notificaciones).notificar(eq(10L), eq(EventoNotificacion.PEDIDO_INTERNO_RESPONDIDO), anyString());

        interno.liberarPorSolicitud(30L, "SOL-000030", "cancelada", null);
        assertEquals("La solicitud SOL-000030 fue cancelada", pedido.getRespuesta());
    }

    private static void sesion(UsuarioAutenticado u) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO, u);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }
}
