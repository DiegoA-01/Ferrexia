package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.TipoAvisoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.AvisoSuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion;
import com.proyecto.supply_core.security.repository.RefreshTokenRepository;

class VencimientoSuscripcionPasoTest {

    private static final LocalDate VENCE = LocalDate.of(2027, 1, 10);

    private final SuscripcionRepository suscripciones = mock(SuscripcionRepository.class);
    private final AvisoSuscripcionRepository avisos = mock(AvisoSuscripcionRepository.class);
    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final RefreshTokenRepository refresh = mock(RefreshTokenRepository.class);
    private final AccesoEmpresaService acceso = mock(AccesoEmpresaService.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final VencimientoSuscripcionPaso paso = new VencimientoSuscripcionPaso(suscripciones, avisos,
            notificaciones, refresh, acceso, auditoria,
            Clock.fixed(Instant.parse("2027-01-14T11:30:00Z"), ZoneId.of("America/Bogota")));

    private Suscripcion s;

    @BeforeEach
    void setUp() {
        s = new Suscripcion();
        s.setEmpresaId(8L);
        s.setEstado(EstadoSuscripcion.ACTIVA);
        s.setVenceEn(VENCE);
        when(suscripciones.bloquearPorEmpresa(8L)).thenReturn(Optional.of(s));
        when(avisos.primerDia(anyLong(), any(), any())).thenReturn(Optional.empty());
        when(avisos.anotarSiNoExiste(anyLong(), any(), anyString(), any())).thenReturn(1);
        when(notificaciones.notificarRol(anyString(), any(), anyString())).thenReturn(2);
    }

    @Test
    void elAvisoPrevioSeAnotaYSeEntregaAlDueno() {
        var hecha = paso.revisar(8L, LocalDate.of(2027, 1, 7));

        assertEquals(Accion.AVISO_PREVIO, hecha);
        verify(avisos).anotarSiNoExiste(8L, VENCE, "POR_VENCER", LocalDate.of(2027, 1, 7));
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(notificaciones).notificarRol(eq("ADMIN_SISTEMA"), eq(EventoNotificacion.SUSCRIPCION_POR_VENCER),
                texto.capture());
        assertTrue(texto.getValue().contains("10/01/2027"));
        verify(avisos).fijarDestinatarios(8L, VENCE, "POR_VENCER", LocalDate.of(2027, 1, 7), 2);
        verify(auditoria).registrar(isNull(), eq(AccionPlataforma.SUSCRIPCION_AVISO), eq(8L), eq(true), anyString());
    }

    @Test
    void siElAvisoYaFueAnotadoPorOtraInstanciaNoNotifica() {
        when(avisos.anotarSiNoExiste(anyLong(), any(), anyString(), any())).thenReturn(0);

        var hecha = paso.revisar(8L, LocalDate.of(2027, 1, 7));

        assertEquals(Accion.NADA, hecha);
        verify(notificaciones, never()).notificarRol(anyString(), any(), anyString());
        verify(auditoria, never()).registrar(any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void conAvisoPrevioYaEnviadoNoRepite() {
        when(avisos.existsByEmpresaIdAndVenceEnAndTipo(8L, VENCE, TipoAvisoSuscripcion.POR_VENCER)).thenReturn(true);

        assertEquals(Accion.NADA, paso.revisar(8L, LocalDate.of(2027, 1, 8)));
        verify(avisos, never()).anotarSiNoExiste(anyLong(), any(), anyString(), any());
    }

    @Test
    void elPrimerAvisoDeGraciaDiceHastaCuandoPagar() {
        var hecha = paso.revisar(8L, VENCE);

        assertEquals(Accion.AVISO_GRACIA, hecha);
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(notificaciones).notificarRol(eq("ADMIN_SISTEMA"), eq(EventoNotificacion.SUSCRIPCION_EN_GRACIA),
                texto.capture());
        assertEquals("Tu suscripción venció el 10/01/2027. Tienes hasta el 13/01/2027 para pagar; el 14/01/2027 se "
                + "suspende el servicio.", texto.getValue());
    }

    @Test
    void enPruebaElTextoHablaDelPeriodoDePrueba() {
        s.setEstado(EstadoSuscripcion.PRUEBA);

        paso.revisar(8L, LocalDate.of(2027, 1, 8));

        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(notificaciones).notificarRol(anyString(), eq(EventoNotificacion.SUSCRIPCION_POR_VENCER), texto.capture());
        assertTrue(texto.getValue().startsWith("Tu periodo de prueba en Ferrexia termina el 10/01/2027"));
    }

    @Test
    void alQuintoDiaSuspendeCorreSesionesYAudita() {
        when(avisos.primerDia(8L, VENCE, TipoAvisoSuscripcion.GRACIA)).thenReturn(Optional.of(VENCE));

        var hecha = paso.revisar(8L, LocalDate.of(2027, 1, 14));

        assertEquals(Accion.SUSPENDER, hecha);
        assertEquals(EstadoSuscripcion.SUSPENDIDA, s.getEstado());
        assertTrue(s.isSuspensionAutomatica());
        assertEquals("Suspendida por falta de pago: venció el 10/01/2027", s.getMotivoEstado());
        verify(refresh).revocarDeEmpresa(eq(8L), any());
        verify(notificaciones).notificarRol(eq("ADMIN_SISTEMA"), eq(EventoNotificacion.SUSCRIPCION_SUSPENDIDA),
                anyString());
        verify(acceso).invalidar(8L);
        verify(auditoria).registrar(isNull(), eq(AccionPlataforma.SUSCRIPCION_SUSPENDER_AUTO), eq(8L), eq(true),
                anyString());
    }

    @Test
    void sinAvisoDeGraciaPrevioNoSuspendeSoloAvisa() {
        var hecha = paso.revisar(8L, LocalDate.of(2027, 1, 20));

        assertEquals(Accion.AVISO_GRACIA, hecha);
        assertEquals(EstadoSuscripcion.ACTIVA, s.getEstado());
        verify(refresh, never()).revocarDeEmpresa(anyLong(), any());
    }

    @Test
    void siPagoMientrasTantoNoHaceNada() {
        s.setVenceEn(LocalDate.of(2027, 2, 10));
        when(avisos.primerDia(anyLong(), any(), any())).thenReturn(Optional.of(VENCE));

        assertEquals(Accion.NADA, paso.revisar(8L, LocalDate.of(2027, 1, 14)));
        assertEquals(EstadoSuscripcion.ACTIVA, s.getEstado());
        verify(notificaciones, never()).notificarRol(anyString(), any(), anyString());
        verify(avisos, never()).anotarSiNoExiste(anyLong(), any(), anyString(), any());
    }

    @Test
    void sinVencimientoNoEntraAlCiclo() {
        s.setVenceEn(null);

        assertEquals(Accion.NADA, paso.revisar(8L, LocalDate.of(2027, 1, 14)));
        verify(avisos, never()).anotarSiNoExiste(anyLong(), any(), anyString(), any());
    }
}
