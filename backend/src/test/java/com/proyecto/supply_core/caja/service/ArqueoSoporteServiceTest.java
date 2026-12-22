package com.proyecto.supply_core.caja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse.SoporteArqueo;
import com.proyecto.supply_core.caja.entity.Caja;
import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.documento.dto.DocumentoResponse;
import com.proyecto.supply_core.documento.enums.EntidadDocumento;
import com.proyecto.supply_core.documento.service.DocumentoService;
import com.proyecto.supply_core.grupo.service.DuenoDePrueba;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/** Soportes del arqueo (spec 066): quién los sube, en qué estados, cuántos y la auditoría. */
@ExtendWith(MockitoExtension.class)
class ArqueoSoporteServiceTest {

    private final com.proyecto.supply_core.grupo.service.DuenoVinculos duenoVinculos = DuenoDePrueba.conVinculoSiEsAdministrador();

    @Mock private TurnoCajaRepository turnoRepository;
    @Mock private DocumentoService documentoService;
    @Mock private AuditoriaService auditoriaService;

    private ArqueoRepositoriosEnMemoria memoria;
    private ArqueoSoporteService servicio;
    private TurnoCaja turno;
    private final MockMultipartFile archivo = new MockMultipartFile("archivo", "datafono.pdf", "application/pdf",
            "%PDF-1.7".getBytes());

    /** Arma el servicio y un turno abierto del cajero 7. */
    @BeforeEach
    void crear() {
        memoria = new ArqueoRepositoriosEnMemoria();
        servicio = new ArqueoSoporteService(turnoRepository,
                new TurnoAcceso(turnoRepository, duenoVinculos), memoria.soporteRepository,
                documentoService, auditoriaService);
        sesion(7L, "CAJERO");
        turno = turnoEn(EstadoTurno.ABIERTO, false);
        lenient().when(documentoService.subirValidado(eq(EntidadDocumento.TURNO_CAJA), eq(5L), any(), any()))
                .thenReturn(new DocumentoResponse(40L, "datafono.pdf", "application/pdf", 8, "TURNO_CAJA", 5L, 7L,
                        LocalDateTime.now()));
    }

    /** Limpia la sesión del hilo. */
    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    /**
     * @param id  usuario
     * @param rol rol
     */
    private static void sesion(long id, String rol) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO, new UsuarioAutenticado(id, "p@x.com", "Persona", Set.of(rol), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    /**
     * @param estado   estado del turno 5
     * @param requiere si espera aprobación
     * @return el turno 5 del cajero 7
     */
    private TurnoCaja turnoEn(EstadoTurno estado, boolean requiere) {
        Caja caja = new Caja();
        caja.setId(3L);
        TurnoCaja t = new TurnoCaja();
        t.setId(5L);
        t.setCaja(caja);
        t.setCajeroUsuarioId(7L);
        t.setEstado(estado);
        t.setRequiereAprobacion(requiere);
        when(turnoRepository.bloquear(5L)).thenReturn(Optional.of(t));
        return t;
    }

    /** Abierto o en arqueo, el cajero adjunta y queda la fila, el documento y la auditoría. */
    @Test
    void elCajeroAdjuntaConElTurnoAbiertoOEnArqueo() {
        SoporteArqueo s = servicio.subir(5L, MedioPago.TARJETA_DEBITO, archivo);
        turno.setEstado(EstadoTurno.EN_ARQUEO);
        servicio.subir(5L, MedioPago.TARJETA_CREDITO, archivo);

        assertThat(s.documentoId()).isEqualTo(40L);
        assertThat(s.medio()).isEqualTo(MedioPago.TARJETA_DEBITO);
        assertThat(memoria.soportes).hasSize(2);
        assertThat(memoria.soportes.get(0).getSubidoPorUsuarioId()).isEqualTo(7L);
        verify(auditoriaService).exito(eq(AccionAuditoria.TURNO_ARQUEO_SOPORTE), any(), eq(5L), contains("medio=TARJETA_DEBITO"));
    }

    /** Un turno ya cerrado sin diferencia por aprobar, o aprobado, no recibe soportes. */
    @Test
    void unTurnoCerradoSinAprobacionPendienteNoRecibeSoportes() {
        turno.setEstado(EstadoTurno.CERRADO);
        NegocioException cerrado = catchThrowableOfType(NegocioException.class,
                () -> servicio.subir(5L, MedioPago.TARJETA_DEBITO, archivo));
        turno.setRequiereAprobacion(true);
        turno.setEstado(EstadoTurno.APROBADO);
        NegocioException aprobado = catchThrowableOfType(NegocioException.class,
                () -> servicio.subir(5L, MedioPago.TARJETA_DEBITO, archivo));

        assertThat(cerrado.getCodigo()).isEqualTo("TURNO_SIN_SOPORTES");
        assertThat(aprobado.getCodigo()).isEqualTo("TURNO_SIN_SOPORTES");
        verify(documentoService, never()).subirValidado(any(), any(), any(), any());
    }

    /** "Por aprobar": su cajero y quien supervisa adjuntan; otro cajero no. */
    @Test
    void conElTurnoPorAprobarAdjuntanElCajeroYQuienSupervisa() {
        turno.setEstado(EstadoTurno.CERRADO);
        turno.setRequiereAprobacion(true);
        servicio.subir(5L, MedioPago.TRANSFERENCIA, archivo);                  // su cajero
        sesion(8L, "SUPERVISOR_VENTAS");
        servicio.subir(5L, MedioPago.TRANSFERENCIA, archivo);                  // supervisor
        sesion(11L, "CAJERO");

        assertThat(catchThrowableOfType(AccesoDenegadoException.class,
                () -> servicio.subir(5L, MedioPago.TRANSFERENCIA, archivo))).isNotNull();
        assertThat(memoria.soportes).hasSize(2);
    }

    /** Sin TURNO_OPERAR_AJENO no se adjunta al turno vigente de otra persona. */
    @Test
    void elTurnoVigenteAjenoExigeElPermiso() {
        sesion(8L, "SUPERVISOR_VENTAS");

        assertThat(catchThrowableOfType(AccesoDenegadoException.class,
                () -> servicio.subir(5L, MedioPago.TARJETA_DEBITO, archivo))).isNotNull();
        sesion(9L, "ADMIN_SISTEMA");
        servicio.subir(5L, MedioPago.TARJETA_DEBITO, archivo);

        verify(auditoriaService).exito(eq(AccionAuditoria.TURNO_ARQUEO_SOPORTE), any(), eq(5L), contains("turnoAjeno=true"));
    }

    /** Cada medio admite cinco soportes; el sexto se rechaza, y otro medio sigue libre. */
    @Test
    void elSextoSoporteDeUnMedioSeRechaza() {
        for (int i = 0; i < ArqueoSoporteService.SOPORTES_MAXIMOS; i++) {
            servicio.subir(5L, MedioPago.TARJETA_DEBITO, archivo);
        }

        NegocioException e = catchThrowableOfType(NegocioException.class,
                () -> servicio.subir(5L, MedioPago.TARJETA_DEBITO, archivo));

        assertThat(e.getCodigo()).isEqualTo("SOPORTES_MAXIMOS");
        servicio.subir(5L, MedioPago.BILLETERA, archivo);
        assertThat(memoria.soportes).hasSize(6);
    }
}
