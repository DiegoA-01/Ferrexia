package com.proyecto.supply_core.compra.enlace.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.compra.enlace.entity.EnlaceCotizacion;
import com.proyecto.supply_core.compra.enlace.repository.EnlaceCotizacionRepository;
import com.proyecto.supply_core.compra.rfq.entity.Rfq;
import com.proyecto.supply_core.compra.rfq.repository.RfqRepository;
import com.proyecto.supply_core.notificacion.email.EmailClient;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.proveedor.service.AvisoProveedorService;

/** Spec 051: la invitación a cotizar queda en el registro de avisos, sin el enlace. */
class EnlaceCotizacionAvisoTest {

    private final EnlaceCotizacionRepository enlaces = mock(EnlaceCotizacionRepository.class);
    private final FirmaEnlace firma = mock(FirmaEnlace.class);
    private final EmailClient email = mock(EmailClient.class);
    private final AvisoProveedorService avisos = mock(AvisoProveedorService.class);
    private final EnlaceCotizacionService service = new EnlaceCotizacionService(enlaces, mock(RfqRepository.class),
            mock(ProveedorRepository.class), firma, email, mock(AuditoriaService.class), "https://ferrexia.co/");

    private Rfq rfq;

    @BeforeEach
    void setUp() {
        service.setAvisoProveedor(avisos);
        rfq = new Rfq();
        rfq.setId(9L);
        rfq.setConsecutivo("RFQ-000009");
        rfq.setFechaLimite(LocalDateTime.now().plusDays(3));
        when(enlaces.findByRfqIdAndProveedorId(any(), any())).thenReturn(Optional.empty());
        when(enlaces.save(any())).thenAnswer(i -> {
            EnlaceCotizacion e = i.getArgument(0);
            e.setId(5L);
            e.setEmpresaId(1L);
            return e;
        });
        when(firma.token(any(), any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn("5.FIRMA-SECRETA");
    }

    @Test
    void conCorreoSaleElEnlaceYElRegistroNoLoGuarda() {
        rfq.invitar(proveedor(40L, "ventas@electrosur.co"));

        service.crearAlAbrir(rfq);

        verify(email).enviar(eq("ventas@electrosur.co"), anyString(), argThat(c -> c.contains("FIRMA-SECRETA")));
        ArgumentCaptor<String> mensaje = ArgumentCaptor.forClass(String.class);
        verify(avisos).registrar(any(), eq(EventoNotificacion.RFQ_INVITACION), eq(9L), isNull(), eq(true), anyString(),
                mensaje.capture());
        assertFalse(mensaje.getValue().contains("FIRMA-SECRETA"));
    }

    @Test
    void sinCorreoNoSaleNadaYQuedaRegistradoParaCopiarElEnlace() {
        rfq.invitar(proveedor(41L, null));

        service.crearAlAbrir(rfq);

        verify(email, never()).enviar(anyString(), anyString(), anyString());
        verify(avisos).registrar(any(), eq(EventoNotificacion.RFQ_INVITACION), eq(9L), isNull(), eq(false), anyString(),
                argThat(m -> m.contains("Enlaces para cotizar")));
    }

    private static Proveedor proveedor(Long id, String correo) {
        Proveedor p = new Proveedor();
        p.setId(id);
        p.setRazonSocial("Proveedor " + id);
        p.setCorreoContacto(correo);
        return p;
    }
}
