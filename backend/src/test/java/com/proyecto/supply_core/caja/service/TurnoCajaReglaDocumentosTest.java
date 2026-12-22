package com.proyecto.supply_core.caja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.proyecto.supply_core.caja.entity.TurnoCaja;
import com.proyecto.supply_core.caja.repository.TurnoCajaRepository;
import com.proyecto.supply_core.common.exception.AccesoDenegadoException;
import com.proyecto.supply_core.common.exception.NoEncontradoException;
import com.proyecto.supply_core.documento.enums.EntidadDocumento;
import com.proyecto.supply_core.security.context.UsuarioAutenticado;

/** Reglas de los soportes del arqueo (spec 066): no se suben por el endpoint genérico y se leen solo con acceso al turno. */
class TurnoCajaReglaDocumentosTest {

    private final TurnoCajaRepository turnos = mock(TurnoCajaRepository.class);
    private final TurnoCajaReglaDocumentos regla = new TurnoCajaReglaDocumentos(turnos);

    /**
     * @param id  usuario
     * @param rol rol
     * @return usuario autenticado con ese rol
     */
    private static UsuarioAutenticado usuario(long id, String rol) {
        return new UsuarioAutenticado(id, "p@x.com", "Persona", Set.of(rol), null, 1L);
    }

    /** La regla gobierna TURNO_CAJA. */
    @Test
    void gobiernaLaEntidadTurnoCaja() {
        assertThat(regla.entidad()).isEqualTo(EntidadDocumento.TURNO_CAJA);
    }

    /** La subida genérica se rechaza siempre, sea quien sea. */
    @Test
    void laSubidaGenericaSeRechazaSiempre() {
        assertThat(catchThrowableOfType(AccesoDenegadoException.class, () -> regla.validarSubida(5L, usuario(7L, "CAJERO"))))
                .isNotNull();
        assertThat(catchThrowableOfType(AccesoDenegadoException.class,
                () -> regla.validarSubida(5L, usuario(9L, "ADMIN_SISTEMA")))).isNotNull();
    }

    /** Lee el cajero del turno y quien supervisa; otro cajero recibe 404, no 403. */
    @Test
    void laLecturaEsDelCajeroYDeQuienSupervisa() {
        TurnoCaja t = new TurnoCaja();
        t.setId(5L);
        t.setCajeroUsuarioId(7L);
        when(turnos.findById(5L)).thenReturn(Optional.of(t));

        assertThatCode(() -> regla.validarLectura(5L, usuario(7L, "CAJERO"))).doesNotThrowAnyException();
        assertThatCode(() -> regla.validarLectura(5L, usuario(8L, "SUPERVISOR_VENTAS"))).doesNotThrowAnyException();
        assertThat(catchThrowableOfType(NoEncontradoException.class, () -> regla.validarLectura(5L, usuario(11L, "CAJERO"))))
                .isNotNull();
    }

    /** Un turno de otra empresa (el repositorio no lo devuelve) responde 404. */
    @Test
    void unTurnoQueNoEsDeLaEmpresaNoExiste() {
        when(turnos.findById(99L)).thenReturn(Optional.empty());

        assertThat(catchThrowableOfType(NoEncontradoException.class,
                () -> regla.validarLectura(99L, usuario(9L, "ADMIN_SISTEMA")))).isNotNull();
    }
}
