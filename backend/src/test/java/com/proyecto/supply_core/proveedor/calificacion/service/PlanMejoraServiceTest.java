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

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.exception.ParametroInvalidoException;
import com.proyecto.supply_core.notificacion.enums.EventoNotificacion;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraActualizarRequest;
import com.proyecto.supply_core.proveedor.calificacion.dto.PlanMejoraCerrarRequest;
import com.proyecto.supply_core.proveedor.calificacion.entity.PlanMejora;
import com.proyecto.supply_core.proveedor.calificacion.repository.PlanMejoraRepository;
import com.proyecto.supply_core.proveedor.entity.AvisoProveedor;
import com.proyecto.supply_core.proveedor.entity.Proveedor;
import com.proyecto.supply_core.proveedor.enums.EstadoPlanMejora;
import com.proyecto.supply_core.proveedor.repository.ProveedorRepository;
import com.proyecto.supply_core.proveedor.service.AvisoProveedorService;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/** Plan de mejora (spec 059): comunicar sin datos internos, cerrar y quitar la observación. */
class PlanMejoraServiceTest {

    private final PlanMejoraRepository planes = mock(PlanMejoraRepository.class);
    private final ProveedorRepository proveedores = mock(ProveedorRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final AvisoProveedorService avisos = mock(AvisoProveedorService.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final PlanMejoraService service = new PlanMejoraService(planes, proveedores, usuarios, avisos, auditoria);

    private Proveedor proveedor;
    private PlanMejora plan;

    @BeforeEach
    void preparar() {
        proveedor = new Proveedor();
        proveedor.setId(40L);
        proveedor.setRazonSocial("Tech SAS");
        when(proveedores.findById(40L)).thenReturn(Optional.of(proveedor));
        plan = new PlanMejora();
        plan.setId(7L);
        plan.setProveedorId(40L);
        plan.setHallazgo("Puntaje de noviembre 2026: 62,00 (mínimo 70,00). Indicadores más bajos: Calidad 45,00");
        plan.setAMejorar("Calidad 45,00, Puntualidad 60,00");
        when(planes.bloquear(7L, 40L)).thenReturn(Optional.of(plan));
    }

    @Test
    void comunicarSinAccionOFechaFalla() {
        var ex = assertThrows(NegocioException.class, () -> service.comunicar(40L, 7L));
        assertEquals("PLAN_MEJORA_INCOMPLETO", ex.getCodigo());

        plan.setAccion("Capacitar al personal de despacho");
        assertEquals("PLAN_MEJORA_INCOMPLETO",
                assertThrows(NegocioException.class, () -> service.comunicar(40L, 7L)).getCodigo());
        verify(avisos, never()).avisar(any(), any(), any(), any(), any());
    }

    @Test
    void elMensajeNoLlevaCuadranteNiMinimoNiElHallazgoInterno() {
        plan.setAccion("Capacitar al personal de despacho");
        plan.setFechaCompromiso(LocalDate.of(2027, 1, 15));
        AvisoProveedor aviso = new AvisoProveedor();
        aviso.setId(55L);
        when(avisos.avisar(any(), any(), any(), any(), any())).thenReturn(aviso);

        var r = service.comunicar(40L, 7L);

        ArgumentCaptor<String> mensaje = ArgumentCaptor.forClass(String.class);
        verify(avisos).avisar(eq(proveedor), eq(EventoNotificacion.PLAN_MEJORA_COMUNICADO), eq(null), eq(null),
                mensaje.capture());
        String texto = mensaje.getValue();
        assertTrue(texto.contains("Qué mejorar: Calidad 45,00, Puntualidad 60,00"));
        assertTrue(texto.contains("Capacitar al personal de despacho"));
        assertTrue(texto.contains("15 de enero de 2027"), texto);
        String minusculas = texto.toLowerCase();
        assertFalse(minusculas.contains("mínimo") || minusculas.contains("minimo"));
        assertFalse(minusculas.contains("estratégic") || minusculas.contains("cuadrante") || minusculas.contains("peso"));
        assertFalse(texto.contains("62,00"));
        assertEquals(EstadoPlanMejora.EN_CURSO, r.estado());
        assertEquals(55L, plan.getAvisoProveedorId());
    }

    @Test
    void cerrarSinObservacionFalla() {
        var sinTexto = new PlanMejoraCerrarRequest(EstadoPlanMejora.CUMPLIDO, "  ");
        assertEquals("OBSERVACION_OBLIGATORIA",
                assertThrows(ParametroInvalidoException.class, () -> service.cerrar(40L, 7L, sinTexto)).getCodigo());
        var enCurso = new PlanMejoraCerrarRequest(EstadoPlanMejora.EN_CURSO, "x");
        assertEquals("RESULTADO_INVALIDO",
                assertThrows(ParametroInvalidoException.class, () -> service.cerrar(40L, 7L, enCurso)).getCodigo());
    }

    @Test
    void cerrarGuardaResultadoYImpideCambiosPosteriores() {
        var r = service.cerrar(40L, 7L, new PlanMejoraCerrarRequest(EstadoPlanMejora.CUMPLIDO, "Mejoró la calidad"));

        assertEquals(EstadoPlanMejora.CUMPLIDO, r.estado());
        assertTrue(plan.getCerradoEn() != null);
        var actualizar = new PlanMejoraActualizarRequest("otra", null, null);
        assertEquals("PLAN_MEJORA_CERRADO",
                assertThrows(NegocioException.class, () -> service.actualizar(40L, 7L, actualizar)).getCodigo());
    }

    @Test
    void responsableDeOtraEmpresaEs404() {
        when(usuarios.findById(99L)).thenReturn(Optional.empty());
        var r = new PlanMejoraActualizarRequest("Acción", 99L, LocalDate.now().plusDays(10));
        assertThrows(NoEncontradoException.class, () -> service.actualizar(40L, 7L, r));
    }

    @Test
    void responsableProveedorOInactivoEs404() {
        var externo = new com.proyecto.supply_core.usuario.entity.Usuario();
        externo.setProveedorId(40L);
        when(usuarios.findById(98L)).thenReturn(Optional.of(externo));
        var inactivo = new com.proyecto.supply_core.usuario.entity.Usuario();
        inactivo.setActivo(false);
        when(usuarios.findById(97L)).thenReturn(Optional.of(inactivo));
        var r1 = new PlanMejoraActualizarRequest("Acción", 98L, LocalDate.now().plusDays(10));
        var r2 = new PlanMejoraActualizarRequest("Acción", 97L, LocalDate.now().plusDays(10));
        assertThrows(NoEncontradoException.class, () -> service.actualizar(40L, 7L, r1));
        assertThrows(NoEncontradoException.class, () -> service.actualizar(40L, 7L, r2));
    }

    @Test
    void planEnCursoNoAceptaAccionOFechaNulas() {
        plan.setEstado(EstadoPlanMejora.EN_CURSO);
        plan.setAccion("Capacitar");
        plan.setFechaCompromiso(LocalDate.now().plusDays(5));
        var sinAccion = new PlanMejoraActualizarRequest(" ", null, LocalDate.now().plusDays(5));
        var sinFecha = new PlanMejoraActualizarRequest("Capacitar", null, null);
        assertEquals("PLAN_MEJORA_INCOMPLETO",
                assertThrows(NegocioException.class, () -> service.actualizar(40L, 7L, sinAccion)).getCodigo());
        assertEquals("PLAN_MEJORA_INCOMPLETO",
                assertThrows(NegocioException.class, () -> service.actualizar(40L, 7L, sinFecha)).getCodigo());
    }

    @Test
    void fechaPasadaIgualALaGuardadaSeAcepta() {
        LocalDate ayer = LocalDate.now().minusDays(1);
        plan.setEstado(EstadoPlanMejora.EN_CURSO);
        plan.setAccion("Capacitar");
        plan.setFechaCompromiso(ayer);

        var r = service.actualizar(40L, 7L, new PlanMejoraActualizarRequest("Capacitar más", null, ayer));

        assertEquals(ayer, plan.getFechaCompromiso());
        assertEquals("Capacitar más", plan.getAccion());
        assertTrue(r != null);
    }

    @Test
    void planDeOtroProveedorOEmpresaEs404() {
        assertThrows(NoEncontradoException.class,
                () -> service.cerrar(40L, 8L, new PlanMejoraCerrarRequest(EstadoPlanMejora.CUMPLIDO, "x")));
    }

    @Test
    void fechaPasadaSeRechaza() {
        var r = new PlanMejoraActualizarRequest("Acción", null, LocalDate.now().minusDays(1));
        assertEquals("FECHA_COMPROMISO_PASADA",
                assertThrows(ParametroInvalidoException.class, () -> service.actualizar(40L, 7L, r)).getCodigo());
    }

    @Test
    void abrirManualConUnoVigenteFalla() {
        when(planes.existsByProveedorIdAndEstadoIn(eq(40L), any())).thenReturn(true);
        assertEquals("PLAN_MEJORA_ABIERTO_EXISTE",
                assertThrows(NegocioException.class, () -> service.abrirManual(40L, "Entregas tardías")).getCodigo());
    }

    @Test
    void quitarObservacionExigeMotivoDe10YQueEsteEnObservacion() {
        assertEquals("MOTIVO_OBLIGATORIO",
                assertThrows(ParametroInvalidoException.class, () -> service.quitarObservacion(40L, "corto")).getCodigo());
        assertEquals("PROVEEDOR_NO_EN_OBSERVACION", assertThrows(NegocioException.class,
                () -> service.quitarObservacion(40L, "Ya corrigió sus entregas")).getCodigo());

        proveedor.setEnObservacionDesde(java.time.LocalDateTime.now());
        service.quitarObservacion(40L, "Ya corrigió sus entregas");
        assertFalse(proveedor.estaEnObservacion());
        verify(proveedores).save(proveedor);
    }
}
