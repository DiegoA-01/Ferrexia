package com.proyecto.supply_core.proveedor.calificacion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.proveedor.calificacion.dto.PesosIndicadores;
import com.proyecto.supply_core.proveedor.calificacion.entity.PesosCalificacion;
import com.proyecto.supply_core.proveedor.calificacion.repository.PesosCalificacionRepository;

/** Pesos para calificar proveedores y puntaje mínimo (spec 059, D60 y D61). */
class PesosCalificacionServiceTest {

    private final PesosCalificacionRepository repository = mock(PesosCalificacionRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final PesosCalificacionService service = new PesosCalificacionService(repository, empresas, auditoria);

    @BeforeEach
    void empresa() {
        EmpresaContexto.fijar(1L);
    }

    @AfterEach
    void limpiar() {
        EmpresaContexto.limpiar();
    }

    private static PesosIndicadores pesos(String pu, String ca, String cl, String pr, String re, String in) {
        return new PesosIndicadores(new BigDecimal(pu), new BigDecimal(ca), new BigDecimal(cl), new BigDecimal(pr),
                new BigDecimal(re), new BigDecimal(in));
    }

    @Test
    void sumaDe99_99o100_01SeRechaza() {
        var corta = assertThrows(NegocioException.class,
                () -> service.cambiar(Cuadrante.ESTRATEGICO, pesos("25", "15", "25", "10", "15", "9.99")));
        assertEquals("PESOS_NO_SUMAN_100", corta.getCodigo());
        var larga = assertThrows(NegocioException.class,
                () -> service.cambiar(Cuadrante.ESTRATEGICO, pesos("25", "15", "25", "10", "15", "10.01")));
        assertEquals("PESOS_NO_SUMAN_100", larga.getCodigo());
        verify(repository, never()).save(any());
    }

    @Test
    void valorNegativoMayorACienOConTresDecimalesSeRechaza() {
        assertEquals("PESO_INVALIDO", assertThrows(ParametroInvalidoException.class,
                () -> service.cambiar(Cuadrante.RUTINARIO, pesos("-5", "35", "25", "25", "10", "10"))).getCodigo());
        assertEquals("PESO_INVALIDO", assertThrows(ParametroInvalidoException.class,
                () -> service.cambiar(Cuadrante.RUTINARIO, pesos("101", "0", "0", "0", "0", "-1"))).getCodigo());
        assertEquals("PESO_INVALIDO", assertThrows(ParametroInvalidoException.class,
                () -> service.cambiar(Cuadrante.RUTINARIO, pesos("20.005", "19.995", "20", "20", "10", "10"))).getCodigo());
    }

    @Test
    void cambiarCierraLaActivaYCreaOtra() {
        PesosCalificacion anterior = new PesosCalificacion(Cuadrante.APALANCADO, pesos("15", "15", "15", "35", "10", "10"),
                null, LocalDateTime.now().minusDays(3));
        anterior.setId(5L);
        when(repository.bloquearVigente(Cuadrante.APALANCADO)).thenReturn(Optional.of(anterior));
        when(repository.save(any())).thenAnswer(i -> {
            PesosCalificacion p = i.getArgument(0);
            p.setId(6L);
            return p;
        });

        var r = service.cambiar(Cuadrante.APALANCADO, pesos("10", "10", "10", "50", "10", "10"));

        assertFalse(anterior.isActivo());
        assertTrue(anterior.getVigenteHasta() != null);
        verify(repository).saveAndFlush(anterior);
        assertTrue(r.activo());
        assertEquals(6L, r.id());
        assertEquals(new BigDecimal("50"), r.pesos().precio());
        verify(auditoria).exito(eq(AccionAuditoria.PESOS_CALIFICACION_CAMBIAR), any(), eq(6L), any());
    }

    @Test
    void minimoFueraDeRangoSeRechazaYValidoSeGuardaAuditado() {
        assertThrows(ParametroInvalidoException.class, () -> service.cambiarMinimo(new BigDecimal("100.01")));
        assertThrows(ParametroInvalidoException.class, () -> service.cambiarMinimo(new BigDecimal("-0.01")));
        assertThrows(ParametroInvalidoException.class, () -> service.cambiarMinimo(new BigDecimal("70.123")));
        verify(empresas, never()).save(any());

        Empresa e = new Empresa();
        e.setId(1L);
        when(empresas.findById(1L)).thenReturn(Optional.of(e));
        when(repository.findByActivoTrue()).thenReturn(java.util.List.of());

        var r = service.cambiarMinimo(new BigDecimal("80"));

        assertEquals(new BigDecimal("80.00"), e.getPuntajeMinimoProveedor());
        assertEquals(new BigDecimal("80.00"), r.puntajeMinimo());
        ArgumentCaptor<String> detalle = ArgumentCaptor.forClass(String.class);
        verify(auditoria).exito(eq(AccionAuditoria.PUNTAJE_MINIMO_CAMBIAR), any(), eq(1L), detalle.capture());
        assertTrue(detalle.getValue().contains("antes=70.00") && detalle.getValue().contains("ahora=80.00"));
    }

    @Test
    void sembrarInicialesCreaLosCuatroCuadrantesConLaTablaDeD60() {
        when(repository.findByCuadranteAndActivoTrue(any())).thenReturn(Optional.empty());

        service.sembrarIniciales();

        ArgumentCaptor<PesosCalificacion> guardados = ArgumentCaptor.forClass(PesosCalificacion.class);
        verify(repository, org.mockito.Mockito.times(4)).save(guardados.capture());
        for (PesosCalificacion p : guardados.getAllValues()) {
            assertEquals(0, new BigDecimal("100").compareTo(p.pesos().suma()), "suma de " + p.getCuadrante());
        }
        var estrategico = guardados.getAllValues().stream().filter(p -> p.getCuadrante() == Cuadrante.ESTRATEGICO)
                .findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("25").compareTo(estrategico.getPuntualidad()));
        assertEquals(0, new BigDecimal("10").compareTo(estrategico.getPrecio()));
    }
}
