package com.proyecto.supply_core.caja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.enums.EntidadAuditada;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.caja.enums.AccionAutorizada;
import com.proyecto.supply_core.caja.repository.AutorizacionSupervisorRepository;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/** El Dueño autoriza sin PIN (D24); los demás roles siguen necesitando el permiso de otro supervisor. */
@ExtendWith(MockitoExtension.class)
class AutorizacionServiceTest {

    private final com.proyecto.supply_core.grupo.service.DuenoVinculos duenoVinculos =
            com.proyecto.supply_core.grupo.service.DuenoDePrueba.conVinculoSiEsAdministrador();

    @Mock private AutorizacionSupervisorRepository autorizacionRepository;
    @Mock private TurnoCajaRepository turnoRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditoriaService auditoriaService;

    private AutorizacionService servicio;

    /** Arma el servicio con sus dependencias simuladas. */
    @BeforeEach
    void crear() {
        servicio = new AutorizacionService(autorizacionRepository, turnoRepository, usuarioRepository, passwordEncoder,
                auditoriaService, duenoVinculos);
    }

    /** Limpia la sesión del hilo. */
    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    /** @param rol rol de la persona 7 en la sesión */
    private static void sesion(String rol) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO,
                new UsuarioAutenticado(7L, "persona@x.com", "Persona", Set.of(rol), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    /** Sin token, el Dueño queda como su propio supervisor y la auditoría lo marca. */
    @Test
    void duenoSinTokenSeAutorizaASiMismoYQuedaAuditado() {
        sesion("ADMIN_SISTEMA");
        for (AccionAutorizada accion : AccionAutorizada.values()) {
            assertThat(servicio.consumir(null, accion, 3L, 9L)).isEqualTo(7L);
            assertThat(servicio.consumir("  ", accion, 3L, null)).isEqualTo(7L);
        }
        verify(auditoriaService, org.mockito.Mockito.atLeastOnce()).exito(eq(AccionAuditoria.AUTORIZACION_OTORGAR),
                eq(EntidadAuditada.TURNO_CAJA), eq(3L), contains("autorizado por el dueño (él mismo)"));
        verify(autorizacionRepository, never()).bloquearPorToken(org.mockito.ArgumentMatchers.anyString());
    }

    /** Cajero y supervisor sin token siguen recibiendo AUTORIZACION_REQUERIDA, sin auditoría de autorización. */
    @Test
    void otrosRolesSinTokenSiguenSinPoderHacerlo() {
        for (String rol : new String[] { "CAJERO", "SUPERVISOR_VENTAS" }) {
            sesion(rol);
            assertThatThrownBy(() -> servicio.consumir(null, AccionAutorizada.ANULAR_VENTA, 3L, 9L))
                    .isInstanceOfSatisfying(NegocioException.class,
                            e -> assertThat(e.getCodigo()).isEqualTo("AUTORIZACION_REQUERIDA"));
        }
        verify(auditoriaService, never()).exito(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                anyLong(), org.mockito.ArgumentMatchers.anyString());
    }

    /** Un administrador sin vínculo a una cuenta de dueño no se autoriza solo (spec 065, D72). */
    @Test
    void unAdministradorSinVinculoDeDuenoNoSeAutorizaSolo() {
        sesion("ADMIN_SISTEMA");
        org.mockito.Mockito.when(duenoVinculos.sesionEsDueno()).thenReturn(false);

        assertThatThrownBy(() -> servicio.consumir(null, AccionAutorizada.ANULAR_VENTA, 3L, 9L))
                .isInstanceOfSatisfying(NegocioException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("AUTORIZACION_REQUERIDA"));
    }

    /** Con el turno en arqueo (spec 066) no se otorga ninguna autorización: TURNO_EN_ARQUEO. */
    @Test
    void conElTurnoEnArqueoNoSeAutoriza() {
        sesion("CAJERO");
        com.proyecto.supply_core.caja.entity.TurnoCaja t = new com.proyecto.supply_core.caja.entity.TurnoCaja();
        t.setId(3L);
        t.setEstado(com.proyecto.supply_core.caja.enums.EstadoTurno.EN_ARQUEO);
        org.mockito.Mockito.when(turnoRepository.findById(3L)).thenReturn(java.util.Optional.of(t));

        assertThatThrownBy(() -> servicio.otorgar(new com.proyecto.supply_core.caja.dto.AutorizacionRequest("sup@x.com", "123456",
                AccionAutorizada.RETIRO, 3L, null)))
                .isInstanceOf(NegocioException.class).extracting(e -> ((NegocioException) e).getCodigo())
                .isEqualTo("TURNO_EN_ARQUEO");
    }
}
