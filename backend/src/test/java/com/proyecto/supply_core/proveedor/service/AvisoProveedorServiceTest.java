package com.proyecto.supply_core.proveedor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.compra.rfq.entity.Rfq;
import com.proyecto.supply_core.compra.rfq.repository.RfqRepository;
import com.proyecto.supply_core.notificacion.email.EmailClient;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.proveedor.entity.AvisoProveedor;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.MedioAviso;
import com.proyecto.supply_core.proveedor.repository.AvisoProveedorRepository;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;

/** Spec 051: avisos al proveedor por correo y su registro. */
class AvisoProveedorServiceTest {

    private final AvisoProveedorRepository avisos = mock(AvisoProveedorRepository.class);
    private final ProveedorRepository proveedores = mock(ProveedorRepository.class);
    private final RfqRepository rfqs = mock(RfqRepository.class);
    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final EmailClient email = mock(EmailClient.class);
    private final AvisoProveedorService service = new AvisoProveedorService(avisos, proveedores, rfqs, notificaciones, email);

    private Proveedor conCorreo;
    private Proveedor sinCorreo;

    @BeforeEach
    void setUp() {
        conCorreo = proveedor(40L, "Electro Sur", "ventas@electrosur.co");
        sinCorreo = proveedor(41L, "Ferro Andes", "  ");
        when(avisos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(notificaciones.correoActivo(any())).thenReturn(true);
    }

    @Test
    void conCorreoLoEnviaYLoRegistraConElTextoParaWhatsapp() {
        AvisoProveedor a = service.avisar(conCorreo, EventoNotificacion.RFQ_CANCELADA, 9L, null, "La RFQ-000009 fue cancelada.");

        assertEquals(MedioAviso.EMAIL, a.getMedio());
        assertEquals("ventas@electrosur.co", a.getDestino());
        assertEquals("Solicitud de cotización cancelada", a.getAsunto());
        assertEquals("La RFQ-000009 fue cancelada.", a.getMensaje());
        assertEquals(9L, a.getRfqId());
        verify(email).enviar(eq("ventas@electrosur.co"), eq("Solicitud de cotización cancelada"),
                eq("Hola Electro Sur,\n\nLa RFQ-000009 fue cancelada."));
    }

    @Test
    void sinCorreoNoEnviaYQuedaParaCopiar() {
        AvisoProveedor a = service.avisar(sinCorreo, EventoNotificacion.COTIZACION_NO_SELECCIONADA, 9L, null, "Gracias.");

        assertEquals(MedioAviso.SIN_CORREO, a.getMedio());
        assertNull(a.getDestino());
        verify(email, never()).enviar(anyString(), anyString(), anyString());
    }

    @Test
    void conElCorreoDelEventoApagadoNoEnviaPeroLoRegistra() {
        when(notificaciones.correoActivo(EventoNotificacion.ORDEN_EMITIDA)).thenReturn(false);

        AvisoProveedor a = service.avisar(conCorreo, EventoNotificacion.ORDEN_EMITIDA, null, 70L, "Recibió la orden OC-1.");

        assertEquals(MedioAviso.CORREO_DESACTIVADO, a.getMedio());
        assertEquals(70L, a.getOrdenId());
        verify(email, never()).enviar(anyString(), anyString(), anyString());
    }

    @Test
    void siElCorreoFallaElAvisoQuedaIgualYNoSePropagaElError() {
        doThrow(new IllegalStateException("smtp caído")).when(email).enviar(anyString(), anyString(), anyString());

        AvisoProveedor a = service.avisar(conCorreo, EventoNotificacion.COTIZACION_SELECCIONADA, 9L, null, "Ganó.");

        assertEquals(MedioAviso.EMAIL, a.getMedio());
    }

    @Test
    void registrarUnAvisoYaEnviadoYElMensajeLargoSeRecorta() {
        AvisoProveedor a = service.registrar(conCorreo, EventoNotificacion.RFQ_INVITACION, 9L, null, true,
                "Solicitud de cotización RFQ-000009", "x".repeat(1200));

        assertEquals(MedioAviso.EMAIL, a.getMedio());
        assertEquals(1000, a.getMensaje().length());
        assertTrue(a.getMensaje().endsWith("…"));
        verify(email, never()).enviar(anyString(), anyString(), anyString());
    }

    @Test
    void elRegistroDeUnaRfqTraeElNombreDelProveedorYUnaRfqAjenaDa404() {
        Rfq rfq = new Rfq();
        rfq.setId(9L);
        when(rfqs.findById(9L)).thenReturn(Optional.of(rfq));
        AvisoProveedor a = new AvisoProveedor();
        a.setProveedorId(40L);
        a.setEvento(EventoNotificacion.RFQ_INVITACION);
        a.setMedio(MedioAviso.EMAIL);
        a.setAsunto("Solicitud de cotización RFQ-000009");
        a.setMensaje("Lo invitamos a cotizar.");
        when(avisos.deRfq(9L)).thenReturn(List.of(a));
        when(proveedores.findAllById(any())).thenReturn(List.of(conCorreo));

        var lista = service.deRfq(9L);

        assertEquals("Electro Sur", lista.get(0).proveedor());
        assertThrows(NoEncontradoException.class, () -> service.deRfq(99L)); // otra empresa: el filtro no la trae
    }

    private static Proveedor proveedor(Long id, String nombre, String correo) {
        Proveedor p = new Proveedor();
        p.setId(id);
        p.setRazonSocial(nombre);
        p.setCorreoContacto(correo);
        return p;
    }
}
