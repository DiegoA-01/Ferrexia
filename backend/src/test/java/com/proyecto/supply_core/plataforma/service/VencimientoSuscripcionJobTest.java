package com.proyecto.supply_core.plataforma.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.plataforma.entity.Suscripcion;
import com.proyecto.supply_core.plataforma.enums.EstadoSuscripcion;
import com.proyecto.supply_core.plataforma.repository.SuscripcionRepository;
import com.proyecto.supply_core.plataforma.service.ReglaVencimiento.Accion;

class VencimientoSuscripcionJobTest {

    private final SuscripcionRepository suscripciones = mock(SuscripcionRepository.class);
    private final VencimientoSuscripcionPaso paso = mock(VencimientoSuscripcionPaso.class);
    private final VencimientoSuscripcionJob job = new VencimientoSuscripcionJob(suscripciones, paso,
            Clock.fixed(Instant.parse("2027-01-14T11:30:00Z"), ZoneId.of("America/Bogota")));

    private static Suscripcion de(Long empresaId) {
        Suscripcion s = new Suscripcion();
        s.setEmpresaId(empresaId);
        s.setEstado(EstadoSuscripcion.ACTIVA);
        s.setVenceEn(LocalDate.of(2027, 1, 10));
        return s;
    }

    @Test
    void unErrorEnUnaEmpresaNoImpideRevisarLaSiguiente() {
        when(suscripciones.findByVenceEnIsNotNullAndEstadoIn(any())).thenReturn(List.of(de(1L), de(2L)));
        when(paso.revisar(eq(1L), any())).thenThrow(new IllegalStateException("falló"));
        when(paso.revisar(eq(2L), any())).thenReturn(Accion.SUSPENDER);

        job.revisar();

        verify(paso).revisar(1L, LocalDate.of(2027, 1, 14));
        verify(paso).revisar(2L, LocalDate.of(2027, 1, 14));
    }

    @Test
    void soloRevisaPruebaActivaYMorosa() {
        when(suscripciones.findByVenceEnIsNotNullAndEstadoIn(any())).thenReturn(List.of());

        job.revisar();

        verify(suscripciones).findByVenceEnIsNotNullAndEstadoIn(
                java.util.Set.of(EstadoSuscripcion.PRUEBA, EstadoSuscripcion.ACTIVA, EstadoSuscripcion.MOROSA));
    }
}
