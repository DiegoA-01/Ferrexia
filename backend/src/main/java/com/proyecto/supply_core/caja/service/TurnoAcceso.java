package com.proyecto.supply_core.caja.service;

import java.util.Set;

import org.springframework.stereotype.Component;

import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.enums.EstadoTurno;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NegocioException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.grupo.service.DuenoVinculos;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.SesionActual;

/**
 * Quién puede operar un turno y qué ve de él (spec 048 y 066): comparten estas reglas el servicio de turnos, el arqueo y
 * los soportes. Mudado de {@code TurnoService}.
 */
@Component
public class TurnoAcceso {

    private final TurnoCajaRepository turnoRepository;
    private final DuenoVinculos duenoVinculos;

    /**
     * @param turnoRepository turnos
     * @param duenoVinculos   quién es el dueño de la sesión (spec 065, D72)
     */
    public TurnoAcceso(TurnoCajaRepository turnoRepository, DuenoVinculos duenoVinculos) {
        this.turnoRepository = turnoRepository;
        this.duenoVinculos = duenoVinculos;
    }

    /**
     * Turno bloqueado que la sesión puede operar: el suyo, o el de otra persona si tiene el permiso
     * {@code TURNO_OPERAR_AJENO} (spec 048).
     *
     * @param turnoId   turno
     * @param permitidos estados en los que se acepta la operación
     * @return el turno bloqueado
     * @throws NoEncontradoException   si el turno no es de la empresa
     * @throws AccesoDenegadoException si es de otra persona y la sesión no tiene el permiso, o si es propio y no tiene
     *                                 {@code TURNO_OPERAR}
     * @throws NegocioException        {@code TURNO_EN_ARQUEO} si está en arqueo y no se permite, o
     *                                 {@code TURNO_NO_ABIERTO} si está en otro estado no permitido
     */
    public TurnoCaja operable(Long turnoId, Set<EstadoTurno> permitidos) {
        TurnoCaja t = turnoRepository.bloquear(turnoId).orElseThrow(() -> new NoEncontradoException("Turno no encontrado"));
        controlarPermiso(t);
        if (!permitidos.contains(t.getEstado())) {
            if (t.getEstado() == EstadoTurno.EN_ARQUEO) {
                throw new NegocioException("TURNO_EN_ARQUEO", "El turno está en arqueo: termínelo en Mi turno");
            }
            throw new NegocioException("TURNO_NO_ABIERTO", "El turno ya está cerrado");
        }
        return t;
    }

    /**
     * Exige el permiso de operar el turno: {@code TURNO_OPERAR_AJENO} si es de otra persona, {@code TURNO_OPERAR} si es
     * propio.
     *
     * @param t turno
     * @throws AccesoDenegadoException si la sesión no tiene el permiso que corresponde
     */
    public void controlarPermiso(TurnoCaja t) {
        if (esAjeno(t)) {
            if (!SesionActual.usuario().tienePermiso(Permisos.TURNO_OPERAR_AJENO)) {
                throw new AccesoDenegadoException("Solo el cajero del turno registra movimientos y lo cierra");
            }
        } else if (!SesionActual.usuario().tienePermiso(Permisos.TURNO_OPERAR)) {
            throw new AccesoDenegadoException("PERMISO_REQUERIDO", "No tiene permisos para esta operación");
        }
    }

    /**
     * @param t turno
     * @return {@code true} si el turno es de otra persona distinta de la sesión
     */
    public static boolean esAjeno(TurnoCaja t) {
        return !t.getCajeroUsuarioId().equals(SesionActual.usuario().id());
    }

    /**
     * @param t turno
     * @return texto para la auditoría cuando la acción es sobre un turno ajeno; vacío si es el propio
     */
    public static String notaAjeno(TurnoCaja t) {
        return esAjeno(t) ? "; turnoAjeno=true; cajero=" + t.getCajeroUsuarioId() : "";
    }

    /**
     * @return {@code true} si la sesión ve los turnos de todas las cajas (supervisor de ventas, dueño o auditor)
     */
    public static boolean supervisa() {
        return SesionActual.usuario().tienePermiso(Permisos.TURNO_BUSCAR);
    }

    /**
     * Quién ve ventas, esperado e intentos con montos de un turno todavía vigente (spec 066, P3): quien supervisa en un
     * turno ajeno, y el dueño (D72) también en el suyo. Nadie cuadra su propio turno mirando lo esperado.
     *
     * @param t turno
     * @return {@code true} si la sesión puede ver los montos vivos del turno
     */
    public boolean veMontosVivos(TurnoCaja t) {
        return supervisa() && (esAjeno(t) || duenoVinculos.sesionEsDueno());
    }
}
