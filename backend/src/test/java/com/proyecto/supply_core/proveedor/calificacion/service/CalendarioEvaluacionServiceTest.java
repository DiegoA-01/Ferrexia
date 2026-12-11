package com.proyecto.supply_core.proveedor.calificacion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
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
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.compra.clasificacion.enums.Cuadrante;
import com.proyecto.supply_core.proveedor.calificacion.entity.RevisionProveedor;
import com.proyecto.supply_core.proveedor.calificacion.repository.RevisionProveedorRepository;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.PercepcionProveedor;
import com.proyecto.supply_core.proveedor.repository.EvaluacionProveedorRepository;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/** Calendario de evaluaciones y percepción del proveedor (spec 059). */
class CalendarioEvaluacionServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 11);

    private final EvaluacionProveedorRepository evaluaciones = mock(EvaluacionProveedorRepository.class);
    private final ProveedorRepository proveedores = mock(ProveedorRepository.class);
    private final RevisionProveedorRepository revisiones = mock(RevisionProveedorRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final CalendarioEvaluacionService service = new CalendarioEvaluacionService(evaluaciones, proveedores,
            revisiones, auditoria);

    @BeforeEach
    void sesion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(30L, "c@x.com", "Jefe", Set.of("ADMIN_COMPRAS"), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static Proveedor proveedor(Long id) {
        Proveedor p = new Proveedor();
        p.setId(id);
        p.setRazonSocial("Proveedor " + id);
        return p;
    }

    @Test
    void laFrecuenciaDependeDelCuadranteMasCriticoDelAnio() {
        when(evaluaciones.cuadrantesDesde(any())).thenReturn(List.of(
                new Object[] { 1L, Cuadrante.RUTINARIO }, new Object[] { 1L, Cuadrante.ESTRATEGICO },
                new Object[] { 2L, Cuadrante.CUELLO_BOTELLA }, new Object[] { 3L, Cuadrante.APALANCADO },
                new Object[] { 4L, Cuadrante.RUTINARIO }));
        when(proveedores.findAllById(any())).thenReturn(List.of(proveedor(1L), proveedor(2L), proveedor(3L),
                proveedor(4L)));
        // todos revisados hoy: la próxima revisión queda a su frecuencia
        when(revisiones.ultimasRevisiones()).thenReturn(List.of(
                new Object[] { 1L, HOY.atStartOfDay() }, new Object[] { 2L, HOY.atStartOfDay() },
                new Object[] { 3L, HOY.atStartOfDay() }, new Object[] { 4L, HOY.atStartOfDay() }));

        var filas = service.calendario(HOY);

        assertEquals(List.of(1L, 2L, 3L, 4L), filas.stream().map(f -> f.proveedorId()).toList());
        assertEquals(Cuadrante.ESTRATEGICO, filas.get(0).cuadrante());
        assertEquals(HOY.plusMonths(1), filas.get(0).proxima());
        assertEquals(HOY.plusMonths(1), filas.get(1).proxima()); // cuello de botella: mensual
        assertEquals(HOY.plusMonths(3), filas.get(2).proxima()); // apalancado: trimestral
        assertEquals(HOY.plusMonths(6), filas.get(3).proxima()); // rutinario: semestral
        assertTrue(filas.stream().noneMatch(f -> f.pendiente()));
    }

    @Test
    void sinRevisionEsPendienteHoyYLosPendientesVanPrimero() {
        when(evaluaciones.cuadrantesDesde(any())).thenReturn(List.of(new Object[] { 1L, Cuadrante.RUTINARIO },
                new Object[] { 2L, Cuadrante.RUTINARIO }, new Object[] { 3L, Cuadrante.APALANCADO }));
        when(proveedores.findAllById(any())).thenReturn(List.of(proveedor(1L), proveedor(2L), proveedor(3L)));
        when(revisiones.ultimasRevisiones()).thenReturn(List.of(
                new Object[] { 1L, HOY.minusMonths(7).atStartOfDay() }, // vencida hace un mes
                new Object[] { 3L, HOY.minusMonths(1).atStartOfDay() })); // le falta

        var filas = service.calendario(HOY);

        assertEquals(List.of(1L, 2L, 3L), filas.stream().map(f -> f.proveedorId()).toList());
        assertTrue(filas.get(0).pendiente());
        assertEquals(HOY.minusMonths(1), filas.get(0).proxima());
        assertTrue(filas.get(1).pendiente()); // nunca revisado: pendiente hoy
        assertEquals(HOY, filas.get(1).proxima());
        assertNull(filas.get(1).ultimaRevision());
        assertFalse(filas.get(2).pendiente());
    }

    @Test
    void unProveedorEliminadoNoAparece() {
        Proveedor eliminado = proveedor(1L);
        eliminado.setEliminadoEn(LocalDateTime.now());
        when(evaluaciones.cuadrantesDesde(any())).thenReturn(List.<Object[]>of(new Object[] { 1L, Cuadrante.ESTRATEGICO }));
        when(proveedores.findAllById(any())).thenReturn(List.of(eliminado));

        assertTrue(service.calendario(HOY).isEmpty());
    }

    @Test
    void laPercepcionEnUnRutinarioONoClasificadoEsPercepcionNoAplica() {
        Proveedor p = proveedor(1L);
        when(proveedores.findById(1L)).thenReturn(Optional.of(p));
        when(evaluaciones.cuadrantesDeProveedorDesde(eq(1L), any())).thenReturn(List.of(Cuadrante.RUTINARIO));

        var ex = assertThrows(NegocioException.class,
                () -> service.registrarRevision(1L, "Todo en orden", PercepcionProveedor.NUCLEO));
        assertEquals("PERCEPCION_NO_APLICA", ex.getCodigo());

        when(evaluaciones.cuadrantesDeProveedorDesde(eq(1L), any())).thenReturn(List.of());
        assertEquals("PERCEPCION_NO_APLICA", assertThrows(NegocioException.class,
                () -> service.registrarRevision(1L, "Todo en orden", PercepcionProveedor.MOLESTIA)).getCodigo());
        verify(revisiones, never()).save(any());
        assertNull(p.getPercepcion());
    }

    @Test
    void enUnCriticoGuardaLaRevisionYLaPercepcionDelProveedor() {
        Proveedor p = proveedor(1L);
        when(proveedores.findById(1L)).thenReturn(Optional.of(p));
        when(evaluaciones.cuadrantesDeProveedorDesde(eq(1L), any()))
                .thenReturn(List.of(Cuadrante.APALANCADO, Cuadrante.CUELLO_BOTELLA));
        when(revisiones.save(any())).thenAnswer(i -> i.getArgument(0));

        var r = service.registrarRevision(1L, "  Entregas puntuales  ", PercepcionProveedor.DESARROLLO);

        assertEquals(Cuadrante.CUELLO_BOTELLA, r.cuadrante());
        assertEquals("Entregas puntuales", r.nota());
        assertEquals(30L, r.usuarioId());
        assertEquals(PercepcionProveedor.DESARROLLO, p.getPercepcion());
    }

    @Test
    void unaRevisionSinPercepcionVaEnCualquierCuadranteYNoToucaLaPercepcion() {
        Proveedor p = proveedor(1L);
        p.setPercepcion(PercepcionProveedor.EXPLOTAR);
        when(proveedores.findById(1L)).thenReturn(Optional.of(p));
        when(evaluaciones.cuadrantesDeProveedorDesde(eq(1L), any())).thenReturn(List.of(Cuadrante.RUTINARIO));
        when(revisiones.save(any())).thenAnswer(i -> i.getArgument(0));

        service.registrarRevision(1L, "Revisado", null);

        verify(revisiones).save(any(RevisionProveedor.class));
        assertEquals(PercepcionProveedor.EXPLOTAR, p.getPercepcion());
    }
}
