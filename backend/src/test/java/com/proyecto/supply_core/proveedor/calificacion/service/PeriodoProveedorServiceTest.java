package com.proyecto.supply_core.proveedor.calificacion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.proveedor.calificacion.entity.PeriodoProveedor;
import com.proyecto.supply_core.proveedor.calificacion.entity.PlanMejora;
import com.proyecto.supply_core.proveedor.calificacion.repository.PeriodoProveedorRepository;
import com.proyecto.supply_core.proveedor.calificacion.repository.PlanMejoraRepository;
import com.proyecto.supply_core.proveedor.dto.IndicadoresEvaluacion;
import com.proyecto.supply_core.proveedor.entity.EvaluacionProveedor;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;
import com.proyecto.supply_core.proveedor.repository.EvaluacionProveedorRepository;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;

/** Periodos, plan de mejora automático y observación de proveedores (spec 059, D43 y D62). */
class PeriodoProveedorServiceTest {

    private static final YearMonth NOVIEMBRE = YearMonth.of(2026, 11);
    private static final LocalDate PRIMERO_NOV = LocalDate.of(2026, 11, 1);

    private final EvaluacionProveedorRepository evaluaciones = mock(EvaluacionProveedorRepository.class);
    private final PeriodoProveedorRepository periodos = mock(PeriodoProveedorRepository.class);
    private final PlanMejoraRepository planes = mock(PlanMejoraRepository.class);
    private final ProveedorRepository proveedores = mock(ProveedorRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final PeriodoProveedorService service = new PeriodoProveedorService(evaluaciones, periodos, planes,
            proveedores, empresas, notificaciones, auditoria);

    private Proveedor proveedor;

    @BeforeEach
    void preparar() {
        EmpresaContexto.fijar(1L);
        Empresa e = new Empresa();
        e.setId(1L);
        when(empresas.findById(1L)).thenReturn(Optional.of(e)); // mínimo 70,00 por defecto
        proveedor = new Proveedor();
        proveedor.setId(40L);
        proveedor.setRazonSocial("Tech SAS");
        when(proveedores.findById(40L)).thenReturn(Optional.of(proveedor));
        when(periodos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(planes.save(any())).thenAnswer(i -> {
            PlanMejora p = i.getArgument(0);
            p.setId(900L);
            return p;
        });
    }

    @AfterEach
    void limpiar() {
        EmpresaContexto.limpiar();
    }

    private static BigDecimal n(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    /** Evaluación con score dado, calidad dada y el resto de indicadores en 90. */
    private static EvaluacionProveedor evaluacion(String score, String calidad, String puntualidad) {
        var i = new IndicadoresEvaluacion(n(puntualidad), n("90"), n("90"), n(calidad), n("90"), n("90"));
        return new EvaluacionProveedor(40L, 1L, i, n(score), null, null);
    }

    private void conEvaluaciones(EvaluacionProveedor... e) {
        when(evaluaciones.delPeriodo(any(), any())).thenReturn(List.of(e));
    }

    @Test
    void elPuntajeDelMesEsElPromedioDeSusEvaluaciones() {
        conEvaluaciones(evaluacion("80", "80", "80"), evaluacion("91", "91", "91"), evaluacion("85.5", "85", "86"));

        var r = service.procesar(NOVIEMBRE);

        ArgumentCaptor<PeriodoProveedor> guardado = ArgumentCaptor.forClass(PeriodoProveedor.class);
        verify(periodos).save(guardado.capture());
        assertEquals(new BigDecimal("85.50"), guardado.getValue().getPuntaje()); // (80 + 91 + 85,5) / 3 = 85,5
        assertEquals(3, guardado.getValue().getEvaluaciones());
        assertEquals(PRIMERO_NOV, guardado.getValue().getPeriodo());
        assertEquals(new BigDecimal("70.00"), guardado.getValue().getMinimo());
        assertFalse(guardado.getValue().isBajoMinimo());
        assertEquals(1, r.proveedores());
        assertEquals(0, r.planesAbiertos());
        verify(planes, never()).save(any());
    }

    @Test
    void igualAlMinimoNoEsBajo() {
        conEvaluaciones(evaluacion("70.00", "70", "70"));

        var r = service.procesar(NOVIEMBRE);

        assertEquals(0, r.bajoMinimo());
        verify(planes, never()).save(any());
    }

    @Test
    void bajoElMinimoAbrePlanConLosDosIndicadoresMasBajosYNotifica() {
        conEvaluaciones(evaluacion("60", "40", "55"), evaluacion("64", "50", "65"));

        var r = service.procesar(NOVIEMBRE);

        assertEquals(1, r.planesAbiertos());
        ArgumentCaptor<PlanMejora> plan = ArgumentCaptor.forClass(PlanMejora.class);
        verify(planes).save(plan.capture());
        assertEquals(EstadoPlanMejora.ABIERTO, plan.getValue().getEstado());
        assertTrue(plan.getValue().getHallazgo().contains("62,00"), plan.getValue().getHallazgo());
        assertTrue(plan.getValue().getHallazgo().contains("mínimo 70,00"));
        // calidad promedia 45 y puntualidad 60: los dos más bajos, de menor a mayor
        assertEquals("Calidad 45,00, Puntualidad 60,00", plan.getValue().getAMejorar());
        verify(notificaciones).notificarRoles(anyCollection(), eq(EventoNotificacion.PLAN_MEJORA_ABIERTO), anyString());
        verify(auditoria).exito(eq(AccionAuditoria.PLAN_MEJORA_ABRIR), any(), eq(900L), anyString());
    }

    @Test
    void conUnPlanAbiertoNoAbreOtro() {
        conEvaluaciones(evaluacion("50", "50", "50"));
        when(planes.existsByProveedorIdAndEstadoIn(eq(40L), any())).thenReturn(true);

        var r = service.procesar(NOVIEMBRE);

        assertEquals(1, r.bajoMinimo());
        assertEquals(0, r.planesAbiertos());
        verify(planes, never()).save(any());
    }

    @Test
    void dosMesesEvaluadosBajoElMinimoMarcanAunqueFalteUnMesEnMedio() {
        conEvaluaciones(evaluacion("50", "50", "50"));
        // el periodo anterior es el de septiembre: octubre no tuvo evaluaciones y no cuenta
        when(periodos.findFirstByProveedorIdAndPeriodoLessThanOrderByPeriodoDesc(40L, PRIMERO_NOV))
                .thenReturn(Optional.of(new PeriodoProveedor(40L, LocalDate.of(2026, 9, 1), n("55.00"), 2, n("70.00"),
                        true)));

        var r = service.procesar(NOVIEMBRE);

        assertEquals(1, r.marcadosEnObservacion());
        assertTrue(proveedor.estaEnObservacion());
        assertTrue(proveedor.getEnObservacionMotivo().startsWith("Dos periodos seguidos bajo el mínimo"));
        verify(notificaciones).notificarRoles(anyCollection(), eq(EventoNotificacion.PROVEEDOR_EN_OBSERVACION),
                anyString());
        verify(auditoria).exito(eq(AccionAuditoria.PROVEEDOR_OBSERVACION_MARCAR), any(), eq(40L), anyString());
    }

    @Test
    void siElAnteriorEstabaSobreElMinimoNoMarca() {
        conEvaluaciones(evaluacion("50", "50", "50"));
        when(periodos.findFirstByProveedorIdAndPeriodoLessThanOrderByPeriodoDesc(40L, PRIMERO_NOV))
                .thenReturn(Optional.of(new PeriodoProveedor(40L, LocalDate.of(2026, 10, 1), n("85.00"), 2, n("70.00"),
                        false)));

        var r = service.procesar(NOVIEMBRE);

        assertEquals(0, r.marcadosEnObservacion());
        assertFalse(proveedor.estaEnObservacion());
    }

    @Test
    void elMismoMesProcesadoDosVecesNoDuplica() {
        conEvaluaciones(evaluacion("50", "50", "50"));
        when(periodos.existsByProveedorIdAndPeriodo(40L, PRIMERO_NOV)).thenReturn(true);

        var r = service.procesar(NOVIEMBRE);

        assertEquals(0, r.proveedores());
        verify(periodos, never()).save(any());
        verify(planes, never()).save(any());
    }

    @Test
    void planCumplidoYMesSobreElMinimoQuitanLaMarca() {
        proveedor.setEnObservacionDesde(LocalDateTime.now().minusDays(40));
        proveedor.setEnObservacionMotivo("Dos periodos seguidos bajo el mínimo");
        conEvaluaciones(evaluacion("88", "88", "88"));
        when(planes.existsByProveedorIdAndEstadoAndCerradoEnGreaterThanEqualAndCerradoEnBefore(eq(40L),
                eq(EstadoPlanMejora.CUMPLIDO), any(), any())).thenReturn(true);

        var r = service.procesar(NOVIEMBRE);

        assertEquals(1, r.observacionesQuitadas());
        assertFalse(proveedor.estaEnObservacion());
        assertNull(proveedor.getEnObservacionMotivo());
        verify(auditoria).exito(eq(AccionAuditoria.PROVEEDOR_OBSERVACION_QUITAR), any(), eq(40L), anyString());
    }

    @Test
    void unPlanCumplidoViejoAnteriorALaObservacionNoLibera() {
        LocalDateTime desde = LocalDateTime.now().minusDays(40);
        proveedor.setEnObservacionDesde(desde);
        conEvaluaciones(evaluacion("88", "88", "88"));
        // el plan 1 CUMPLIDO es anterior a la observación: la consulta por rango [desde, fin de mes) no lo ve
        when(planes.existsByProveedorIdAndEstadoAndCerradoEnGreaterThanEqualAndCerradoEnBefore(eq(40L),
                eq(EstadoPlanMejora.CUMPLIDO), eq(desde), any())).thenReturn(false);

        var r = service.procesar(NOVIEMBRE);

        assertEquals(0, r.observacionesQuitadas());
        assertNotNull(proveedor.getEnObservacionDesde());
        verify(planes).existsByProveedorIdAndEstadoAndCerradoEnGreaterThanEqualAndCerradoEnBefore(eq(40L),
                eq(EstadoPlanMejora.CUMPLIDO), eq(desde), any());
    }

    @Test
    void sinPlanCumplidoLaMarcaSeQuedaAunqueElMesPase() {
        proveedor.setEnObservacionDesde(LocalDateTime.now().minusDays(40));
        conEvaluaciones(evaluacion("88", "88", "88"));

        var r = service.procesar(NOVIEMBRE);

        assertEquals(0, r.observacionesQuitadas());
        assertNotNull(proveedor.getEnObservacionDesde());
    }

    @Test
    void unProveedorEliminadoSeSalta() {
        proveedor.setEliminadoEn(LocalDateTime.now());
        conEvaluaciones(evaluacion("50", "50", "50"));

        var r = service.procesar(NOVIEMBRE);

        assertEquals(0, r.proveedores());
        verify(periodos, never()).save(any());
    }
}
