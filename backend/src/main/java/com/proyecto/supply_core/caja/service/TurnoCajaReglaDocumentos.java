package com.proyecto.supply_core.caja.service;

import org.springframework.stereotype.Component;

import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.documento.acceso.ReglaAccesoDocumentos;
import com.proyecto.supply_core.documento.enums.EntidadDocumento;
import com.proyecto.supply_core.security.context.Permisos;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/**
 * Soportes del arqueo de un turno de caja (spec 066).
 * <ul>
 *   <li>No se suben por {@code POST /api/documentos}: así no quedan archivos sin medio. Entran solo por
 *       {@code POST /api/turnos/{id}/soportes}.</li>
 *   <li>Los ve el cajero del turno y quien supervisa turnos; otra persona de la empresa recibe 404, no 403.</li>
 * </ul>
 */
@Component
public class TurnoCajaReglaDocumentos implements ReglaAccesoDocumentos {

    private final TurnoCajaRepository turnoRepository;

    /**
     * @param turnoRepository turnos de la empresa
     */
    public TurnoCajaReglaDocumentos(TurnoCajaRepository turnoRepository) {
        this.turnoRepository = turnoRepository;
    }

    /**
     * Entidad gobernada.
     *
     * @return {@link EntidadDocumento#TURNO_CAJA}
     */
    @Override
    public EntidadDocumento entidad() {
        return EntidadDocumento.TURNO_CAJA;
    }

    /**
     * Siempre rechaza: los soportes se adjuntan desde el turno, con su medio.
     *
     * @param turnoId turno
     * @param usuario usuario de la sesión
     * @throws AccesoDenegadoException siempre
     */
    @Override
    public void validarSubida(Long turnoId, UsuarioAutenticado usuario) {
        throw new AccesoDenegadoException("Los soportes del arqueo se adjuntan desde el turno");
    }

    /**
     * El cajero del turno o quien supervisa turnos; para los demás el turno no existe.
     *
     * @param turnoId turno
     * @param usuario usuario de la sesión
     * @throws NoEncontradoException si el turno no es de la empresa o la sesión no puede verlo
     */
    @Override
    public void validarLectura(Long turnoId, UsuarioAutenticado usuario) {
        TurnoCaja t = turnoRepository.findById(turnoId).orElseThrow(() -> new NoEncontradoException("Turno no encontrado"));
        boolean propio = t.getCajeroUsuarioId().equals(usuario.id());
        if (!propio && !usuario.tienePermiso(Permisos.TURNO_BUSCAR)) {
            throw new NoEncontradoException("Turno no encontrado");
        }
    }
}
