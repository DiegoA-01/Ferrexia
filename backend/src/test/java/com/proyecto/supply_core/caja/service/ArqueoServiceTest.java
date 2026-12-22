package com.proyecto.supply_core.caja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.proyecto.supply_core.auditoria.enums.AccionAuditoria;
import com.proyecto.supply_core.auditoria.service.AuditoriaService;
import com.proyecto.supply_core.caja.dto.ArqueoDetalleResponse;
import com.proyecto.supply_core.caja.dto.ArqueoFinalRequest;
import com.proyecto.supply_core.caja.dto.CerrarTurnoRequest;
import com.proyecto.supply_core.caja.dto.ConteoDenominacion;
import com.proyecto.supply_core.caja.dto.SemaforoArqueoResponse;
import com.proyecto.supply_core.caja.entity.Caja;
import com.proyecto.supply_core.caja.entity.MovimientoCaja;
import com.proyecto.supply_core.caja.entity.TurnoArqueoIntento;
import com.proyecto.supply_core.caja.entity.TurnoArqueoMedio;
import com.proyecto.supply_core.caja.entity.TurnoArqueoSoporte;
import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.enums.MedioPago;
import com.proyecto.supply_core.caja.enums.OrigenArqueo;
import com.proyecto.supply_core.caja.enums.ResultadoMedio;
import com.proyecto.supply_core.caja.enums.TipoDenominacion;
import com.proyecto.supply_core.caja.enums.TipoMovimientoCaja;
import com.proyecto.supply_core.caja.repository.MovimientoCajaRepository;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.common.tenant.EmpresaContexto;
import com.proyecto.supply_core.documento.repository.DocumentoRepository;
import com.proyecto.supply_core.empresa.entity.Empresa;
import com.proyecto.supply_core.empresa.repository.EmpresaRepository;
import com.proyecto.supply_core.grupo.service.DuenoDePrueba;
import com.proyecto.supply_core.grupo.service.DuenoVinculos;
import com.proyecto.supply_core.notificacion.service.NotificacionService;
import com.proyecto.supply_core.security.context.SesionActual;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;
import com.proyecto.supply_core.usuario.repository.UsuarioRepository;

/**
 * Prearqueo, arqueo final, recuento y detalle (spec 066). Sin base de datos: los repositorios del arqueo guardan en
 * listas ({@link ArqueoRepositoriosEnMemoria}). El libro de la prueba trae efectivo 50.000 y tarjeta débito 80.000; la
 * tolerancia de la empresa es 2.000.
 */
@ExtendWith(MockitoExtension.class)
class ArqueoServiceTest {

    private final DuenoVinculos duenoVinculos = DuenoDePrueba.conVinculoSiEsAdministrador();

    @Mock private TurnoCajaRepository turnoRepository;
    @Mock private MovimientoCajaRepository movimientoRepository;
    @Mock private EmpresaRepository empresaRepository;
    @Mock private DocumentoRepository documentoRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private AuditoriaService auditoriaService;
    @Mock private NotificacionService notificacionService;

    private ArqueoRepositoriosEnMemoria memoria;
    private ArqueoService servicio;
    private TurnoCaja turno;

    /** Arma el servicio, la empresa con tolerancia de 2.000, el libro y un turno abierto del cajero 7. */
    @BeforeEach
    void crear() {
        memoria = new ArqueoRepositoriosEnMemoria();
        servicio = new ArqueoService(new TurnoAcceso(turnoRepository, duenoVinculos), turnoRepository, movimientoRepository,
                empresaRepository, memoria.intentoRepository, memoria.medioRepository, memoria.soporteRepository,
                documentoRepository, usuarioRepository, auditoriaService, notificacionService);
        lenient().when(empresaRepository.findById(1L)).thenReturn(Optional.of(new Empresa()));
        EmpresaContexto.fijar(1L);
        sesion(7L, "CAJERO");
        turno = turnoEn(EstadoTurno.ABIERTO, 7L);
        libro("50000", "80000");
    }

    /** Limpia la sesión y la empresa del hilo. */
    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
        EmpresaContexto.limpiar();
    }

    /**
     * @param id  usuario de la sesión
     * @param rol rol de la persona
     */
    private static void sesion(long id, String rol) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(SesionActual.ATRIBUTO, new UsuarioAutenticado(id, "p@x.com", "Persona", Set.of(rol), null, 1L));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    /**
     * @param estado estado del turno 5
     * @param cajero cajero del turno
     * @return el turno 5, bloqueable y consultable
     */
    private TurnoCaja turnoEn(EstadoTurno estado, long cajero) {
        Caja caja = new Caja();
        caja.setId(3L);
        caja.setNombre("Caja 1");
        TurnoCaja t = new TurnoCaja();
        t.setId(5L);
        t.setCaja(caja);
        t.setCajeroUsuarioId(cajero);
        t.setEstado(estado);
        t.setBaseApertura(BigDecimal.ZERO);
        lenient().when(turnoRepository.bloquear(5L)).thenReturn(Optional.of(t));
        lenient().when(turnoRepository.findById(5L)).thenReturn(Optional.of(t));
        return t;
    }

    /**
     * @param efectivo efectivo del libro
     * @param debito   ventas con tarjeta débito del libro
     */
    private void libro(String efectivo, String debito) {
        lenient().when(movimientoRepository.findByTurnoIdOrderByIdAsc(5L)).thenReturn(List.of(
                mov(MedioPago.EFECTIVO, efectivo), mov(MedioPago.TARJETA_DEBITO, debito)));
    }

    /**
     * @param medio medio
     * @param monto monto
     * @return venta del turno 5
     */
    private static MovimientoCaja mov(MedioPago medio, String monto) {
        MovimientoCaja m = new MovimientoCaja();
        m.setTurnoId(5L);
        m.setTipo(TipoMovimientoCaja.VENTA);
        m.setMedioPago(medio);
        m.setMonto(new BigDecimal(monto));
        return m;
    }

    /**
     * @param efectivo  efectivo contado
     * @param debito    débito
     * @param credito   crédito
     * @param transf    transferencia
     * @param billetera billetera
     * @return conteo con todos los medios
     */
    private static CerrarTurnoRequest todo(String efectivo, String debito, String credito, String transf, String billetera) {
        Map<MedioPago, BigDecimal> otros = new EnumMap<>(MedioPago.class);
        otros.put(MedioPago.TARJETA_DEBITO, new BigDecimal(debito));
        otros.put(MedioPago.TARJETA_CREDITO, new BigDecimal(credito));
        otros.put(MedioPago.TRANSFERENCIA, new BigDecimal(transf));
        otros.put(MedioPago.BILLETERA, new BigDecimal(billetera));
        return new CerrarTurnoRequest(new BigDecimal(efectivo), otros, null);
    }

    /** @return conteo que cuadra con el libro en todos los medios */
    private static CerrarTurnoRequest cuadrado() {
        return todo("50000", "80000", "0", "0", "0");
    }

    /**
     * @param debito nuevo conteo de la tarjeta débito
     * @return recuento de solo ese medio
     */
    private static CerrarTurnoRequest recuentoDebito(String debito) {
        return new CerrarTurnoRequest(null, Map.of(MedioPago.TARJETA_DEBITO, new BigDecimal(debito)), null);
    }

    private static ResultadoMedio de(SemaforoArqueoResponse r, MedioPago medio) {
        return r.medios().stream().filter(m -> m.medio() == medio).findFirst().orElseThrow().resultado();
    }

    private static NegocioException negocio(Runnable r) {
        return catchThrowableOfType(NegocioException.class, r::run);
    }

    // ------------------------------------------------------------------ 1. primer intento

    /** Sin uno de los otros medios, el primer intento se rechaza sin tocar el turno. */
    @Test
    void elPrimerIntentoExigeTodosLosMedios() {
        Map<MedioPago, BigDecimal> faltaBilletera = new EnumMap<>(MedioPago.class);
        faltaBilletera.put(MedioPago.TARJETA_DEBITO, BigDecimal.ZERO);
        faltaBilletera.put(MedioPago.TARJETA_CREDITO, BigDecimal.ZERO);
        faltaBilletera.put(MedioPago.TRANSFERENCIA, BigDecimal.ZERO);

        NegocioException e = negocio(() -> servicio.prearqueo(5L, new CerrarTurnoRequest(new BigDecimal("1"), faltaBilletera, null)));

        assertThat(e.getCodigo()).isEqualTo("FALTAN_MEDIOS");
        assertThat(e.getMessage()).doesNotContainPattern("\\d");
        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.ABIERTO);
        assertThat(memoria.intentos).isEmpty();
    }

    /** Sin efectivo, ni total ni conteo: CONTADO_OBLIGATORIO. */
    @Test
    void sinEfectivoSeRechaza() {
        NegocioException e = negocio(() -> servicio.prearqueo(5L, new CerrarTurnoRequest(null,
                todo("0", "0", "0", "0", "0").contadoOtros(), null)));

        assertThat(e.getCodigo()).isEqualTo("CONTADO_OBLIGATORIO");
    }

    /** Un valor negativo se rechaza sin tocar el turno. */
    @Test
    void unValorNegativoSeRechaza() {
        NegocioException e = negocio(() -> servicio.prearqueo(5L, todo("50000", "-1", "0", "0", "0")));

        assertThat(e.getCodigo()).isEqualTo("CONTADO_NEGATIVO");
        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.ABIERTO);
    }

    /** Con todo, el turno pasa a EN_ARQUEO y se guarda el intento 1 con sus cinco medios. */
    @Test
    void elPrimerIntentoDejaElTurnoEnArqueoConCincoMedios() {
        SemaforoArqueoResponse r = servicio.prearqueo(5L, cuadrado());

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.EN_ARQUEO);
        assertThat(turno.getArqueoIniciadoEn()).isNotNull();
        assertThat(memoria.intentos).hasSize(1);
        assertThat(memoria.intentos.get(0).getNumero()).isEqualTo(1);
        assertThat(memoria.intentos.get(0).getOrigen()).isEqualTo(OrigenArqueo.CAJERO);
        assertThat(memoria.medios).hasSize(5).allMatch(TurnoArqueoMedio::isRecontado);
        assertThat(r.estadoTurno()).isEqualTo(EstadoTurno.EN_ARQUEO);
        assertThat(r.intento()).isEqualTo(1);
        assertThat(r.todoCuadra()).isTrue();
        assertThat(r.recuentosRestantes()).isZero();
        assertThat(r.medios()).extracting(m -> m.medio()).containsExactly(MedioPago.values());
    }

    // ------------------------------------------------------------------ 2. semáforo

    /** El borde de la tolerancia cuadra; un peso más no. Cada medio se decide por separado. */
    @Test
    void elSemaforoEsPorMedioConLaToleranciaDeLaEmpresa() {
        SemaforoArqueoResponse r = servicio.prearqueo(5L, todo("52000", "77999", "0", "0", "0"));

        assertThat(de(r, MedioPago.EFECTIVO)).isEqualTo(ResultadoMedio.CUADRA);              // +2.000 justo
        assertThat(de(r, MedioPago.TARJETA_DEBITO)).isEqualTo(ResultadoMedio.NO_CUADRA);     // -2.001
        assertThat(de(r, MedioPago.TARJETA_CREDITO)).isEqualTo(ResultadoMedio.CUADRA);
        assertThat(r.todoCuadra()).isFalse();
        assertThat(r.recuentosRestantes()).isEqualTo(2);
    }

    // ------------------------------------------------------------------ 3. los verdes quedan fijos

    /** En un recuento, mandar un medio que ya cuadra se rechaza; faltar uno en rojo, también. */
    @Test
    void enElRecuentoSoloVanLosRojos() {
        servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0"));   // débito no cuadra

        NegocioException verde = negocio(() -> servicio.prearqueo(5L, todo("50000", "80000", "0", "0", "0")));
        NegocioException falta = negocio(() -> servicio.prearqueo(5L, new CerrarTurnoRequest(null, Map.of(), null)));

        assertThat(verde.getCodigo()).isEqualTo("MEDIO_YA_CUADRA");
        assertThat(falta.getCodigo()).isEqualTo("FALTAN_MEDIOS");
        assertThat(memoria.intentos).hasSize(1);
    }

    /** El recuento arrastra los verdes (con su conteo de billetes) como no recontados y recalcula el rojo. */
    @Test
    void elRecuentoArrastraLosVerdes() {
        servicio.prearqueo(5L, new CerrarTurnoRequest(null, todo("0", "70000", "0", "0", "0").contadoOtros(), null,
                List.of(new ConteoDenominacion(TipoDenominacion.BILLETE, 50_000, 1, null))));

        SemaforoArqueoResponse r = servicio.prearqueo(5L, recuentoDebito("80000"));

        assertThat(r.intento()).isEqualTo(2);
        assertThat(r.todoCuadra()).isTrue();
        TurnoArqueoIntento segundo = memoria.intentos.get(1);
        assertThat(segundo.getConteoDenominaciones()).contains("50000");
        List<TurnoArqueoMedio> filas = memoria.medios.stream().filter(m -> m.getIntentoId().equals(segundo.getId())).toList();
        assertThat(filas).filteredOn(m -> m.getMedio() == MedioPago.EFECTIVO).singleElement().satisfies(m -> {
            assertThat(m.isRecontado()).isFalse();
            assertThat(m.getContado()).isEqualByComparingTo("50000");
        });
        assertThat(filas).filteredOn(m -> m.getMedio() == MedioPago.TARJETA_DEBITO).singleElement()
                .satisfies(m -> assertThat(m.isRecontado()).isTrue());
    }

    /** Si ya todo cuadra no hay nada que recontar. */
    @Test
    void conTodoVerdeNoHayRecuento() {
        servicio.prearqueo(5L, cuadrado());

        NegocioException e = negocio(() -> servicio.prearqueo(5L, new CerrarTurnoRequest(null, Map.of(), null)));

        assertThat(e.getCodigo()).isEqualTo("TODO_CUADRA");
    }

    // ------------------------------------------------------------------ 4. límite de intentos

    /** Con tres intentos del cajero guardados el cuarto se rechaza, lo pida quien lo pida. */
    @Test
    void elCuartoIntentoSeRechazaSinImportarQuienLoPida() {
        turno.setEstado(EstadoTurno.EN_ARQUEO);
        long[] contado = { 50000, 70000, 0, 0, 0 };
        long[] esperado = { 50000, 80000, 0, 0, 0 };
        for (int n = 1; n <= 3; n++) {
            memoria.sembrar(5L, OrigenArqueo.CAJERO, n, 7L, contado, esperado, 2000);
        }
        CerrarTurnoRequest recuento = recuentoDebito("80000");

        assertThat(negocio(() -> servicio.prearqueo(5L, recuento)).getCodigo()).isEqualTo("INTENTOS_AGOTADOS");
        sesion(9L, "ADMIN_SISTEMA");
        assertThat(negocio(() -> servicio.prearqueo(5L, recuento)).getCodigo()).isEqualTo("INTENTOS_AGOTADOS");
        assertThat(memoria.intentos).hasSize(3);
    }

    /** El semáforo informa los recuentos que quedan: 2, 1 y 0. */
    @Test
    void losRecuentosRestantesBajanConCadaIntento() {
        assertThat(servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0")).recuentosRestantes()).isEqualTo(2);
        assertThat(servicio.prearqueo(5L, recuentoDebito("71000")).recuentosRestantes()).isEqualTo(1);
        assertThat(servicio.prearqueo(5L, recuentoDebito("72000")).recuentosRestantes()).isZero();
    }

    // ------------------------------------------------------------------ 5. abandono (D80)

    /** Sin TURNO_OPERAR_AJENO no se cuenta el turno de otro; con él, el intento queda a nombre de la sesión. */
    @Test
    void elTurnoAjenoSoloLoCuentaQuienTienePermiso() {
        sesion(8L, "SUPERVISOR_VENTAS");
        assertThat(catchThrowableOfType(AccesoDenegadoException.class, () -> servicio.prearqueo(5L, cuadrado()))).isNotNull();
        assertThat(memoria.intentos).isEmpty();

        sesion(9L, "ADMIN_SISTEMA");
        servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0"));

        assertThat(memoria.intentos.get(0).getContadoPorUsuarioId()).isEqualTo(9L);
        verify(auditoriaService).exito(eq(AccionAuditoria.TURNO_PREARQUEO), any(), eq(5L), contains("turnoAjeno=true"));
    }

    // ------------------------------------------------------------------ 6. arqueo final

    /** Todo verde: se cierra sin aprobación y sin aviso, con las columnas del cierre de siempre. */
    @Test
    void elArqueoFinalCuadradoCierraSinAprobacion() {
        servicio.prearqueo(5L, cuadrado());

        TurnoCaja t = servicio.arqueoFinal(5L, new ArqueoFinalRequest("  todo bien ", false));

        assertThat(t.getEstado()).isEqualTo(EstadoTurno.CERRADO);
        assertThat(t.isRequiereAprobacion()).isFalse();
        assertThat(t.getCerradoPorUsuarioId()).isEqualTo(7L);
        assertThat(t.getCerradoEn()).isNotNull();
        assertThat(t.getContadoEfectivo()).isEqualByComparingTo("50000");
        assertThat(t.getEsperadoEfectivo()).isEqualByComparingTo("50000");
        assertThat(t.getDiferencia()).isEqualByComparingTo("0");
        assertThat(t.getObservacionCierre()).isEqualTo("todo bien");
        verify(notificacionService, never()).notificarRol(any(), any(), any());
        verify(auditoriaService).exito(eq(AccionAuditoria.TURNO_CERRAR), any(), eq(5L), contains("arqueo=intento 1"));
    }

    /** Con un rojo hace falta aceptar la diferencia; al aceptar queda por aprobar, con aviso a los dos roles. */
    @Test
    void elArqueoFinalConRojosExigeAceptarLaDiferencia() {
        servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0"));

        NegocioException e = negocio(() -> servicio.arqueoFinal(5L, new ArqueoFinalRequest(null, false)));
        assertThat(e.getCodigo()).isEqualTo("CONFIRMAR_DIFERENCIA");
        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.EN_ARQUEO);

        TurnoCaja t = servicio.arqueoFinal(5L, new ArqueoFinalRequest("faltó un voucher", true));

        assertThat(t.getEstado()).isEqualTo(EstadoTurno.CERRADO);
        assertThat(t.isRequiereAprobacion()).isTrue();
        assertThat(t.getDiferencia()).isEqualByComparingTo("-10000");
        assertThat(t.getContadoOtros()).contains("70000");
        assertThat(t.getDiferencias()).contains("-10000");
        verify(notificacionService, times(2)).notificarRol(any(), any(), contains("10000"));
    }

    /** Sin prearqueo no hay arqueo final. */
    @Test
    void sinPrearqueoNoHayArqueoFinal() {
        NegocioException e = negocio(() -> servicio.arqueoFinal(5L, new ArqueoFinalRequest(null, true)));

        assertThat(e.getCodigo()).isEqualTo("ARQUEO_NO_INICIADO");
        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.ABIERTO);
    }

    /** Un turno ya cerrado no se cierra otra vez. */
    @Test
    void unTurnoCerradoNoSeCierraDeNuevo() {
        turno.setEstado(EstadoTurno.CERRADO);

        assertThat(negocio(() -> servicio.arqueoFinal(5L, new ArqueoFinalRequest(null, true))).getCodigo())
                .isEqualTo("TURNO_NO_ABIERTO");
    }

    /** Quien termina un arqueo ajeno con el permiso queda como quien lo cerró. */
    @Test
    void elArqueoFinalAjenoQuedaANombreDeQuienLoCierra() {
        servicio.prearqueo(5L, cuadrado());
        sesion(9L, "ADMIN_SISTEMA");

        TurnoCaja t = servicio.arqueoFinal(5L, new ArqueoFinalRequest(null, false));

        assertThat(t.getCerradoPorUsuarioId()).isEqualTo(9L);
        verify(auditoriaService).exito(eq(AccionAuditoria.TURNO_CERRAR), any(), eq(5L), contains("turnoAjeno=true"));
    }

    /** El resultado del último intento (no el primero) es el que queda en la fila del turno. */
    @Test
    void elResultadoDelUltimoIntentoQuedaEnLaFilaDelTurno() {
        servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0"));
        servicio.prearqueo(5L, recuentoDebito("79000"));

        TurnoCaja t = servicio.arqueoFinal(5L, new ArqueoFinalRequest(null, false));

        assertThat(t.getContadoOtros()).contains("79000");
        assertThat(t.isRequiereAprobacion()).isFalse();   // -1.000 entra en la tolerancia
        assertThat(t.getEstado()).isEqualTo(EstadoTurno.CERRADO);
    }

    // ------------------------------------------------------------------ 7. esperado oficial (P6)

    /** Si el libro cambiara entre el intento y el arqueo final, vale el esperado recalculado. */
    @Test
    void elArqueoFinalUsaElEsperadoRecalculado() {
        servicio.prearqueo(5L, cuadrado());
        libro("60000", "80000");     // simula un movimiento que no debería existir

        TurnoCaja t = servicio.arqueoFinal(5L, new ArqueoFinalRequest(null, true));

        assertThat(t.getEsperadoEfectivo()).isEqualByComparingTo("60000");
        assertThat(t.getDiferencia()).isEqualByComparingTo("-10000");
        assertThat(t.isRequiereAprobacion()).isTrue();
    }

    // ------------------------------------------------------------------ 8. recuento del supervisor

    /** Deja el turno 5 cerrado por aprobar, con el efectivo en -10.000, del cajero 7. */
    private void turnoPorAprobar() {
        servicio.prearqueo(5L, todo("40000", "80000", "0", "0", "0"));
        servicio.arqueoFinal(5L, new ArqueoFinalRequest(null, true));
    }

    /** Un supervisor recuenta un turno ajeno por aprobar sin cambiar la diferencia registrada. */
    @Test
    void elRecuentoDelSupervisorSeGuardaYNoCambiaElTurno() {
        turnoPorAprobar();
        BigDecimal diferencia = turno.getDiferencia();
        String diferencias = turno.getDiferencias();
        sesion(8L, "SUPERVISOR_VENTAS");

        ArqueoDetalleResponse r = servicio.recuento(5L, todo("50000", "80000", "0", "0", "0"));

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CERRADO);
        assertThat(turno.isRequiereAprobacion()).isTrue();
        assertThat(turno.getDiferencia()).isEqualByComparingTo(diferencia);
        assertThat(turno.getDiferencias()).isEqualTo(diferencias);
        assertThat(r.intentos()).extracting(i -> i.origen()).containsExactly(OrigenArqueo.CAJERO, OrigenArqueo.SUPERVISOR);
        assertThat(r.intentos().get(1).todoCuadra()).isTrue();
        assertThat(r.intentos().get(1).medios()).hasSize(5);
        verify(auditoriaService).exito(eq(AccionAuditoria.TURNO_RECUENTO), any(), eq(5L), contains("recuento=1"));
    }

    /** Nadie recuenta lo suyo: ni el cajero, ni el dueño en su turno, ni quien contó como cajero (D80). */
    @Test
    void nadieRecuentaLoSuyo() {
        turnoPorAprobar();
        sesion(7L, "SUPERVISOR_VENTAS");
        assertThat(negocio(() -> servicio.recuento(5L, cuadrado())).getCodigo()).isEqualTo("RECUENTA_LO_SUYO");
        sesion(7L, "ADMIN_SISTEMA");
        assertThat(negocio(() -> servicio.recuento(5L, cuadrado())).getCodigo()).isEqualTo("RECUENTA_LO_SUYO");

        // un tercero que contó el turno de otro como cajero (D80) tampoco lo recuenta
        memoria.sembrar(5L, OrigenArqueo.CAJERO, 2, 9L, new long[] { 0, 0, 0, 0, 0 }, new long[] { 0, 0, 0, 0, 0 }, 2000);
        sesion(9L, "ADMIN_SISTEMA");
        assertThat(negocio(() -> servicio.recuento(5L, cuadrado())).getCodigo()).isEqualTo("RECUENTA_LO_SUYO");
        assertThat(memoria.intentos.stream().filter(i -> i.getOrigen() == OrigenArqueo.SUPERVISOR)).isEmpty();
    }

    /** Solo se recuenta un turno cerrado que espera aprobación, y con todos los medios. */
    @Test
    void elRecuentoExigeUnTurnoPorAprobarYTodosLosMedios() {
        sesion(8L, "SUPERVISOR_VENTAS");
        assertThat(negocio(() -> servicio.recuento(5L, cuadrado())).getCodigo()).isEqualTo("SIN_APROBACION_PENDIENTE");

        sesion(7L, "CAJERO");
        turnoPorAprobar();
        sesion(8L, "SUPERVISOR_VENTAS");
        assertThat(negocio(() -> servicio.recuento(5L, new CerrarTurnoRequest(new BigDecimal("50000"), null, null)))
                .getCodigo()).isEqualTo("FALTAN_MEDIOS");

        turno.setEstado(EstadoTurno.APROBADO);
        assertThat(negocio(() -> servicio.recuento(5L, cuadrado())).getCodigo()).isEqualTo("SIN_APROBACION_PENDIENTE");
    }

    // ------------------------------------------------------------------ 9. detalle y semáforo guardado

    /** El cajero no ve el detalle mientras el turno está en arqueo, y recibe 404 (no 403). */
    @Test
    void elCajeroNoVeElDetalleEnArqueo() {
        servicio.prearqueo(5L, cuadrado());

        assertThat(catchThrowableOfType(NoEncontradoException.class, () -> servicio.detalle(5L))).isNotNull();
    }

    /** Cerrado, el cajero ve sus intentos con montos pero no los del supervisor; otro cajero recibe 404. */
    @Test
    void elCajeroVeSuDetalleCerradoSinElRecuentoDelSupervisor() {
        turnoPorAprobar();
        sesion(8L, "SUPERVISOR_VENTAS");
        servicio.recuento(5L, cuadrado());

        sesion(7L, "CAJERO");
        ArqueoDetalleResponse mio = servicio.detalle(5L);
        assertThat(mio.intentos()).extracting(i -> i.origen()).containsOnly(OrigenArqueo.CAJERO);
        assertThat(mio.esperado().get(MedioPago.EFECTIVO)).isEqualByComparingTo("50000");
        assertThat(mio.estado()).isEqualTo(EstadoTurno.CERRADO);

        sesion(11L, "CAJERO");
        assertThat(catchThrowableOfType(NoEncontradoException.class, () -> servicio.detalle(5L))).isNotNull();

        sesion(8L, "SUPERVISOR_VENTAS");
        assertThat(servicio.detalle(5L).intentos()).hasSize(2);
    }

    /** Quien supervisa ve el arqueo vivo de un turno ajeno; en el suyo propio, solo el dueño (P3). */
    @Test
    void elSupervisorNoVeElArqueoVivoDeSuPropioTurnoPeroElDuenoSi() {
        servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0"));
        sesion(8L, "SUPERVISOR_VENTAS");
        assertThat(servicio.detalle(5L).esperado().get(MedioPago.TARJETA_DEBITO)).isEqualByComparingTo("80000");

        turno.setCajeroUsuarioId(8L);   // ahora es su propio turno
        assertThat(catchThrowableOfType(NoEncontradoException.class, () -> servicio.detalle(5L))).isNotNull();
        sesion(8L, "ADMIN_SISTEMA");
        assertThat(servicio.detalle(5L).intentos()).hasSize(1);
    }

    /** Sin soporte se marcan solo los medios distintos del efectivo con algo contado y sin archivo. */
    @Test
    void sinSoporteMarcaTarjetaConValorYNoElEfectivoNiUnMedioEnCero() {
        servicio.prearqueo(5L, todo("50000", "80000", "0", "0", "0"));
        sesion(8L, "SUPERVISOR_VENTAS");
        assertThat(servicio.detalle(5L).sinSoporte()).containsExactly(MedioPago.TARJETA_DEBITO);

        TurnoArqueoSoporte s = new TurnoArqueoSoporte();
        s.setTurnoId(5L);
        s.setMedio(MedioPago.TARJETA_DEBITO);
        s.setDocumentoId(40L);
        s.setSubidoPorUsuarioId(7L);
        memoria.soportes.add(s);

        ArqueoDetalleResponse con = servicio.detalle(5L);
        assertThat(con.sinSoporte()).isEmpty();
        assertThat(con.soportes()).hasSize(1);
    }

    /** El semáforo se puede retomar con el GET; un cajero ajeno no lo ve. */
    @Test
    void elSemaforoSePuedeRetomarYNoLoVeOtroCajero() {
        servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0"));

        SemaforoArqueoResponse r = servicio.semaforo(5L);
        assertThat(r.intento()).isEqualTo(1);
        assertThat(de(r, MedioPago.TARJETA_DEBITO)).isEqualTo(ResultadoMedio.NO_CUADRA);
        assertThat(r.medios()).noneMatch(m -> m.tieneSoporte());

        sesion(11L, "CAJERO");
        assertThat(catchThrowableOfType(NoEncontradoException.class, () -> servicio.semaforo(5L))).isNotNull();
    }

    /** Sin ningún intento no hay semáforo que retomar. */
    @Test
    void sinIntentosElSemaforoNoExiste() {
        assertThat(catchThrowableOfType(NoEncontradoException.class, () -> servicio.semaforo(5L))).isNotNull();
    }

    // ------------------------------------------------------------------ 10. auditoría y cierre directo

    /** Cada intento audita TURNO_PREARQUEO. */
    @Test
    void cadaIntentoAuditaSuAccion() {
        servicio.prearqueo(5L, todo("50000", "70000", "0", "0", "0"));

        verify(auditoriaService).exito(eq(AccionAuditoria.TURNO_PREARQUEO), any(), eq(5L), contains("intento=1"));
    }

    /** El cierre directo (D83) guarda un solo intento y no audita el prearqueo. */
    @Test
    void elCierreDirectoGuardaElIntentoUnoSinAuditarElPrearqueo() {
        servicio.registrarDirecto(turno, new CerrarTurnoRequest(new BigDecimal("50000"), null, null));
        TurnoCaja t = servicio.finalizar(turno, new ArqueoFinalRequest(null, true));

        assertThat(memoria.intentos).hasSize(1);
        assertThat(memoria.medios).hasSize(5);
        assertThat(t.getEstado()).isEqualTo(EstadoTurno.CERRADO);
        assertThat(t.isRequiereAprobacion()).isTrue();     // faltaron los 80.000 de la tarjeta (medios ausentes = 0)
        verify(auditoriaService, never()).exito(eq(AccionAuditoria.TURNO_PREARQUEO), any(), any(), any());
    }
}
