package com.proyecto.supply_core.plataforma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.plataforma.dto.PagoDtos.FijarVencimiento;
import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.AccionPlataforma;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.enums.Situacion;
import com.proyecto.supply_core.plataforma.repository.PagoSuscripcionRepository;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.security.context.PlataformaActual;
import com.proyecto.supply_core.security.context.PlataformaAutenticada;

class SuscripcionPlataformaServiceTest {

    private final SuscripcionRepository suscripciones = mock(SuscripcionRepository.class);
    private final PagoSuscripcionRepository pagos = mock(PagoSuscripcionRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final PlataformaAuditoriaService auditoria = mock(PlataformaAuditoriaService.class);
    private final SuscripcionPlataformaService service = new SuscripcionPlataformaService(suscripciones, pagos, empresas,
            auditoria, Clock.fixed(Instant.parse("2027-01-08T15:00:00Z"), ZoneId.of("America/Bogota")));

    private Suscripcion suscripcion;

    @BeforeEach
    void setUp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(PlataformaActual.ATRIBUTO, new PlataformaAutenticada(3L, "dueno@x.com", "Dueño"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        suscripcion = new Suscripcion();
        suscripcion.setEmpresaId(8L);
        suscripcion.setEstado(EstadoSuscripcion.ACTIVA);
        suscripcion.setVenceEn(LocalDate.of(2027, 1, 10));
        when(empresas.findById(8L)).thenReturn(Optional.of(new Empresa()));
        when(suscripciones.findByEmpresaId(8L)).thenReturn(Optional.of(suscripcion));
        when(suscripciones.bloquearPorEmpresa(8L)).thenReturn(Optional.of(suscripcion));
        when(pagos.findTopByEmpresaIdAndEstadoOrderByRecibidoEnDescIdDesc(any(), any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void laSituacionYLosDiasLosCalculaElServidor() {
        var r = service.obtener(8L);

        assertEquals(Situacion.POR_VENCER, r.situacion());
        assertEquals(2L, r.diasParaVencer());
        assertEquals(LocalDate.of(2027, 1, 13), r.graciaHasta());
        assertNull(r.ultimoPagoRecibido());
    }

    @Test
    void fijarElVencimientoNoCambiaElEstadoYQuedaAuditado() {
        var r = service.fijarVencimiento(8L, new FijarVencimiento(LocalDate.of(2027, 3, 1), " Cortesía "));

        assertEquals(LocalDate.of(2027, 3, 1), suscripcion.getVenceEn());
        assertEquals(EstadoSuscripcion.ACTIVA, suscripcion.getEstado());
        assertEquals(Situacion.AL_DIA, r.situacion());
        verify(auditoria).registrar(eq(3L), eq(AccionPlataforma.SUSCRIPCION_VENCIMIENTO), eq(8L), eq(true), anyString());
    }

    @Test
    void unaCanceladaNoAdmiteVencimiento() {
        suscripcion.setEstado(EstadoSuscripcion.CANCELADA);

        var e = assertThrows(NegocioException.class,
                () -> service.fijarVencimiento(8L, new FijarVencimiento(LocalDate.of(2027, 3, 1), "x")));
        assertEquals("SUSCRIPCION_CANCELADA", e.getCodigo());
    }
}
